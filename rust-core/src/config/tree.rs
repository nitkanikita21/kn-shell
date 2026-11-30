//! KDL text → JSON tree.
//!
//! The tree mirrors the KDL document without any schema:
//!
//! ```json
//! {"file":"<file>","nodes":[NODE,...]}
//! NODE = {"name":"bar","line":3,"args":[ARG,...],"props":{"key":ARG,...},"children":[NODE,...]}
//! ARG  = JSON string | number | true/false | null
//! ```
//!
//! Type annotations such as `(u8)5` are dropped. Integers that do not fit in `i64` and
//! floats are written as JSON numbers; a non-finite float has no JSON form and becomes
//! `null`. A property repeated in the same node keeps the position of its first occurrence
//! and the value of its last one, as KDL specifies.

use kdl::{KdlDocument, KdlNode, KdlValue};

/// Converts KDL text into the JSON tree described in the module docs.
///
/// `file` is only used for the `"file"` field and in error messages, which have the form
/// `<file>:<line>:<col>: <message>` (1-based line and column). Several diagnostics are joined
/// with newlines.
pub(crate) fn kdl_to_json(text: &str, file: &str) -> Result<String, String> {
    let index = LineIndex::new(text);
    let document = KdlDocument::parse(text).map_err(|error| {
        if error.diagnostics.is_empty() {
            return format!("{file}: {error}");
        }
        error
            .diagnostics
            .iter()
            .map(|diagnostic| {
                let (line, col) = index.locate(diagnostic.span.offset());
                format!("{file}:{line}:{col}: {diagnostic}")
            })
            .collect::<Vec<_>>()
            .join("\n")
    })?;

    let mut out = String::from("{\"file\":");
    push_string(&mut out, file);
    out.push_str(",\"nodes\":");
    push_nodes(&mut out, document.nodes(), &index);
    out.push('}');
    Ok(out)
}

/// Maps character offsets of the source text to 1-based `(line, column)` pairs.
struct LineIndex {
    /// Character offset of the first character of every line.
    line_starts: Vec<usize>,
}

impl LineIndex {
    fn new(text: &str) -> Self {
        let mut line_starts = vec![0];
        for (offset, ch) in text.chars().enumerate() {
            if ch == '\n' {
                line_starts.push(offset + 1);
            }
        }
        Self { line_starts }
    }

    fn locate(&self, offset: usize) -> (usize, usize) {
        // Number of line starts at or before `offset` is the 1-based line number.
        let line = self
            .line_starts
            .partition_point(|&start| start <= offset)
            .max(1);
        let column = offset.saturating_sub(self.line_starts[line - 1]) + 1;
        (line, column)
    }
}

fn push_nodes(out: &mut String, nodes: &[KdlNode], index: &LineIndex) {
    out.push('[');
    for (i, node) in nodes.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        push_node(out, node, index);
    }
    out.push(']');
}

fn push_node(out: &mut String, node: &KdlNode, index: &LineIndex) {
    let (line, _) = index.locate(node.span().offset());

    out.push_str("{\"name\":");
    push_string(out, node.name().value());
    out.push_str(",\"line\":");
    out.push_str(&line.to_string());

    // Arguments keep their order; properties are deduplicated (last value wins).
    let mut args = Vec::new();
    let mut props: Vec<(&str, &KdlValue)> = Vec::new();
    for entry in node.entries() {
        match entry.name() {
            None => args.push(entry.value()),
            Some(name) => {
                let key = name.value();
                match props.iter_mut().find(|(existing, _)| *existing == key) {
                    Some(slot) => slot.1 = entry.value(),
                    None => props.push((key, entry.value())),
                }
            }
        }
    }

    out.push_str(",\"args\":[");
    for (i, arg) in args.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        push_value(out, arg);
    }
    out.push_str("],\"props\":{");
    for (i, (key, value)) in props.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        push_string(out, key);
        out.push(':');
        push_value(out, value);
    }
    out.push_str("},\"children\":");

    let children = node.children().map(KdlDocument::nodes).unwrap_or_default();
    push_nodes(out, children, index);
    out.push('}');
}

fn push_value(out: &mut String, value: &KdlValue) {
    match value {
        KdlValue::String(text) => push_string(out, text),
        KdlValue::Integer(number) => match i64::try_from(*number) {
            Ok(number) => out.push_str(&number.to_string()),
            Err(_) => push_float(out, *number as f64),
        },
        KdlValue::Float(number) => push_float(out, *number),
        KdlValue::Bool(true) => out.push_str("true"),
        KdlValue::Bool(false) => out.push_str("false"),
        KdlValue::Null => out.push_str("null"),
    }
}

fn push_float(out: &mut String, number: f64) {
    match serde_json::Number::from_f64(number) {
        Some(number) => out.push_str(&number.to_string()),
        None => out.push_str("null"),
    }
}

fn push_string(out: &mut String, text: &str) {
    // Serializing a `str` cannot fail; serde_json takes care of JSON escaping.
    out.push_str(&serde_json::to_string(text).expect("serializing a string cannot fail"));
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn nested_nodes_args_and_props_of_every_type() {
        let text = r#"
            server "main" 8080 ratio=0.5 debug=#true tag=(u8)7 note=#null {
                tls enabled=#false
                (fmt)limits max=10 big=99999999999999999999999 neg=-3 {
                    retry
                }
            }
        "#;
        let json = kdl_to_json(text, "shell.kdl").unwrap();
        let expected = concat!(
            r#"{"file":"shell.kdl","nodes":[{"name":"server","line":2,"#,
            r#""args":["main",8080],"props":{"ratio":0.5,"debug":true,"tag":7,"note":null},"#,
            r#""children":[{"name":"tls","line":3,"args":[],"props":{"enabled":false},"children":[]},"#,
            r#"{"name":"limits","line":4,"args":[],"#,
            r#""props":{"max":10,"big":1e+23,"neg":-3},"#,
            r#""children":[{"name":"retry","line":5,"args":[],"props":{},"children":[]}]}]}]}"#,
        );
        assert_eq!(json, expected);
    }

    #[test]
    fn line_numbers_follow_the_node_start() {
        let text = "first\n\nsecond 1\n  third {\n    inner\n  }\n";
        let json = kdl_to_json(text, "a.kdl").unwrap();
        let value: serde_json::Value = serde_json::from_str(&json).unwrap();
        let nodes = value["nodes"].as_array().unwrap();
        assert_eq!(nodes[0]["line"], 1);
        assert_eq!(nodes[1]["line"], 3);
        assert_eq!(nodes[2]["line"], 4);
        assert_eq!(nodes[2]["children"][0]["line"], 5);
    }

    #[test]
    fn duplicate_props_keep_the_last_value_at_the_first_position() {
        let json = kdl_to_json("node a=1 b=2 a=3\n", "dup.kdl").unwrap();
        assert_eq!(
            json,
            r#"{"file":"dup.kdl","nodes":[{"name":"node","line":1,"args":[],"props":{"a":3,"b":2},"children":[]}]}"#
        );
    }

    #[test]
    fn empty_document_has_no_nodes() {
        let json = kdl_to_json("", "empty.kdl").unwrap();
        assert_eq!(json, r#"{"file":"empty.kdl","nodes":[]}"#);
        let json = kdl_to_json("// only a comment\n", "empty.kdl").unwrap();
        assert_eq!(json, r#"{"file":"empty.kdl","nodes":[]}"#);
    }

    #[test]
    fn syntax_error_reports_file_line_and_column() {
        let error = kdl_to_json("good 1\nbad {\n", "broken.kdl").unwrap_err();
        assert!(
            error.starts_with("broken.kdl:"),
            "unexpected message: {error}"
        );
        let location: Vec<&str> = error.splitn(4, ':').collect();
        assert_eq!(location.len(), 4, "unexpected message: {error}");
        assert!(location[1].parse::<usize>().unwrap() >= 1);
        assert!(location[2].parse::<usize>().unwrap() >= 1);
        assert!(!location[3].trim().is_empty());
    }

    #[test]
    fn columns_count_characters_not_bytes() {
        // "é" is two bytes in UTF-8; the error must still point at the `=` on line 1.
        let error = kdl_to_json("name=\"é\" x=\n", "utf.kdl").unwrap_err();
        assert!(
            error.starts_with("utf.kdl:1:"),
            "unexpected message: {error}"
        );
    }

    #[test]
    fn strings_are_json_escaped() {
        let json = kdl_to_json(r#"say "a \"quoted\"\nline""#, "esc.kdl").unwrap();
        let value: serde_json::Value = serde_json::from_str(&json).unwrap();
        assert_eq!(value["nodes"][0]["args"][0], "a \"quoted\"\nline");
    }
}
