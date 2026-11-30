//! RAM and swap from `/proc/meminfo`.

use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use super::{read_text, start_poller};
use crate::{publish_memory, MemoryStats};

/// The value of a `/proc/meminfo` line in bytes (the file counts in KiB).
fn field(meminfo: &str, name: &str) -> Option<u64> {
    meminfo.lines().find_map(|line| {
        let rest = line.strip_prefix(name)?.strip_prefix(':')?;
        rest.split_whitespace().next()?.parse::<u64>().ok().map(|kib| kib * 1024)
    })
}

pub fn sample(root: &Path) -> MemoryStats {
    let meminfo = read_text(root.join("proc/meminfo")).unwrap_or_default();
    let total = field(&meminfo, "MemTotal");
    let available = field(&meminfo, "MemAvailable");
    let swap_total = field(&meminfo, "SwapTotal");
    let swap_free = field(&meminfo, "SwapFree");
    MemoryStats {
        total_bytes: total,
        available_bytes: available,
        used_bytes: total.zip(available).map(|(total, available)| total.saturating_sub(available)),
        swap_total_bytes: swap_total,
        swap_used_bytes: swap_total.zip(swap_free).map(|(total, free)| total.saturating_sub(free)),
    }
}

pub(crate) fn ensure_started() {
    static STARTED: OnceLock<()> = OnceLock::new();
    start_poller(
        &STARTED,
        &crate::listeners::MEMORY,
        "kn-memory",
        || PathBuf::from("/"),
        None,
        |root, _| publish_memory(sample(root)),
    );
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::stats::fixture::Fixture;

    #[test]
    fn used_memory_is_what_is_not_available() {
        let tree = Fixture::new();
        tree.file(
            "proc/meminfo",
            "MemTotal: 1000 kB\nMemFree: 100 kB\nMemAvailable: 400 kB\nSwapCached: 7 kB\n\
             SwapTotal: 500 kB\nSwapFree: 450 kB\n",
        );
        let stats = sample(tree.root());
        assert_eq!(stats.total_bytes, Some(1000 * 1024));
        assert_eq!(stats.used_bytes, Some(600 * 1024));
        assert_eq!(stats.available_bytes, Some(400 * 1024));
        assert_eq!(stats.swap_total_bytes, Some(500 * 1024));
        assert_eq!(stats.swap_used_bytes, Some(50 * 1024));
    }

    #[test]
    fn missing_lines_are_unknown() {
        let tree = Fixture::new();
        tree.file("proc/meminfo", "MemTotal: 1000 kB\n");
        let stats = sample(tree.root());
        assert_eq!(stats.total_bytes, Some(1000 * 1024));
        assert_eq!(stats.used_bytes, None);
        assert_eq!(stats.swap_used_bytes, None);
    }
}
