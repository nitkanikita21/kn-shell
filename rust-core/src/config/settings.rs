//! Editing the settings file: one property, or the children of one node, at a time.
//!
//! The GUI of the shell writes `settings.kdl` only through these functions. Everything else in
//! the file stays as it was, comments and formatting included. A node is found the way the
//! layers match nodes: by its name and its first argument (`bar "main"`, `theme`). A file that
//! does not parse is left untouched and the edit fails, so a hand-made typo is never
//! overwritten. Each write replaces the file at once (a temporary file renamed over it), so the
//! watcher never reads half of it.

use std::fmt;
use std::fs;
use std::io::ErrorKind;
use std::path::Path;
use std::sync::Mutex;

use kdl::{KdlDocument, KdlEntry, KdlNode, KdlValue};

/// A value of a setting.
#[derive(uniffi::Enum, Debug, Clone, PartialEq)]
pub enum SettingValue {
    Text { value: String },
    Integer { value: i64 },
    Decimal { value: f64 },
    Flag { value: bool },
}

impl From<SettingValue> for KdlValue {
    fn from(value: SettingValue) -> Self {
        match value {
            SettingValue::Text { value } => KdlValue::String(value),
            SettingValue::Integer { value } => KdlValue::Integer(value.into()),
            SettingValue::Decimal { value } => KdlValue::Float(value),
            SettingValue::Flag { value } => KdlValue::Bool(value),
        }
    }
}

/// Why an edit of the settings file did not happen.
#[derive(uniffi::Error, Debug, Clone, PartialEq)]
pub enum SettingsError {
    /// `reason` says which file and why (not `message`, which Kotlin's `Throwable` has already).
    Failed { reason: String },
}

impl fmt::Display for SettingsError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            SettingsError::Failed { reason } => f.write_str(reason),
        }
    }
}

impl std::error::Error for SettingsError {}

fn failed(message: impl Into<String>) -> SettingsError {
    SettingsError::Failed { reason: message.into() }
}

/// One edit at a time in this process: two edits must not read the same old file.
static WRITING: Mutex<()> = Mutex::new(());

/// Sets the property `key` of the node `name` (with the first argument `arg`, if given) to
/// `value`, adding the node when there is none.
pub(crate) fn set(path: &Path, name: &str, arg: Option<&str>, key: &str, value: SettingValue) -> Result<(), SettingsError> {
    edit(path, |document| {
        let node = find_or_add(document, name, arg);
        let mut entry = property(key, KdlValue::from(value));
        match node.entry_mut(key) {
            Some(existing) => {
                // The new value in the old place: the spacing around it stays.
                if let (Some(old), Some(new)) = (existing.format(), entry.format_mut()) {
                    new.leading = old.leading.clone();
                    new.trailing = old.trailing.clone();
                }
                *existing = entry;
            }
            None => {
                if let Some(format) = entry.format_mut() {
                    format.leading = " ".into();
                }
                node.entries_mut().push(entry);
            }
        }
        Ok(())
    })
}

/// Removes the property `key` of the node, or the whole node when `key` is `None`. A node left
/// with no properties and no children goes as well. Nothing to remove is not an error.
pub(crate) fn unset(path: &Path, name: &str, arg: Option<&str>, key: Option<&str>) -> Result<(), SettingsError> {
    edit(path, |document| {
        let Some(index) = position(document, name, arg) else { return Ok(()) };
        let nodes = document.nodes_mut();
        let drop_node = match key {
            None => true,
            Some(key) => {
                let node = &mut nodes[index];
                node.entries_mut().retain(|entry| entry.name().map(|name| name.value()) != Some(key));
                // The next entry takes the place of the removed one, with one space before it.
                if let Some(first) = node.entries_mut().first_mut() {
                    if let Some(format) = first.format_mut() {
                        if format.leading.trim().is_empty() && format.leading.len() > 1 {
                            format.leading = " ".into();
                        }
                    }
                }
                let has_props = node.entries().iter().any(|entry| entry.name().is_some());
                let has_children = node.children().is_some_and(|children| !children.nodes().is_empty());
                !has_props && !has_children
            }
        };
        if drop_node {
            nodes.remove(index);
        }
        Ok(())
    })
}

/// Replaces the children of the node with the nodes of the KDL text `children`; an empty text
/// removes them. Used for lists, such as the widgets of a bar section.
pub(crate) fn set_children(path: &Path, name: &str, arg: Option<&str>, children: &str) -> Result<(), SettingsError> {
    // The children keep the text they were given, one level in: wrapped in a node and parsed.
    let indented: String = children.trim().lines().map(|line| format!("    {line}\n")).collect();
    let wrapped = KdlDocument::parse(&format!("x {{\n{indented}}}\n"))
        .map_err(|error| failed(format!("the children do not parse: {error}")))?;
    let block = wrapped.nodes()[0].children().filter(|block| !block.nodes().is_empty()).cloned();
    edit(path, move |document| {
        let node = find_or_add(document, name, arg);
        match block {
            None => {
                node.clear_children();
                if let Some(format) = node.format_mut() {
                    format.before_children.clear();
                }
            }
            Some(block) => {
                let had_children = node.children().is_some();
                node.set_children(block);
                if !had_children {
                    if let Some(format) = node.format_mut() {
                        format.before_children = " ".into();
                    }
                }
            }
        }
        Ok(())
    })
}

/// Reads the file (none is an empty document), applies `change` and writes it back at once.
fn edit(path: &Path, change: impl FnOnce(&mut KdlDocument) -> Result<(), SettingsError>) -> Result<(), SettingsError> {
    let _writing = WRITING.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let text = match fs::read_to_string(path) {
        Ok(text) => text,
        Err(error) if error.kind() == ErrorKind::NotFound => String::new(),
        Err(error) => return Err(failed(format!("{}: {error}", path.display()))),
    };
    let mut document = KdlDocument::parse(&text)
        .map_err(|error| failed(format!("{} does not parse, so it is left as it is: {error}", path.display())))?;
    change(&mut document)?;

    let mut out = document.to_string();
    if !out.is_empty() && !out.ends_with('\n') {
        out.push('\n');
    }
    if let Some(parent) = path.parent().filter(|parent| !parent.as_os_str().is_empty()) {
        fs::create_dir_all(parent).map_err(|error| failed(format!("{}: {error}", parent.display())))?;
    }
    let temporary = path.with_file_name(format!(
        ".{}.{}.tmp",
        path.file_name().map(|name| name.to_string_lossy()).unwrap_or_default(),
        std::process::id(),
    ));
    fs::write(&temporary, out).map_err(|error| failed(format!("{}: {error}", temporary.display())))?;
    fs::rename(&temporary, path).map_err(|error| {
        let _ = fs::remove_file(&temporary);
        failed(format!("{}: {error}", path.display()))
    })
}

/// A property `key=value` as it is written by hand: strings in quotes.
fn property(key: &str, value: KdlValue) -> KdlEntry {
    let key_text = if is_plain(key) { key.to_string() } else { quote(key) };
    let value_text = match &value {
        KdlValue::String(text) => quote(text),
        other => other.to_string(),
    };
    KdlEntry::parse(&format!("{key_text}={value_text}")).unwrap_or_else(|_| KdlEntry::new_prop(key, value))
}

fn is_plain(key: &str) -> bool {
    let mut chars = key.chars();
    chars.next().is_some_and(|first| first.is_ascii_alphabetic())
        && chars.all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
}

/// A KDL quoted string.
fn quote(text: &str) -> String {
    let mut out = String::from("\"");
    for c in text.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if c.is_control() => out.push_str(&format!("\\u{{{:x}}}", c as u32)),
            c => out.push(c),
        }
    }
    out.push('"');
    out
}

fn matches(node: &KdlNode, name: &str, arg: Option<&str>) -> bool {
    let first = node.entries().iter().find(|entry| entry.name().is_none()).and_then(|entry| entry.value().as_string());
    node.name().value() == name && first == arg
}

fn position(document: &KdlDocument, name: &str, arg: Option<&str>) -> Option<usize> {
    document.nodes().iter().position(|node| matches(node, name, arg))
}

fn find_or_add<'a>(document: &'a mut KdlDocument, name: &str, arg: Option<&str>) -> &'a mut KdlNode {
    let index = match position(document, name, arg) {
        Some(index) => index,
        None => {
            // Written as text and parsed, so the new node looks hand-written: `bar "main"`.
            let name_text = if is_plain(name) { name.to_string() } else { quote(name) };
            let text = match arg {
                Some(arg) => format!("{name_text} {}", quote(arg)),
                None => name_text,
            };
            let node = KdlDocument::parse(&format!("{text}\n"))
                .ok()
                .and_then(|mut parsed| parsed.nodes_mut().pop())
                .unwrap_or_else(|| KdlNode::new(name));
            // The node before it may be the last line of a file without a final newline.
            if let Some(format) = document.nodes_mut().last_mut().and_then(KdlNode::format_mut) {
                if !format.trailing.contains('\n') {
                    format.trailing.push('\n');
                }
            }
            document.nodes_mut().push(node);
            document.nodes().len() - 1
        }
    };
    &mut document.nodes_mut()[index]
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn file(content: Option<&str>) -> std::path::PathBuf {
        let unique = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let dir = std::env::temp_dir().join(format!("kn-shell-settings-{}-{unique}", std::process::id()));
        fs::create_dir_all(&dir).unwrap();
        let path = dir.join("settings.kdl");
        if let Some(content) = content {
            fs::write(&path, content).unwrap();
        }
        path
    }

    fn text(value: &str) -> SettingValue {
        SettingValue::Text { value: value.into() }
    }

    #[test]
    fn creates_the_file_and_its_nodes() {
        let path = file(None);
        set(&path, "theme", None, "mode", text("light")).unwrap();
        set(&path, "bar", Some("main"), "position", text("bottom")).unwrap();
        set(&path, "bar", Some("main"), "output", text("*")).unwrap();
        let written = fs::read_to_string(&path).unwrap();
        let document = KdlDocument::parse(&written).unwrap();
        assert_eq!(document.nodes().len(), 2, "{written}");
        assert_eq!(document.nodes()[0].get("mode"), Some(&KdlValue::String("light".into())));
        let bar = &document.nodes()[1];
        assert_eq!(bar.get(0), Some(&KdlValue::String("main".into())));
        assert_eq!(bar.get("position"), Some(&KdlValue::String("bottom".into())));
        assert_eq!(bar.get("output"), Some(&KdlValue::String("*".into())));
    }

    #[test]
    fn keeps_comments_and_the_other_nodes() {
        let path = file(Some("// mine\ntheme mode=\"dark\"   tuning=\"vivid\"\nbar \"main\"\n"));
        set(&path, "theme", None, "mode", text("light")).unwrap();
        let written = fs::read_to_string(&path).unwrap();
        assert!(written.starts_with("// mine\ntheme mode=\"light\"   tuning=\"vivid\"\nbar \"main\"\n"), "{written}");
    }

    #[test]
    fn sets_typed_values() {
        let path = file(None);
        set(&path, "w", None, "count", SettingValue::Integer { value: 3 }).unwrap();
        set(&path, "w", None, "on", SettingValue::Flag { value: true }).unwrap();
        set(&path, "w", None, "ratio", SettingValue::Decimal { value: 0.5 }).unwrap();
        let document = KdlDocument::parse(&fs::read_to_string(&path).unwrap()).unwrap();
        let node = &document.nodes()[0];
        assert_eq!(node.get("count"), Some(&KdlValue::Integer(3)));
        assert_eq!(node.get("on"), Some(&KdlValue::Bool(true)));
        assert_eq!(node.get("ratio"), Some(&KdlValue::Float(0.5)));
    }

    #[test]
    fn unset_removes_a_property_then_the_empty_node() {
        let path = file(Some("theme mode=\"dark\" tuning=\"vivid\"\nbar \"main\" position=\"top\"\n"));
        unset(&path, "theme", None, Some("mode")).unwrap();
        assert!(fs::read_to_string(&path).unwrap().contains("theme tuning=\"vivid\""));
        unset(&path, "theme", None, Some("tuning")).unwrap();
        unset(&path, "bar", Some("other"), None).unwrap();
        assert_eq!(fs::read_to_string(&path).unwrap(), "bar \"main\" position=\"top\"\n");
        unset(&path, "bar", Some("main"), None).unwrap();
        assert_eq!(fs::read_to_string(&path).unwrap(), "");
    }

    #[test]
    fn replaces_the_children_of_a_node() {
        let path = file(Some("bar \"main\" {\n    end { cpu; gpu }\n}\n"));
        set_children(&path, "bar", Some("main"), "end { ram display=\"percent\" }").unwrap();
        let written = fs::read_to_string(&path).unwrap();
        assert_eq!(written, "bar \"main\" {\n    end { ram display=\"percent\" }\n}\n");
        let document = KdlDocument::parse(&fs::read_to_string(&path).unwrap()).unwrap();
        let end = &document.nodes()[0].children().unwrap().nodes()[0];
        assert_eq!(end.name().value(), "end");
        let widgets: Vec<&str> = end.children().unwrap().nodes().iter().map(|node| node.name().value()).collect();
        assert_eq!(widgets, ["ram"]);

        set_children(&path, "bar", Some("main"), "").unwrap();
        assert_eq!(fs::read_to_string(&path).unwrap(), "bar \"main\"\n");

        set_children(&path, "bar", Some("main"), "start { workspaces }\nend { cpu }").unwrap();
        assert_eq!(
            fs::read_to_string(&path).unwrap(),
            "bar \"main\" {\n    start { workspaces }\n    end { cpu }\n}\n",
        );
    }

    #[test]
    fn strings_are_quoted_and_escaped() {
        let path = file(None);
        set(&path, "bar", Some("main"), "label", text("say \"hi\"\n")).unwrap();
        set(&path, "bar", Some("main"), "output", text("*")).unwrap();
        let written = fs::read_to_string(&path).unwrap();
        assert_eq!(written, "bar \"main\" label=\"say \\\"hi\\\"\\n\" output=\"*\"\n");
        let document = KdlDocument::parse(&written).unwrap();
        assert_eq!(document.nodes()[0].get("label"), Some(&KdlValue::String("say \"hi\"\n".into())));
    }

    #[test]
    fn a_node_is_added_after_a_last_line_without_a_newline() {
        let path = file(Some("theme mode=\"dark\""));
        set(&path, "bar", Some("main"), "position", text("top")).unwrap();
        assert_eq!(fs::read_to_string(&path).unwrap(), "theme mode=\"dark\"\nbar \"main\" position=\"top\"\n");
    }

    #[test]
    fn a_broken_file_is_left_alone() {
        let path = file(Some("theme {\n"));
        assert!(set(&path, "theme", None, "mode", text("light")).is_err());
        assert_eq!(fs::read_to_string(&path).unwrap(), "theme {\n");
        assert!(set_children(&path, "bar", None, "end {").is_err());
    }
}
