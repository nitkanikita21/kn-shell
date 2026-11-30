//! Reads the config file and publishes its parsed state whenever it changes.
//!
//! Editors usually save by writing a temporary file and renaming it over the original,
//! which replaces the inode. Watching the file itself would lose it after the first save,
//! so the watcher observes the parent directory and filters events by file name.

use std::ffi::OsStr;
use std::fs;
use std::io::ErrorKind;
use std::path::{Path, PathBuf};
use std::sync::{mpsc, Arc};
use std::thread;
use std::time::{Duration, Instant};

use notify::{RecursiveMode, Watcher};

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

/// Starts the watcher thread for the config file at `path`.
pub(crate) fn watch(path: String, listener: Box<dyn ConfigListener>) {
    let listener: Arc<dyn ConfigListener> = Arc::from(listener);
    thread::spawn(move || run(PathBuf::from(path), listener));
}

/// One-shot conversion of KDL text into a [`ConfigEvent`]; `file` names the source in
/// the tree and in error messages.
pub(crate) fn parse(text: &str, file: &str) -> ConfigEvent {
    match kdl_to_json(text, file) {
        Ok(tree) => ConfigEvent::Loaded { tree },
        Err(message) => ConfigEvent::Failed { message },
    }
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

fn run(path: PathBuf, listener: Arc<dyn ConfigListener>) {
    let mut emitter = Emitter {
        listener,
        last: None,
    };
    emitter.emit(read_file(&path));

    let Some(file_name) = path.file_name().map(OsStr::to_owned) else {
        eprintln!("[config] not a file path: {}", path.display());
        return;
    };
    let directory = match path.parent() {
        Some(parent) if !parent.as_os_str().is_empty() => parent.to_path_buf(),
        _ => PathBuf::from("."),
    };

    let (sender, events) = mpsc::channel();
    // The watcher must stay alive for as long as the events are consumed.
    let _watcher = loop {
        if directory.is_dir() {
            match watch_directory(&directory, sender.clone()) {
                Ok(watcher) => break watcher,
                Err(error) => {
                    eprintln!("[config] cannot watch {}: {error}", directory.display());
                }
            }
        } else {
            emitter.emit(ConfigEvent::Missing);
        }
        thread::sleep(DIRECTORY_POLL);
    };

    // The file may have changed between the first read and the start of the watch.
    emitter.emit(read_file(&path));

    loop {
        match events.recv() {
            Ok(Ok(event)) if concerns(&event.paths, &file_name) => {
                wait_for_quiet(&events, &file_name);
                emitter.emit(read_file(&path));
            }
            Ok(Ok(_)) => {}
            Ok(Err(error)) => eprintln!("[config] watcher error: {error}"),
            // All senders are gone: the watcher has been dropped and nothing can arrive.
            Err(_) => return,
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
fn wait_for_quiet(events: &mpsc::Receiver<notify::Result<notify::Event>>, file_name: &OsStr) {
    let mut deadline = Instant::now() + DEBOUNCE;
    loop {
        let remaining = deadline.saturating_duration_since(Instant::now());
        match events.recv_timeout(remaining) {
            Ok(Ok(event)) if concerns(&event.paths, file_name) => {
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

fn concerns(paths: &[PathBuf], file_name: &OsStr) -> bool {
    paths.iter().any(|path| path.file_name() == Some(file_name))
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
        crate::watch_config(path.display().to_string(), Box::new(Forward(sender)));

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
}
