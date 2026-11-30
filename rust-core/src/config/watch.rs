//! Reads the config files and publishes their merged state whenever it changes.
//!
//! Editors usually save by writing a temporary file and renaming it over the original,
//! which replaces the inode. Watching the file itself would lose it after the first save,
//! so the watcher observes the parent directory and filters events by file name.

use std::ffi::OsString;
use std::fs;
use std::io::ErrorKind;
use std::path::{Path, PathBuf};
use std::sync::{mpsc, Arc};
use std::thread;
use std::time::{Duration, Instant};

use notify::{RecursiveMode, Watcher};

use super::layers::merge;
use super::tree::kdl_to_json;

/// Quiet period after the last relevant file event before the file is re-read.
const DEBOUNCE: Duration = Duration::from_millis(150);

/// How often a missing parent directory is checked for.
const DIRECTORY_POLL: Duration = Duration::from_secs(2);

/// The outcome of (re)reading the config file.
#[derive(uniffi::Enum, Debug, Clone, PartialEq)]
pub enum ConfigEvent {
    /// The file parsed; `tree` is the JSON tree (see tree.rs).
    Loaded { tree: String },
    /// The file does not exist (the shell uses its defaults).
    Missing,
    /// The file exists but cannot be read or parsed; `message` says where and why.
    Failed { message: String },
}

/// Receives the result of every config (re)load that differs from the previous one.
#[uniffi::export(callback_interface)]
pub trait ConfigListener: Send + Sync {
    /// Called on the watcher thread.
    fn on_config(&self, event: ConfigEvent);
}

/// Starts the watcher thread for the config files at `paths`, the later layers over the earlier.
pub(crate) fn watch(paths: Vec<String>, listener: Box<dyn ConfigListener>) {
    let listener: Arc<dyn ConfigListener> = Arc::from(listener);
    let paths = paths.into_iter().map(PathBuf::from).collect();
    thread::spawn(move || run(paths, listener));
}

/// One-shot conversion of KDL text into a [`ConfigEvent`]; `file` names the source in
/// the tree and in error messages.
pub(crate) fn parse(text: &str, file: &str) -> ConfigEvent {
    match kdl_to_json(text, file) {
        Ok(tree) => ConfigEvent::Loaded { tree },
        Err(message) => ConfigEvent::Failed { message },
    }
}

/// Reads the config files at `paths` and merges them, the later over the earlier (see layers.rs).
///
/// A file that cannot be read or parsed fails the whole config, so a half applied state never
/// shows. Missing files are left out; when every file is missing the result is
/// [`ConfigEvent::Missing`].
pub(crate) fn read_layers(paths: &[PathBuf]) -> ConfigEvent {
    let mut trees = Vec::new();
    for path in paths {
        match read_file(path) {
            ConfigEvent::Loaded { tree } => match serde_json::from_str(&tree) {
                Ok(value) => trees.push(value),
                Err(error) => return ConfigEvent::Failed { message: format!("{}: {error}", path.display()) },
            },
            ConfigEvent::Missing => {}
            failed @ ConfigEvent::Failed { .. } => return failed,
        }
    }
    if trees.is_empty() {
        return ConfigEvent::Missing;
    }
    ConfigEvent::Loaded { tree: merge(&trees).to_string() }
}

/// Forwards events to the listener, skipping any event equal to the previous one.
struct Emitter {
    listener: Arc<dyn ConfigListener>,
    last: Option<ConfigEvent>,
}

impl Emitter {
    fn emit(&mut self, event: ConfigEvent) {
        if self.last.as_ref() == Some(&event) {
            return;
        }
        self.last = Some(event.clone());
        self.listener.on_config(event);
    }
}

fn run(paths: Vec<PathBuf>, listener: Arc<dyn ConfigListener>) {
    let mut emitter = Emitter {
        listener,
        last: None,
    };
    emitter.emit(read_layers(&paths));

    let mut names: Vec<OsString> = Vec::new();
    let mut unwatched: Vec<PathBuf> = Vec::new();
    for path in &paths {
        let Some(name) = path.file_name() else {
            eprintln!("[config] not a file path: {}", path.display());
            return;
        };
        names.push(name.to_owned());
        let directory = match path.parent() {
            Some(parent) if !parent.as_os_str().is_empty() => parent.to_path_buf(),
            _ => PathBuf::from("."),
        };
        if !unwatched.contains(&directory) {
            unwatched.push(directory);
        }
    }

    let (sender, events) = mpsc::channel();
    // The watchers must stay alive for as long as the events are consumed.
    let mut watchers = Vec::new();
    loop {
        // A directory that does not exist yet is looked for again every DIRECTORY_POLL.
        let before = unwatched.len();
        unwatched.retain(|directory| {
            if !directory.is_dir() {
                return true;
            }
            match watch_directory(directory, sender.clone()) {
                Ok(watcher) => {
                    watchers.push(watcher);
                    false
                }
                Err(error) => {
                    eprintln!("[config] cannot watch {}: {error}", directory.display());
                    true
                }
            }
        });
        if unwatched.len() != before {
            // A file may have changed before its directory was watched.
            emitter.emit(read_layers(&paths));
        }

        let event = if unwatched.is_empty() {
            match events.recv() {
                Ok(event) => event,
                // All senders are gone: nothing can arrive any more.
                Err(_) => return,
            }
        } else {
            match events.recv_timeout(DIRECTORY_POLL) {
                Ok(event) => event,
                Err(mpsc::RecvTimeoutError::Timeout) => continue,
                Err(mpsc::RecvTimeoutError::Disconnected) => return,
            }
        };
        match event {
            Ok(event) if concerns(&event.paths, &names) => {
                wait_for_quiet(&events, &names);
                emitter.emit(read_layers(&paths));
            }
            Ok(_) => {}
            Err(error) => eprintln!("[config] watcher error: {error}"),
        }
    }
}

/// Starts a non-recursive watch on `directory`, forwarding its events to `sender`.
fn watch_directory(
    directory: &Path,
    sender: mpsc::Sender<notify::Result<notify::Event>>,
) -> notify::Result<notify::RecommendedWatcher> {
    let mut watcher = notify::recommended_watcher(sender)?;
    watcher.watch(directory, RecursiveMode::NonRecursive)?;
    Ok(watcher)
}

/// Blocks until no relevant event has arrived for [`DEBOUNCE`].
fn wait_for_quiet(events: &mpsc::Receiver<notify::Result<notify::Event>>, names: &[OsString]) {
    let mut deadline = Instant::now() + DEBOUNCE;
    loop {
        let remaining = deadline.saturating_duration_since(Instant::now());
        match events.recv_timeout(remaining) {
            Ok(Ok(event)) if concerns(&event.paths, names) => {
                deadline = Instant::now() + DEBOUNCE;
            }
            Ok(Ok(_)) => {}
            Ok(Err(error)) => eprintln!("[config] watcher error: {error}"),
            Err(mpsc::RecvTimeoutError::Timeout) => return,
            // The main loop reports the disconnection on its next receive.
            Err(mpsc::RecvTimeoutError::Disconnected) => return,
        }
    }
}

fn concerns(paths: &[PathBuf], names: &[OsString]) -> bool {
    paths.iter().any(|path| path.file_name().is_some_and(|name| names.iter().any(|each| each == name)))
}

/// Reads and converts the file; a missing file is [`ConfigEvent::Missing`].
fn read_file(path: &Path) -> ConfigEvent {
    match fs::read_to_string(path) {
        Ok(text) => parse(&text, &path.display().to_string()),
        Err(error) if error.kind() == ErrorKind::NotFound => ConfigEvent::Missing,
        Err(error) => ConfigEvent::Failed {
            message: format!("{}: {error}", path.display()),
        },
    }
}

#[cfg(test)]
mod tests {
    use std::sync::mpsc::{channel, Receiver, RecvTimeoutError, Sender};
    use std::time::{SystemTime, UNIX_EPOCH};

    use super::*;

    const TIMEOUT: Duration = Duration::from_secs(5);

    struct Forward(Sender<ConfigEvent>);

    impl ConfigListener for Forward {
        fn on_config(&self, event: ConfigEvent) {
            let _ = self.0.send(event);
        }
    }

    /// Writes `content` next to `path` and renames it over `path`, as editors do.
    fn replace_file(path: &Path, content: &str) {
        let temp = path.with_extension("kdl.tmp");
        fs::write(&temp, content).unwrap();
        fs::rename(&temp, path).unwrap();
    }

    fn next(events: &Receiver<ConfigEvent>) -> ConfigEvent {
        events
            .recv_timeout(TIMEOUT)
            .expect("expected a config event within the timeout")
    }

    #[test]
    fn follows_the_file_through_create_break_and_delete() {
        let unique = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!(
            "kn-shell-config-test-{}-{unique}",
            std::process::id()
        ));
        fs::create_dir_all(&dir).unwrap();
        let path = dir.join("shell.kdl");

        let (sender, events) = channel();
        crate::watch_config(vec![path.display().to_string()], Box::new(Forward(sender)));

        assert_eq!(next(&events), ConfigEvent::Missing);

        replace_file(&path, "bar 1 x=2\n");
        assert!(
            matches!(next(&events), ConfigEvent::Loaded { ref tree } if tree.contains("\"name\":\"bar\"")),
            "valid file should load"
        );

        replace_file(&path, "bar {\n");
        assert!(
            matches!(next(&events), ConfigEvent::Failed { ref message } if message.starts_with(&format!("{}:", path.display()))),
            "invalid file should fail with a location"
        );

        // Same content again: the result did not change, so nothing is emitted.
        replace_file(&path, "bar {\n");
        assert_eq!(
            events.recv_timeout(Duration::from_millis(500)),
            Err(RecvTimeoutError::Timeout)
        );

        fs::remove_file(&path).unwrap();
        assert_eq!(next(&events), ConfigEvent::Missing);

        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn merges_the_layers_and_follows_each_of_them() {
        let unique = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let dir = std::env::temp_dir().join(format!("kn-shell-layers-test-{}-{unique}", std::process::id()));
        fs::create_dir_all(&dir).unwrap();
        let config = dir.join("config.kdl");
        let settings = dir.join("settings.kdl");
        replace_file(&config, "theme mode=\"dark\" tuning=\"vivid\"\n");

        let (sender, events) = channel();
        crate::watch_config(
            vec![config.display().to_string(), settings.display().to_string()],
            Box::new(Forward(sender)),
        );
        let mode = |event: ConfigEvent| match event {
            ConfigEvent::Loaded { tree } => {
                let tree: serde_json::Value = serde_json::from_str(&tree).unwrap();
                tree["nodes"][0]["props"]["mode"].as_str().unwrap().to_string()
            }
            other => panic!("expected a loaded config, got {other:?}"),
        };
        assert_eq!(mode(next(&events)), "dark");

        replace_file(&settings, "theme mode=\"light\"\n");
        assert_eq!(mode(next(&events)), "light");

        replace_file(&settings, "theme {\n");
        assert!(matches!(next(&events), ConfigEvent::Failed { ref message } if message.contains("settings.kdl")));

        fs::remove_file(&settings).unwrap();
        assert_eq!(mode(next(&events)), "dark");

        fs::remove_dir_all(&dir).unwrap();
    }
}
