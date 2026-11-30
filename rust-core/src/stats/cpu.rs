//! Processor load from `/proc/stat`, frequency from cpufreq and temperature from `hwmon`.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use super::{file_name, list_dir, read_number, read_text, start_poller};
use crate::{publish_cpu, CpuCore, CpuStats};

/// Drivers of processor temperature sensors.
const TEMPERATURE_CHIPS: [&str; 4] = ["k10temp", "zenpower", "coretemp", "cpu_thermal"];
/// Labels of the sensor that stands for the whole processor, the best first. `Tdie` is the real
/// temperature where `Tctl` carries an offset.
const TEMPERATURE_LABELS: [&str; 3] = ["Tdie", "Tctl", "Package id 0"];

#[derive(Clone, Copy)]
struct Times {
    total: u64,
    idle: u64,
}

impl Times {
    /// The share of the time between `previous` and `self` that was not idle, in percent.
    fn usage_since(self, previous: Times) -> Option<f32> {
        let total = self.total.saturating_sub(previous.total);
        if total == 0 {
            return None;
        }
        let idle = self.idle.saturating_sub(previous.idle).min(total);
        Some((total - idle) as f32 / total as f32 * 100.0)
    }
}

/// The `cpu` lines of `/proc/stat`: `None` is the sum of all processors.
fn parse_stat(text: &str) -> Vec<(Option<u32>, Times)> {
    text.lines()
        .filter_map(|line| {
            let mut fields = line.split_whitespace();
            let name = fields.next()?.strip_prefix("cpu")?;
            let id = if name.is_empty() { None } else { Some(name.parse().ok()?) };
            // user nice system idle iowait irq softirq steal; the guest times that follow are
            // counted in user and nice already.
            let values: Vec<u64> = fields.take(8).filter_map(|value| value.parse().ok()).collect();
            if values.len() < 4 {
                return None;
            }
            let idle = values[3] + values.get(4).copied().unwrap_or(0);
            Some((id, Times { total: values.iter().sum(), idle }))
        })
        .collect()
}

pub struct CpuSampler {
    root: PathBuf,
    previous: HashMap<Option<u32>, Times>,
}

impl CpuSampler {
    pub fn new(root: impl Into<PathBuf>) -> Self {
        Self { root: root.into(), previous: HashMap::new() }
    }

    /// Loads are measured since the previous call; the first call has none.
    pub fn sample(&mut self) -> CpuStats {
        let times = read_text(self.root.join("proc/stat")).map(|text| parse_stat(&text)).unwrap_or_default();

        let mut usage_percent = None;
        let mut cores = Vec::new();
        for &(id, current) in &times {
            let usage = self.previous.get(&id).and_then(|&previous| current.usage_since(previous));
            match id {
                None => usage_percent = usage,
                Some(id) => cores.push(CpuCore {
                    id,
                    usage_percent: usage,
                    frequency_mhz: self.frequency_mhz(id),
                }),
            }
        }
        self.previous = times.into_iter().collect();

        let frequencies: Vec<u64> = cores.iter().filter_map(|core| core.frequency_mhz.map(u64::from)).collect();
        let frequency_mhz = (!frequencies.is_empty())
            .then(|| (frequencies.iter().sum::<u64>() / frequencies.len() as u64) as u32);

        CpuStats {
            usage_percent,
            frequency_mhz,
            temperature_celsius: temperature(&self.root),
            cores,
        }
    }

    fn frequency_mhz(&self, core: u32) -> Option<u32> {
        let path = self.root.join(format!("sys/devices/system/cpu/cpu{core}/cpufreq/scaling_cur_freq"));
        read_number::<u32>(path).map(|khz| khz / 1000)
    }
}

fn temperature(root: &Path) -> Option<f32> {
    let chip = list_dir(root.join("sys/class/hwmon"))
        .into_iter()
        .find(|chip| read_text(chip.join("name")).is_some_and(|name| TEMPERATURE_CHIPS.contains(&name.as_str())))?;

    let labelled = TEMPERATURE_LABELS.iter().find_map(|wanted| {
        list_dir(&chip).into_iter().find_map(|file| {
            let name = file_name(&file);
            let sensor = name.strip_suffix("_label")?;
            (read_text(&file)? == *wanted).then(|| chip.join(format!("{sensor}_input")))
        })
    });
    let input = labelled.unwrap_or_else(|| chip.join("temp1_input"));
    read_number::<i64>(input).map(|millis| millis as f32 / 1000.0)
}

pub(crate) fn ensure_started() {
    static STARTED: OnceLock<()> = OnceLock::new();
    start_poller(
        &STARTED,
        &crate::listeners::CPU,
        "kn-cpu",
        || CpuSampler::new("/"),
        Some(|sampler: &mut CpuSampler, _| {
            sampler.sample();
        }),
        |sampler, _| publish_cpu(sampler.sample()),
    );
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::stats::fixture::Fixture;

    #[test]
    fn loads_are_measured_between_two_samples() {
        let tree = Fixture::new();
        tree.file("proc/stat", "cpu  100 0 100 700 100 0 0 0 50 0\ncpu0 100 0 100 700 100 0 0 0 50 0\nintr 5\n");
        let mut sampler = CpuSampler::new(tree.root());

        let first = sampler.sample();
        assert_eq!(first.usage_percent, None);
        assert_eq!(first.cores.len(), 1);
        assert_eq!(first.cores[0].usage_percent, None);

        // 300 busy and 100 idle ticks more; the guest column does not count twice.
        tree.file("proc/stat", "cpu  300 0 200 780 120 0 0 0 250 0\ncpu0 300 0 200 780 120 0 0 0 250 0\n");
        let second = sampler.sample();
        assert_eq!(second.usage_percent, Some(75.0));
        assert_eq!(second.cores[0].usage_percent, Some(75.0));
    }

    #[test]
    fn a_core_that_appears_has_no_load_yet() {
        let tree = Fixture::new();
        tree.file("proc/stat", "cpu 1 0 0 1\ncpu0 1 0 0 1\n");
        let mut sampler = CpuSampler::new(tree.root());
        sampler.sample();

        tree.file("proc/stat", "cpu 2 0 0 2\ncpu0 2 0 0 2\ncpu1 5 0 0 5\n");
        let stats = sampler.sample();
        assert_eq!(stats.cores[0].usage_percent, Some(50.0));
        assert_eq!(stats.cores[1].usage_percent, None);
    }

    #[test]
    fn frequency_is_the_mean_of_the_cores_that_report_it() {
        let tree = Fixture::new();
        tree.file("proc/stat", "cpu 1 0 0 1\ncpu0 1 0 0 1\ncpu1 1 0 0 1\ncpu2 1 0 0 1\n")
            .file("sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq", "3000000\n")
            .file("sys/devices/system/cpu/cpu1/cpufreq/scaling_cur_freq", "4000000\n");

        let stats = CpuSampler::new(tree.root()).sample();
        assert_eq!(stats.cores[0].frequency_mhz, Some(3000));
        assert_eq!(stats.cores[2].frequency_mhz, None);
        assert_eq!(stats.frequency_mhz, Some(3500));
    }

    #[test]
    fn temperature_prefers_the_die_sensor() {
        let tree = Fixture::new();
        tree.file("sys/class/hwmon/hwmon0/name", "nvme")
            .file("sys/class/hwmon/hwmon0/temp1_input", "30000")
            .file("sys/class/hwmon/hwmon1/name", "k10temp")
            .file("sys/class/hwmon/hwmon1/temp1_label", "Tctl")
            .file("sys/class/hwmon/hwmon1/temp1_input", "70000")
            .file("sys/class/hwmon/hwmon1/temp2_label", "Tdie")
            .file("sys/class/hwmon/hwmon1/temp2_input", "60500");

        assert_eq!(temperature(tree.root()), Some(60.5));
    }

    #[test]
    fn nothing_to_read_gives_nothing_but_no_zeros() {
        let tree = Fixture::new();
        let stats = CpuSampler::new(tree.root()).sample();
        assert_eq!(stats.usage_percent, None);
        assert_eq!(stats.frequency_mhz, None);
        assert_eq!(stats.temperature_celsius, None);
        assert!(stats.cores.is_empty());
    }
}
