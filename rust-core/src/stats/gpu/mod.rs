//! Graphics cards: every card of `/sys/class/drm` made by NVIDIA, AMD or Intel.
//!
//! A card that runtime power management has powered down is listed as suspended and is not read:
//! asking it for numbers would wake it. A card that is awake and polled may in turn never get
//! idle enough to be powered down.

mod amd;
mod intel;
mod nvidia;
mod pci_ids;

use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;
use std::time::Instant;

use super::{file_name, is_suspended, list_dir, read_text, start_poller};
use crate::{publish_gpus, GpuPowerState, GpuStats, GpuVendor};

/// A card as `/sys` shows it.
pub(crate) struct Card {
    /// `/sys/class/drm/cardN`.
    pub(crate) drm: PathBuf,
    /// The PCI device behind it.
    pub(crate) device: PathBuf,
    /// PCI address, such as `0000:26:00.0`.
    pub(crate) address: String,
    pub(crate) vendor: GpuVendor,
}

fn discover(root: &Path) -> Vec<Card> {
    let mut cards: Vec<Card> = list_dir(root.join("sys/class/drm"))
        .into_iter()
        .filter(|path| {
            // `card1`, but not a connector such as `card1-DP-1`.
            file_name(path)
                .strip_prefix("card")
                .is_some_and(|number| !number.is_empty() && number.bytes().all(|byte| byte.is_ascii_digit()))
        })
        .filter_map(|drm| {
            let device = fs::canonicalize(drm.join("device")).ok()?;
            let vendor = match read_text(device.join("vendor"))?.as_str() {
                "0x10de" => GpuVendor::Nvidia,
                "0x1002" => GpuVendor::Amd,
                "0x8086" => GpuVendor::Intel,
                _ => return None,
            };
            Some(Card { address: file_name(&device), drm, device, vendor })
        })
        .collect();
    // The numbers of the cards depend on the order the drivers loaded in; the addresses do not.
    cards.sort_by(|a, b| a.address.cmp(&b.address));
    cards
}

/// A snapshot of the card with no readings.
pub(crate) fn unread(card: &Card, name: String, state: GpuPowerState) -> GpuStats {
    GpuStats {
        id: card.address.clone(),
        vendor: card.vendor,
        name,
        state,
        usage_percent: None,
        memory_used_bytes: None,
        memory_total_bytes: None,
        temperature_celsius: None,
        frequency_mhz: None,
        power_watts: None,
        encoder_percent: None,
        decoder_percent: None,
    }
}

pub struct GpuSampler {
    root: PathBuf,
    nvidia: nvidia::Nvidia,
    intel: intel::Intel,
    /// Names by PCI address: they do not change and some are costly to find.
    names: HashMap<String, String>,
}

impl GpuSampler {
    pub fn new(root: impl Into<PathBuf>) -> Self {
        Self {
            root: root.into(),
            nvidia: nvidia::Nvidia::default(),
            intel: intel::Intel::default(),
            names: HashMap::new(),
        }
    }

    pub fn sample(&mut self, now: Instant) -> Vec<GpuStats> {
        discover(&self.root)
            .iter()
            .map(|card| {
                let name = self
                    .names
                    .entry(card.address.clone())
                    .or_insert_with(|| pci_name(&self.root, card))
                    .clone();
                if is_suspended(&card.device) {
                    return unread(card, name, GpuPowerState::Suspended);
                }
                let stats = unread(card, name, GpuPowerState::Active);
                match card.vendor {
                    GpuVendor::Nvidia => self.nvidia.read(stats),
                    GpuVendor::Amd => amd::read(card, stats),
                    GpuVendor::Intel => self.intel.read(&self.root, card, stats, now),
                }
            })
            .collect()
    }
}

/// The name of a card without asking its driver, which would wake it.
fn pci_name(root: &Path, card: &Card) -> String {
    let product = read_text(card.device.join("product_name"));
    let from_database = || {
        let id = |file: &str| {
            let text = read_text(card.device.join(file))?;
            u16::from_str_radix(text.trim_start_matches("0x"), 16).ok()
        };
        pci_ids::device_name(root, id("vendor")?, id("device")?)
    };
    product.or_else(from_database).unwrap_or_else(|| {
        let vendor = match card.vendor {
            GpuVendor::Nvidia => "NVIDIA",
            GpuVendor::Amd => "AMD",
            GpuVendor::Intel => "Intel",
        };
        format!("{vendor} GPU")
    })
}

/// The first `hwmon` directory of a device.
pub(crate) fn hwmon(device: &Path) -> Option<PathBuf> {
    list_dir(device.join("hwmon")).into_iter().next()
}

pub(crate) fn ensure_started() {
    static STARTED: OnceLock<()> = OnceLock::new();
    start_poller(
        &STARTED,
        &crate::listeners::GPUS,
        "kn-gpu",
        || GpuSampler::new("/"),
        None,
        |sampler, now| publish_gpus(sampler.sample(now)),
    );
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::stats::fixture::Fixture;

    /// Adds a card of `vendor` at `address` to the tree.
    pub(super) fn card(tree: &Fixture, number: u32, address: &str, vendor: &str) {
        tree.link(&format!("sys/class/drm/card{number}/device"), &format!("sys/devices/{address}"))
            .file(&format!("sys/devices/{address}/vendor"), vendor)
            .file(&format!("sys/devices/{address}/device"), "0x1234");
    }

    #[test]
    fn every_card_of_a_known_vendor_is_listed_by_address() {
        let tree = Fixture::new();
        card(&tree, 0, "0000:03:00.0", "0x1002");
        card(&tree, 1, "0000:00:02.0", "0x8086");
        card(&tree, 2, "0000:04:00.0", "0x1af4");
        tree.file("sys/class/drm/card0-DP-1/status", "connected");

        let gpus = GpuSampler::new(tree.root()).sample(Instant::now());
        let found: Vec<(&str, GpuVendor)> = gpus.iter().map(|gpu| (gpu.id.as_str(), gpu.vendor)).collect();
        assert_eq!(found, [("0000:00:02.0", GpuVendor::Intel), ("0000:03:00.0", GpuVendor::Amd)]);
        assert_eq!(gpus[0].name, "Intel GPU");
    }

    #[test]
    fn a_suspended_card_is_listed_and_not_read() {
        let tree = Fixture::new();
        card(&tree, 0, "0000:03:00.0", "0x1002");
        tree.file("sys/devices/0000:03:00.0/power/runtime_status", "suspended")
            .file("sys/devices/0000:03:00.0/gpu_busy_percent", "50")
            .file("sys/devices/0000:03:00.0/product_name", "Radeon Test");

        let gpus = GpuSampler::new(tree.root()).sample(Instant::now());
        assert_eq!(gpus[0].state, GpuPowerState::Suspended);
        assert_eq!(gpus[0].name, "Radeon Test");
        assert_eq!(gpus[0].usage_percent, None);
    }
}
