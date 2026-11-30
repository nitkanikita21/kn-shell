//! Merging the trees of several config files ("layers"), the later over the earlier.
//!
//! The rule knows nothing of the schema:
//!
//! * a top-level node is identified by its name and its first argument when that is a
//!   string: `bar "main"`, `theme`;
//! * a node of a later layer with the identity of an earlier one replaces it in place: its
//!   properties win key by key, its arguments replace the earlier ones when it has any,
//!   and its children replace the earlier children as a whole when it has any (a list of
//!   widgets is never mixed from two files);
//! * a node with a new identity is appended.
//!
//! Every node keeps a `"file"` field naming the layer it came from, so an error found later
//! points at the right file. A merged node names the latest layer that changed it.

use serde_json::{Map, Value};

/// Merges `layers`, each a tree as `kdl_to_json` writes it, the later over the earlier. The
/// result's `"file"` is the first layer's.
pub(crate) fn merge(layers: &[Value]) -> Value {
    let mut nodes: Vec<Value> = Vec::new();
    for layer in layers {
        let file = layer.get("file").cloned().unwrap_or(Value::Null);
        let Some(layer_nodes) = layer.get("nodes").and_then(Value::as_array) else { continue };
        for node in layer_nodes {
            let mut node = node.clone();
            mark(&mut node, &file);
            match nodes.iter_mut().find(|earlier| same_identity(earlier, &node)) {
                Some(earlier) => overlay(earlier, node),
                None => nodes.push(node),
            }
        }
    }
    let file = layers.first().and_then(|layer| layer.get("file")).cloned().unwrap_or(Value::Null);
    let mut tree = Map::new();
    tree.insert("file".into(), file);
    tree.insert("nodes".into(), Value::Array(nodes));
    Value::Object(tree)
}

/// Writes `file` into the node and all of its children.
fn mark(node: &mut Value, file: &Value) {
    let Some(object) = node.as_object_mut() else { return };
    object.insert("file".into(), file.clone());
    if let Some(children) = object.get_mut("children").and_then(Value::as_array_mut) {
        for child in children {
            mark(child, file);
        }
    }
}

fn identity(node: &Value) -> (Option<&str>, Option<&str>) {
    let name = node.get("name").and_then(Value::as_str);
    let first = node.get("args").and_then(Value::as_array).and_then(|args| args.first()).and_then(Value::as_str);
    (name, first)
}

fn same_identity(a: &Value, b: &Value) -> bool {
    identity(a) == identity(b)
}

fn non_empty_array(node: &Value, key: &str) -> bool {
    node.get(key).and_then(Value::as_array).is_some_and(|items| !items.is_empty())
}

fn overlay(earlier: &mut Value, later: Value) {
    let (Some(target), Value::Object(mut source)) = (earlier.as_object_mut(), later) else { return };
    if let Some(Value::Object(props)) = source.remove("props") {
        let merged = target.entry("props").or_insert_with(|| Value::Object(Map::new()));
        if let Some(merged) = merged.as_object_mut() {
            for (key, value) in props {
                merged.insert(key, value);
            }
        }
    }
    let later = Value::Object(source);
    for key in ["args", "children"] {
        if non_empty_array(&later, key) {
            target.insert(key.into(), later[key].clone());
        }
    }
    for key in ["file", "line"] {
        if let Some(value) = later.get(key) {
            target.insert(key.into(), value.clone());
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::config::tree::kdl_to_json;

    fn tree(text: &str, file: &str) -> Value {
        serde_json::from_str(&kdl_to_json(text, file).unwrap()).unwrap()
    }

    fn names(merged: &Value) -> Vec<String> {
        merged["nodes"].as_array().unwrap().iter().map(|node| {
            let first = node["args"].get(0).and_then(Value::as_str).unwrap_or("");
            format!("{} {first}", node["name"].as_str().unwrap()).trim().to_string()
        }).collect()
    }

    #[test]
    fn a_later_layer_overrides_properties_and_keeps_the_rest() {
        let merged = merge(&[
            tree("bar \"main\" position=\"top\" output=\"*\" {\n end { cpu; gpu }\n}\ntheme mode=\"dark\" tuning=\"vivid\"", "config.kdl"),
            tree("theme mode=\"light\"", "settings.kdl"),
        ]);
        assert_eq!(names(&merged), ["bar main", "theme"]);
        let theme = &merged["nodes"][1];
        assert_eq!(theme["props"]["mode"], "light");
        assert_eq!(theme["props"]["tuning"], "vivid");
        assert_eq!(theme["file"], "settings.kdl");
        assert_eq!(merged["nodes"][0]["file"], "config.kdl");
        assert_eq!(merged["file"], "config.kdl");
    }

    #[test]
    fn children_are_replaced_as_a_whole() {
        let merged = merge(&[
            tree("bar \"main\" {\n start { workspaces }\n end { cpu; gpu }\n}", "config.kdl"),
            tree("bar \"main\" position=\"bottom\"", "settings.kdl"),
            tree("bar \"main\" {\n end { ram }\n}", "third.kdl"),
        ]);
        let bar = &merged["nodes"][0];
        assert_eq!(bar["props"]["position"], "bottom");
        let sections: Vec<&str> = bar["children"].as_array().unwrap().iter().map(|c| c["name"].as_str().unwrap()).collect();
        assert_eq!(sections, ["end"]);
        assert_eq!(bar["children"][0]["children"][0]["name"], "ram");
        assert_eq!(bar["children"][0]["file"], "third.kdl");
    }

    #[test]
    fn nodes_with_other_identities_are_added_in_order() {
        let merged = merge(&[
            tree("bar \"main\"\ntheme", "config.kdl"),
            tree("bar \"second\"\nbar \"main\" position=\"bottom\"", "settings.kdl"),
        ]);
        assert_eq!(names(&merged), ["bar main", "theme", "bar second"]);
    }
}
