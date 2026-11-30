//! User configuration: a KDL file parsed into a JSON tree and watched for changes.
//!
//! * `tree` converts KDL text into the JSON form Kotlin maps onto its config classes,
//! * `watch` reads the file, watches its directory and publishes a [`ConfigEvent`]
//!   whenever the parsed result changes.
//!
//! Rust knows nothing about the config schema; the tree only mirrors the KDL structure.

mod tree;
mod watch;

pub use watch::{ConfigEvent, ConfigListener};

pub(crate) use watch::{parse, watch};
