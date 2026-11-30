//! NVIDIA cards through NVML, which the driver ships. The library is loaded at run time, so the
//! shell starts on a machine without it.

use std::ffi::OsStr;

use nvml_wrapper::enum_wrappers::device::{Clock, TemperatureSensor};
use nvml_wrapper::Nvml;

use crate::GpuStats;

const LIBRARY: &str = "libnvidia-ml.so.1";

#[derive(Default)]
pub(super) struct Nvidia {
    /// `None` until a card that is awake asks for it: starting NVML wakes the cards.
    library: Option<Option<Nvml>>,
}

impl Nvidia {
    fn library(&mut self) -> Option<&Nvml> {
        self.library
            .get_or_insert_with(|| {
                Nvml::builder()
                    .lib_path(OsStr::new(LIBRARY))
                    .init()
                    .inspect_err(|error| eprintln!("[rust/gpu] NVML is not available: {error}"))
                    .ok()
            })
            .as_ref()
    }

    pub(super) fn read(&mut self, mut stats: GpuStats) -> GpuStats {
        let Some(device) = self.library().and_then(|nvml| nvml.device_by_pci_bus_id(stats.id.as_str()).ok()) else {
            return stats;
        };
        // Each reading fails on its own: not every card or driver supports all of them.
        if let Ok(name) = device.name() {
            stats.name = name;
        }
        stats.usage_percent = device.utilization_rates().ok().map(|use_| use_.gpu as f32);
        if let Ok(memory) = device.memory_info() {
            stats.memory_used_bytes = Some(memory.used);
            stats.memory_total_bytes = Some(memory.total);
        }
        stats.temperature_celsius = device.temperature(TemperatureSensor::Gpu).ok().map(|degrees| degrees as f32);
        stats.frequency_mhz = device.clock_info(Clock::Graphics).ok();
        stats.power_watts = device.power_usage().ok().map(|milliwatts| milliwatts as f32 / 1000.0);
        stats.encoder_percent = device.encoder_utilization().ok().map(|use_| use_.utilization as f32);
        stats.decoder_percent = device.decoder_utilization().ok().map(|use_| use_.utilization as f32);
        stats
    }
}
