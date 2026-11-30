//! Plain-data records exchanged between Rust and Kotlin through UniFFI.
//!
//! Every type here derives `uniffi::Record`, so the Kotlin side gets an equivalent data
//! class in `dev.knshell.core`. Records are value types only — the behaviour around them
//! lives in the listener traits and in the export functions, which the crate root
//! re-exports next to these types.

/// Information about a single toplevel window exposed by the compositor.
#[derive(Debug, Clone, uniffi::Record)]
pub struct WindowInfo {
    /// Window title as reported by the compositor (may be empty).
    pub title: String,
    /// Application id / Wayland `app_id` (e.g. `kitty`), may be empty.
    pub app_id: String,
}

/// One action attached to a notification (`key` is sent back on invoke, `label` is shown).
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NotificationAction {
    /// Identifier reported back to `notifications_invoke_action`.
    pub key: String,
    /// Human-readable button text.
    pub label: String,
}

/// One desktop notification observed on the session bus.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NotificationInfo {
    /// Server-assigned notification id, used to close or invoke actions on it.
    pub id: u64,
    /// Application name passed to `Notify`.
    pub app: String,
    /// Short one-line summary shown as the notification title.
    pub summary: String,
    /// Body text (may be empty and may contain newlines).
    pub body: String,
    /// `1` normal, `2` critical (freedesktop hints).
    pub urgency: u8,
    /// Unix epoch milliseconds at which the notification was accepted.
    pub timestamp_ms: u64,
    /// `image-path` hint or the app icon (file path or icon name, may be empty).
    pub icon: String,
    /// Action buttons in display order.
    pub actions: Vec<NotificationAction>,
}

/// Current network throughput across all non-loopback interfaces.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NetworkState {
    /// Receive rate measured over the last poll interval.
    pub rx_bytes_per_sec: u64,
    /// Transmit rate measured over the last poll interval.
    pub tx_bytes_per_sec: u64,
    /// Cumulative bytes received on the default-route interface since boot.
    pub total_rx_bytes: u64,
    /// Cumulative bytes sent on the default-route interface since boot.
    pub total_tx_bytes: u64,
    /// Interface the counters belong to (e.g. `wlo1`).
    pub interface: String,
    /// `wifi`, `ethernet` or `disconnected`.
    pub connection_type: String,
    /// SSID when on wifi, empty otherwise.
    pub ssid: String,
    /// Signal strength in percent (0 when not on wifi).
    pub signal_strength: i32,
    /// IPv4 address of the interface, empty when unknown.
    pub ip_address: String,
}

/// Battery state from `/sys/class/power_supply`.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct BatteryState {
    /// Whether a battery device exists at all (desktops report `false`).
    pub present: bool,
    /// Charge level in percent (`0..=100`); stays `0` when no battery reports it.
    pub percent: i32,
    /// `true` while the battery is charging or full.
    pub charging: bool,
    /// Raw kernel `status` string (e.g. `Discharging`, `Charging`, `Full`).
    pub status: String,
}

/// Currently focused Hyprland window.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct ActiveWindow {
    /// Window class as reported by Hyprland (e.g. `kitty`).
    pub class: String,
    /// Window title, empty when no window is focused.
    pub title: String,
}

/// Current state of the active MPRIS media player.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct MediaState {
    /// Track title.
    pub title: String,
    /// Track artist(s).
    pub artist: String,
    /// `true` when the player is in the `Playing` state.
    pub playing: bool,
    /// MPRIS player name (e.g. `spotify`).
    pub player: String,
    /// `false` when no player is running; the other fields are then empty.
    pub available: bool,
}

/// A Hyprland workspace as reported by the compositor IPC.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct WorkspaceInfo {
    /// Numeric workspace id (may be negative for special workspaces).
    pub id: i32,
    /// Workspace name as shown in the bar (e.g. `1`, `special:magic`).
    pub name: String,
    /// `true` for the currently focused workspace.
    pub active: bool,
}

/// One logical processor.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct CpuCore {
    /// Number of the processor as the kernel counts them.
    pub id: u32,
    /// Share of the last poll interval it was busy.
    pub usage_percent: Option<f32>,
    /// Current clock.
    pub frequency_mhz: Option<u32>,
}

/// Processor load, clock and temperature.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct CpuStats {
    /// Load of all processors together over the last poll interval.
    pub usage_percent: Option<f32>,
    /// Mean clock of the processors that report one.
    pub frequency_mhz: Option<u32>,
    /// Temperature of the processor package.
    pub temperature_celsius: Option<f32>,
    /// The logical processors that are online.
    pub cores: Vec<CpuCore>,
}

/// RAM and swap, in bytes.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct MemoryStats {
    /// RAM the kernel can use.
    pub total_bytes: Option<u64>,
    /// `total_bytes` without `available_bytes`.
    pub used_bytes: Option<u64>,
    /// RAM that programs can still get without swapping, caches included.
    pub available_bytes: Option<u64>,
    /// Size of all swap areas; zero when there are none.
    pub swap_total_bytes: Option<u64>,
    /// Swap in use.
    pub swap_used_bytes: Option<u64>,
}

/// Maker of a graphics card.
#[derive(Debug, Clone, Copy, PartialEq, uniffi::Enum)]
pub enum GpuVendor {
    Nvidia,
    Amd,
    Intel,
}

/// Whether a graphics card is powered.
#[derive(Debug, Clone, Copy, PartialEq, uniffi::Enum)]
pub enum GpuPowerState {
    Active,
    /// Powered down by runtime power management; it is not read, so it has no readings.
    Suspended,
}

/// One graphics card.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct GpuStats {
    /// PCI address, such as `0000:26:00.0`; stays the same between boots.
    pub id: String,
    pub vendor: GpuVendor,
    /// Name of the model.
    pub name: String,
    pub state: GpuPowerState,
    /// Load of the card.
    pub usage_percent: Option<f32>,
    /// Video memory in use; unknown for a card that shares the RAM.
    pub memory_used_bytes: Option<u64>,
    /// Size of the video memory.
    pub memory_total_bytes: Option<u64>,
    pub temperature_celsius: Option<f32>,
    /// Current graphics clock.
    pub frequency_mhz: Option<u32>,
    /// Power the card draws.
    pub power_watts: Option<f32>,
    /// Load of the video encoder.
    pub encoder_percent: Option<f32>,
    /// Load of the video decoder.
    pub decoder_percent: Option<f32>,
}

/// Space of the filesystem on one block device.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Filesystem {
    /// Block device, such as `/dev/nvme0n1p3`.
    pub device: String,
    /// Where it is mounted; of several mounts the one with the shortest path.
    pub mount_point: String,
    /// Such as `btrfs` or `ext4`.
    pub fs_type: String,
    pub total_bytes: Option<u64>,
    pub used_bytes: Option<u64>,
    /// Space an ordinary user can still fill; less than `total_bytes - used_bytes` where some is
    /// reserved.
    pub available_bytes: Option<u64>,
}

/// Throughput of one physical disk over the last poll interval.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct DiskIo {
    /// Kernel name, such as `nvme0n1`.
    pub name: String,
    pub read_bytes_per_sec: Option<u64>,
    pub write_bytes_per_sec: Option<u64>,
}

/// Filesystems and disks.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct DiskStats {
    /// Refreshed every ten seconds.
    pub filesystems: Vec<Filesystem>,
    pub disks: Vec<DiskIo>,
}

/// One temperature sensor of `hwmon`.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct TemperatureReading {
    /// Chip, device and input, such as `k10temp:0000:00:18.3/temp1`.
    pub id: String,
    /// Driver of the chip, such as `k10temp` or `nvme`.
    pub chip: String,
    /// Name the driver gives the sensor, or `tempN`.
    pub label: String,
    /// Unknown when the sensor does not answer or its device is suspended.
    pub celsius: Option<f32>,
}
