//! AMD cards from the files of the `amdgpu` driver. It does not tell the load of the video
//! engines, so there are no encoder and decoder readings.

use std::path::Path;
use std::time::Duration;

use super::{hwmon, Card};
use crate::stats::read_number;
use crate::GpuStats;

pub(super) fn read(card: &Card, mut stats: GpuStats) -> GpuStats {
    let device = &card.device;
    stats.usage_percent = average_busy(&device.join("gpu_busy_percent"));
    stats.memory_used_bytes = read_number(device.join("mem_info_vram_used"));
    stats.memory_total_bytes = read_number(device.join("mem_info_vram_total"));

    if let Some(hwmon) = hwmon(device) {
        // `temp1` is the edge sensor, `freq1` the shader clock.
        stats.temperature_celsius =
            read_number::<i64>(hwmon.join("temp1_input")).map(|millis| millis as f32 / 1000.0);
        stats.frequency_mhz = read_number::<u64>(hwmon.join("freq1_input")).map(|hz| (hz / 1_000_000) as u32);
        // Which of the two exists depends on the card.
        stats.power_watts = read_number::<u64>(hwmon.join("power1_average"))
            .or_else(|| read_number(hwmon.join("power1_input")))
            .map(|microwatts| microwatts as f32 / 1_000_000.0);
    }
    stats
}

/// How many times, and how far apart, the load is read for one sample.
const BUSY_READS: u32 = 10;
const BUSY_GAP: Duration = Duration::from_millis(20);

/// The mean of [`BUSY_READS`] readings of `gpu_busy_percent`. The file holds the load of this very
/// moment, so one reading a second is 0 most of the time on a desktop that draws in short bursts.
fn average_busy(path: &Path) -> Option<f32> {
    let mut sum = 0.0;
    for i in 0..BUSY_READS {
        if i > 0 {
            std::thread::sleep(BUSY_GAP);
        }
        sum += read_number::<f32>(path)?;
    }
    Some(sum / BUSY_READS as f32)
}

#[cfg(test)]
mod tests {
    use std::time::Instant;

    use crate::stats::fixture::Fixture;
    use crate::stats::gpu::{tests::card, GpuSampler};

    #[test]
    fn reads_what_amdgpu_reports() {
        let tree = Fixture::new();
        card(&tree, 0, "0000:03:00.0", "0x1002");
        let device = "sys/devices/0000:03:00.0";
        tree.file(&format!("{device}/gpu_busy_percent"), "37\n")
            .file(&format!("{device}/mem_info_vram_used"), "1000")
            .file(&format!("{device}/mem_info_vram_total"), "8000")
            .file(&format!("{device}/hwmon/hwmon4/temp1_input"), "55000")
            .file(&format!("{device}/hwmon/hwmon4/freq1_input"), "2100000000")
            .file(&format!("{device}/hwmon/hwmon4/power1_average"), "95500000");

        let gpu = GpuSampler::new(tree.root()).sample(Instant::now()).remove(0);
        assert_eq!(gpu.usage_percent, Some(37.0));
        assert_eq!(gpu.memory_used_bytes, Some(1000));
        assert_eq!(gpu.memory_total_bytes, Some(8000));
        assert_eq!(gpu.temperature_celsius, Some(55.0));
        assert_eq!(gpu.frequency_mhz, Some(2100));
        assert_eq!(gpu.power_watts, Some(95.5));
        assert_eq!(gpu.encoder_percent, None);
    }

    #[test]
    fn an_integrated_card_with_fewer_files_still_reports() {
        let tree = Fixture::new();
        card(&tree, 0, "0000:0a:00.0", "0x1002");
        tree.file("sys/devices/0000:0a:00.0/gpu_busy_percent", "0")
            .file("sys/devices/0000:0a:00.0/hwmon/hwmon1/power1_input", "7000000");

        let gpu = GpuSampler::new(tree.root()).sample(Instant::now()).remove(0);
        assert_eq!(gpu.usage_percent, Some(0.0));
        assert_eq!(gpu.power_watts, Some(7.0));
        assert_eq!(gpu.memory_total_bytes, None);
        assert_eq!(gpu.temperature_celsius, None);
    }
}
