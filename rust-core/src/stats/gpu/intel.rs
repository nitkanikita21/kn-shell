//! Intel cards: clock, temperature and power from the files of the driver, load from the
//! performance counters of `i915`.
//!
//! The counters cover the whole machine, so the kernel gives them only to a process with
//! `CAP_PERFMON`, or to anyone when `kernel.perf_event_paranoid` is 0 or lower. Without that the
//! load is unknown. The newer `xe` driver counts its engines another way, which is not read.

use std::collections::HashMap;
use std::fs::File;
use std::io::Read;
use std::os::fd::{FromRawFd, OwnedFd};
use std::path::{Path, PathBuf};
use std::time::Instant;

use super::{hwmon, Card};
use crate::stats::{file_name, list_dir, read_number, read_text};
use crate::GpuStats;

/// The head of the kernel's `perf_event_attr`, in its first published size.
#[repr(C)]
#[derive(Default)]
struct PerfEventAttr {
    kind: u32,
    size: u32,
    config: u64,
    sample_period: u64,
    sample_type: u64,
    read_format: u64,
    flags: u64,
    wakeup_events: u32,
    bp_type: u32,
    config1: u64,
}

const PERF_FLAG_FD_CLOEXEC: libc::c_ulong = 8;

/// Opens a counter of the performance monitoring unit `kind` for all processes on `cpu`.
fn open_counter(kind: u32, config: u64, cpu: i32) -> std::io::Result<File> {
    let attr = PerfEventAttr {
        kind,
        size: std::mem::size_of::<PerfEventAttr>() as u32,
        config,
        ..Default::default()
    };
    // SAFETY: the kernel reads `size` bytes of `attr`, and a successful call returns a new
    // descriptor that nothing else owns.
    unsafe {
        let descriptor = libc::syscall(
            libc::SYS_perf_event_open,
            &attr as *const PerfEventAttr,
            -1 as libc::pid_t,
            cpu,
            -1 as libc::c_int,
            PERF_FLAG_FD_CLOEXEC,
        );
        if descriptor < 0 {
            return Err(std::io::Error::last_os_error());
        }
        Ok(File::from(OwnedFd::from_raw_fd(descriptor as i32)))
    }
}

/// The counter of one engine: how many nanoseconds it has been busy.
#[derive(Debug, PartialEq)]
struct BusyEvent {
    /// Such as `rcs0` (render) or `vcs0` (video).
    engine: String,
    config: u64,
}

/// The performance monitoring unit of the card: `i915` for an integrated one, `i915_` and the
/// address for a discrete one.
fn event_source(root: &Path, address: &str) -> Option<PathBuf> {
    let sources = root.join("sys/bus/event_source/devices");
    let own = sources.join(format!("i915_{}", address.replace(':', "_")));
    if own.exists() {
        return Some(own);
    }
    // The integrated card is always at this address.
    let shared = sources.join("i915");
    (address == "0000:00:02.0" && shared.exists()).then_some(shared)
}

fn busy_events(source: &Path) -> Vec<BusyEvent> {
    list_dir(source.join("events"))
        .into_iter()
        .filter_map(|file| {
            let name = file_name(&file);
            let engine = name.strip_suffix("-busy")?.to_string();
            let text = read_text(&file)?;
            let config = text.strip_prefix("config=0x")?;
            Some(BusyEvent { engine, config: u64::from_str_radix(config, 16).ok()? })
        })
        .collect()
}

/// The load of the card is that of its busiest engine.
fn load(before: &[u64], now: &[u64], elapsed_ns: u128) -> Option<f32> {
    if elapsed_ns == 0 {
        return None;
    }
    before
        .iter()
        .zip(now)
        .map(|(before, now)| (now.saturating_sub(*before) as f64 / elapsed_ns as f64 * 100.0) as f32)
        .reduce(f32::max)
        .map(|percent| percent.min(100.0))
}

#[derive(Default)]
struct State {
    counters: Vec<File>,
    previous: Option<(Instant, Vec<u64>)>,
    energy: Option<(Instant, u64)>,
}

impl State {
    fn open(root: &Path, address: &str) -> Self {
        let mut state = State::default();
        let Some(source) = event_source(root, address) else { return state };
        let Some(kind) = read_number::<u32>(source.join("type")) else { return state };
        // `cpumask` names the processor the counters have to be opened on.
        let cpu = read_text(source.join("cpumask"))
            .and_then(|mask| mask.split(['-', ',']).next()?.parse().ok())
            .unwrap_or(0);
        for event in busy_events(&source) {
            match open_counter(kind, event.config, cpu) {
                Ok(counter) => state.counters.push(counter),
                Err(error) => {
                    eprintln!(
                        "[rust/gpu] no load of {address}: cannot open the counter of {}: {error}",
                        event.engine
                    );
                    state.counters.clear();
                    break;
                }
            }
        }
        state
    }

    fn load(&mut self, now: Instant) -> Option<f32> {
        if self.counters.is_empty() {
            return None;
        }
        let values: Vec<u64> = self
            .counters
            .iter_mut()
            .map(|counter| {
                let mut value = [0u8; 8];
                counter.read_exact(&mut value).ok().map(|()| u64::from_ne_bytes(value))
            })
            .collect::<Option<_>>()?;
        let usage = self.previous.as_ref().and_then(|(at, before)| {
            load(before, &values, now.duration_since(*at).as_nanos())
        });
        self.previous = Some((now, values));
        usage
    }

    /// Power from the growth of an energy counter in microjoules.
    fn power(&mut self, energy: u64, now: Instant) -> Option<f32> {
        let power = self.energy.and_then(|(at, before)| {
            let seconds = now.duration_since(at).as_secs_f64();
            let spent = energy.checked_sub(before)?;
            (seconds > 0.0).then(|| (spent as f64 / 1_000_000.0 / seconds) as f32)
        });
        self.energy = Some((now, energy));
        power
    }
}

#[derive(Default)]
pub(super) struct Intel {
    /// Open counters by PCI address.
    cards: HashMap<String, State>,
}

impl Intel {
    pub(super) fn read(&mut self, root: &Path, card: &Card, mut stats: GpuStats, now: Instant) -> GpuStats {
        let state = self
            .cards
            .entry(card.address.clone())
            .or_insert_with(|| State::open(root, &card.address));
        stats.usage_percent = state.load(now);

        // The actual clock where `i915` or `xe` puts it.
        stats.frequency_mhz = read_number(card.drm.join("gt_act_freq_mhz"))
            .or_else(|| read_number(card.device.join("tile0/gt0/freq0/act_freq")));

        // Only discrete cards have sensors of their own.
        if let Some(hwmon) = hwmon(&card.device) {
            stats.temperature_celsius = list_dir(&hwmon)
                .into_iter()
                .find(|file| {
                    let name = file_name(file);
                    name.starts_with("temp") && name.ends_with("_input")
                })
                .and_then(read_number::<i64>)
                .map(|millis| millis as f32 / 1000.0);
            stats.power_watts = read_number::<u64>(hwmon.join("energy1_input"))
                .and_then(|energy| state.power(energy, now));
        }
        stats
    }
}

#[cfg(test)]
mod tests {
    use std::time::Duration;

    use super::*;
    use crate::stats::fixture::Fixture;
    use crate::stats::gpu::{tests::card, GpuSampler};

    #[test]
    fn finds_the_busy_counters_of_a_card() {
        let tree = Fixture::new();
        let source = "sys/bus/event_source/devices/i915";
        tree.file(&format!("{source}/events/rcs0-busy"), "config=0x0\n")
            .file(&format!("{source}/events/rcs0-busy.unit"), "ns\n")
            .file(&format!("{source}/events/vcs0-busy"), "config=0x2000\n")
            .file(&format!("{source}/events/rcs0-wait"), "config=0x1\n");

        let found = event_source(tree.root(), "0000:00:02.0").unwrap();
        assert_eq!(
            busy_events(&found),
            [
                BusyEvent { engine: "rcs0".into(), config: 0 },
                BusyEvent { engine: "vcs0".into(), config: 0x2000 },
            ]
        );
        assert_eq!(event_source(tree.root(), "0000:03:00.0"), None);
    }

    #[test]
    fn a_discrete_card_has_its_own_counters() {
        let tree = Fixture::new();
        tree.file("sys/bus/event_source/devices/i915_0000_03_00.0/type", "30");
        let found = event_source(tree.root(), "0000:03:00.0").unwrap();
        assert!(found.ends_with("i915_0000_03_00.0"));
    }

    #[test]
    fn the_load_is_that_of_the_busiest_engine() {
        assert_eq!(load(&[0, 100], &[250, 600], 1000), Some(50.0));
        assert_eq!(load(&[0], &[2000], 1000), Some(100.0));
        assert_eq!(load(&[], &[], 1000), None);
        assert_eq!(load(&[0], &[1], 0), None);
    }

    #[test]
    fn clock_temperature_and_power_come_from_sysfs() {
        let tree = Fixture::new();
        card(&tree, 0, "0000:03:00.0", "0x8086");
        let hwmon = "sys/devices/0000:03:00.0/hwmon/hwmon2";
        tree.file("sys/class/drm/card0/gt_act_freq_mhz", "1300")
            .file(&format!("{hwmon}/temp1_input"), "48000")
            .file(&format!("{hwmon}/energy1_input"), "1000000");
        let mut sampler = GpuSampler::new(tree.root());
        let start = Instant::now();

        let first = sampler.sample(start).remove(0);
        assert_eq!(first.frequency_mhz, Some(1300));
        assert_eq!(first.temperature_celsius, Some(48.0));
        assert_eq!(first.power_watts, None);
        assert_eq!(first.usage_percent, None);

        tree.file(&format!("{hwmon}/energy1_input"), "41000000");
        let second = sampler.sample(start + Duration::from_secs(2)).remove(0);
        assert_eq!(second.power_watts, Some(20.0));
    }
}
