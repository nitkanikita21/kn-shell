//! Statistics of the machine: processor, memory, graphics cards, disks and temperature sensors.
//!
//! Every submodule has a sampler that reads `/proc` and `/sys` below a root directory, so tests
//! run it against a made up tree. A value the machine does not report is `None`, never zero.
//!
//! The samplers are public for `examples/stats_dump.rs`; Kotlin reaches them through the
//! `subscribe_*` exports, which start one polling thread per service.

pub mod cpu;
pub mod disks;
pub mod gpu;
pub mod memory;
pub mod sensors;

#[cfg(test)]
mod fixture;

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use crate::listeners::Audience;
use std::time::{Duration, Instant};

/// How often every service samples the machine.
pub(crate) const POLL: Duration = Duration::from_secs(1);

/// Starts the thread of a service once: `sample` is called every [`POLL`] with the current time,
/// while [`audience`] has listeners. Without any the thread sleeps until the next subscription.
///
/// `prime`, where rates are computed from counters, takes the first sample one interval before
/// the first published one, and again after a pause, whose counters would give an average over it.
pub(crate) fn start_poller<T: 'static>(
    started: &'static OnceLock<()>,
    audience: &'static dyn Audience,
    name: &str,
    init: fn() -> T,
    prime: Option<fn(&mut T, Instant)>,
    sample: fn(&mut T, Instant),
) {
    started.get_or_init(|| {
        std::thread::Builder::new()
            .name(name.into())
            .spawn(move || {
                let mut sampler = init();
                let mut fresh = true;
                loop {
                    fresh |= audience.wait_for_listeners();
                    if fresh {
                        fresh = false;
                        if let Some(prime) = prime {
                            prime(&mut sampler, Instant::now());
                            std::thread::sleep(POLL);
                        }
                    }
                    sample(&mut sampler, Instant::now());
                    std::thread::sleep(POLL);
                }
            })
            .expect("failed to spawn a statistics thread");
    });
}

/// The trimmed text of a file, `None` when it cannot be read or is empty.
pub(crate) fn read_text(path: impl AsRef<Path>) -> Option<String> {
    let text = fs::read_to_string(path).ok()?;
    let text = text.trim();
    (!text.is_empty()).then(|| text.to_string())
}

/// The number a sysfs file holds.
pub(crate) fn read_number<T: std::str::FromStr>(path: impl AsRef<Path>) -> Option<T> {
    read_text(path)?.parse().ok()
}

/// The entries of a directory sorted by name; empty when it cannot be read.
pub(crate) fn list_dir(path: impl AsRef<Path>) -> Vec<PathBuf> {
    let mut entries: Vec<PathBuf> = fs::read_dir(path)
        .map(|dir| dir.flatten().map(|entry| entry.path()).collect())
        .unwrap_or_default();
    entries.sort();
    entries
}

pub(crate) fn file_name(path: &Path) -> String {
    path.file_name().map(|name| name.to_string_lossy().into_owned()).unwrap_or_default()
}

/// Whether the device in `device` (a sysfs device directory) is powered down by runtime power
/// management. Reading its sensors would wake it.
pub(crate) fn is_suspended(device: &Path) -> bool {
    matches!(
        read_text(device.join("power/runtime_status")).as_deref(),
        Some("suspended" | "suspending")
    )
}
