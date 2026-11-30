//! User configuration: KDL files parsed into one JSON tree and watched for changes.
//!
//! * `tree` converts KDL text into the JSON form Kotlin maps onto its config classes,
//! * `layers` merges the trees of several files, the later over the earlier,
//! * `settings` edits one property or one node of the settings file, keeping the rest,
//! * `watch` reads the files, watches their directories and publishes a [`ConfigEvent`]
//!   whenever the merged result changes.
//!
//! Rust knows nothing about the config schema; the tree only mirrors the KDL structure.

mod layers;
mod settings;
mod tree;
mod watch;

pub use settings::{SettingValue, SettingsError};
pub use watch::{ConfigEvent, ConfigListener};

pub(crate) use settings::{set as set_setting, set_children as set_setting_children, unset as unset_setting};

pub(crate) use watch::{parse, read_layers, watch};
