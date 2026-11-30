//! Every temperature `hwmon` knows about.
//!
//! The numbers of the `hwmonN` directories change from boot to boot, so a sensor is identified
//! by its chip, the device the chip sits on and the number of the input.

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;

use super::{file_name, is_suspended, list_dir, read_number, read_text, start_poller};
use crate::{publish_temperatures, TemperatureReading};

pub fn sample(root: &Path) -> Vec<TemperatureReading> {
    let mut readings = Vec::new();
    for directory in list_dir(root.join("sys/class/hwmon")) {
        let Some(chip) = read_text(directory.join("name")) else { continue };
        let device = fs::canonicalize(directory.join("device")).ok();
        let suspended = device.as_deref().is_some_and(is_suspended);
        let source = match &device {
            Some(device) => format!("{chip}:{}", file_name(device)),
            None => chip.clone(),
        };

        let mut inputs: Vec<(u32, PathBuf)> = list_dir(&directory)
            .into_iter()
            .filter_map(|file| {
                let name = file_name(&file);
                let number = name.strip_prefix("temp")?.strip_suffix("_input")?.parse().ok()?;
                Some((number, file))
            })
            .collect();
        inputs.sort();

        for (number, input) in inputs {
            let sensor = format!("temp{number}");
            // The label is read from the driver and does not touch the device.
            let label = read_text(directory.join(format!("{sensor}_label"))).unwrap_or_else(|| sensor.clone());
            let celsius = if suspended {
                None
            } else {
                read_number::<i64>(input).map(|millis| millis as f32 / 1000.0)
            };
            readings.push(TemperatureReading {
                id: format!("{source}/{sensor}"),
                chip: chip.clone(),
                label,
                celsius,
            });
        }
    }
    readings.sort_by(|a, b| a.id.cmp(&b.id));
    readings
}

pub(crate) fn ensure_started() {
    static STARTED: OnceLock<()> = OnceLock::new();
    start_poller(
        &STARTED,
        &crate::listeners::TEMPERATURES,
        "kn-sensors",
        || PathBuf::from("/"),
        None,
        |root, _| publish_temperatures(sample(root)),
    );
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::stats::fixture::Fixture;

    #[test]
    fn every_temperature_is_listed_with_a_stable_id() {
        let tree = Fixture::new();
        tree.link("sys/class/hwmon/hwmon3/device", "devices/0-0018")
            .file("sys/class/hwmon/hwmon3/name", "jc42")
            .file("sys/class/hwmon/hwmon3/temp1_input", "31500")
            .link("sys/class/hwmon/hwmon0/device", "devices/0000:00:18.3")
            .file("sys/class/hwmon/hwmon0/name", "k10temp")
            .file("sys/class/hwmon/hwmon0/temp10_input", "40000")
            .file("sys/class/hwmon/hwmon0/temp3_label", "Tccd1")
            .file("sys/class/hwmon/hwmon0/temp3_input", "47250")
            .file("sys/class/hwmon/hwmon0/fan1_input", "1200");

        let readings = sample(tree.root());
        let ids: Vec<&str> = readings.iter().map(|reading| reading.id.as_str()).collect();
        assert_eq!(ids, ["jc42:0-0018/temp1", "k10temp:0000:00:18.3/temp10", "k10temp:0000:00:18.3/temp3"]);
        assert_eq!(readings[0].label, "temp1");
        assert_eq!(readings[0].celsius, Some(31.5));
        assert_eq!(readings[2].label, "Tccd1");
        assert_eq!(readings[2].celsius, Some(47.25));
    }

    #[test]
    fn a_suspended_device_is_not_read() {
        let tree = Fixture::new();
        tree.link("sys/class/hwmon/hwmon0/device", "devices/gpu")
            .file("devices/gpu/power/runtime_status", "suspended")
            .file("sys/class/hwmon/hwmon0/name", "amdgpu")
            .file("sys/class/hwmon/hwmon0/temp1_input", "50000");

        let readings = sample(tree.root());
        assert_eq!(readings.len(), 1);
        assert_eq!(readings[0].celsius, None);
    }
}
