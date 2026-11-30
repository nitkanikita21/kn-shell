//! Listener traits and their process-global registries.
//!
//! Every service follows the same shape: Kotlin passes a callback interface into a
//! `subscribe_*` export (see the API module), it is boxed into an `Arc<dyn …Listener>`
//! and added to a [`Registry`] defined here, under an id that `unsubscribe` takes back. The service
//! thread never locks the registry while calling out — it clones the vector first — so
//! callbacks may subscribe or unsubscribe from inside a callback without deadlocking.
//!
//! `publish_*` is the crate-internal alias each service module calls to fan a value out
//! to every registered listener; it is the only entry point into these registries.

use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Condvar, Mutex};

use crate::types::{
    ActiveWindow, BatteryState, CpuStats, DiskStats, GpuStats, MediaState, MemoryStats,
    NetworkState, NotificationInfo, TemperatureReading, WindowInfo, WorkspaceInfo,
};

// ---------------------------------------------------------------------------
// Watchdog-free value callbacks
// ---------------------------------------------------------------------------

/// Receives the full toplevel window list on every change.
#[uniffi::export(callback_interface)]
pub trait WindowListener: Send + Sync {
    /// Called with a snapshot of all toplevel windows currently exposed by the compositor.
    fn on_windows(&self, windows: Vec<WindowInfo>);
}

/// Receives the state of the active MPRIS player.
#[uniffi::export(callback_interface)]
pub trait MediaListener: Send + Sync {
    /// Called on every `playerctl --follow` update.
    fn on_media(&self, state: MediaState);
}

/// Receives the volume of the default sink.
#[uniffi::export(callback_interface)]
pub trait VolumeListener: Send + Sync {
    /// Called when the volume changes; value is a percentage of the sink scale.
    fn on_volume(&self, volume: i32);
}

/// Receives the Hyprland workspace list.
#[uniffi::export(callback_interface)]
pub trait WorkspaceListener: Send + Sync {
    /// Called with a snapshot of all workspaces whenever one is added, removed or focused.
    fn on_workspaces(&self, workspaces: Vec<WorkspaceInfo>);
}

/// Receives the load, clock and temperature of the processor.
#[uniffi::export(callback_interface)]
pub trait CpuListener: Send + Sync {
    /// Called once per second.
    fn on_cpu(&self, stats: CpuStats);
}

/// Receives the use of RAM and swap.
#[uniffi::export(callback_interface)]
pub trait MemoryListener: Send + Sync {
    /// Called once per second.
    fn on_memory(&self, stats: MemoryStats);
}

/// Receives the graphics cards.
#[uniffi::export(callback_interface)]
pub trait GpuListener: Send + Sync {
    /// Called once per second with every card of the machine.
    fn on_gpus(&self, gpus: Vec<GpuStats>);
}

/// Receives filesystems and disk throughput.
#[uniffi::export(callback_interface)]
pub trait DiskListener: Send + Sync {
    /// Called once per second.
    fn on_disks(&self, stats: DiskStats);
}

/// Receives the temperature sensors.
#[uniffi::export(callback_interface)]
pub trait TemperatureListener: Send + Sync {
    /// Called once per second with every sensor.
    fn on_temperatures(&self, readings: Vec<TemperatureReading>);
}

/// Audio spectrum frames from CAVA (values in `0..=100`, one per bar).
#[uniffi::export(callback_interface)]
pub trait SpectrumListener: Send + Sync {
    /// Called per CAVA frame; `bars` holds one amplitude per visualiser bar.
    fn on_spectrum(&self, bars: Vec<i32>);
}

/// Battery updates (20..=100 %), event-free polling in Rust.
#[uniffi::export(callback_interface)]
pub trait BatteryListener: Send + Sync {
    /// Called only when the sampled battery state differs from the previous one.
    fn on_battery(&self, state: BatteryState);
}

/// Hyprland focus events: active window and submap.
#[uniffi::export(callback_interface)]
pub trait HyprlandListener: Send + Sync {
    /// Called when the focused window changes (title/class of the new window).
    fn on_active_window(&self, window: ActiveWindow);
    /// Called when the compositor enters a different submap (empty name = default).
    fn on_submap(&self, name: String);
}

/// Network throughput updates (once per second).
#[uniffi::export(callback_interface)]
pub trait NetworkListener: Send + Sync {
    /// Called once per second with rates plus interface/wifi details.
    fn on_network(&self, state: NetworkState);
}

/// Desktop notifications observed on the session bus.
#[uniffi::export(callback_interface)]
pub trait NotificationListener: Send + Sync {
    /// Called for every notification the server accepts (suppressed by DND) or observes.
    fn on_notification(&self, notification: NotificationInfo);
    /// Called when a notification disappears; `reason` follows the freedesktop spec
    /// (1 expired, 2 dismissed by the user, 3 closed by a call, 4 undefined).
    fn on_notification_closed(&self, id: u64, reason: u32);
}

// ---------------------------------------------------------------------------
// Listener registries
// ---------------------------------------------------------------------------

/// Ids of subscriptions, unique across every registry, so one `unsubscribe(id)` finds its listener.
static NEXT_ID: AtomicU64 = AtomicU64::new(1);

/// The listeners of one service, each under the id its subscription returned.
///
/// A service thread asks [`Audience::wait_for_listeners`] before it does any work, so a service
/// nobody listens to sleeps instead of sampling the machine or running a helper process.
pub(crate) struct Registry<L: ?Sized> {
    listeners: Mutex<Vec<(u64, Arc<L>)>>,
    changed: Condvar,
}

impl<L: ?Sized> Registry<L> {
    pub(crate) const fn new() -> Self {
        Self { listeners: Mutex::new(Vec::new()), changed: Condvar::new() }
    }

    /// Adds [listener] and returns the id that removes it again.
    pub(crate) fn add(&self, listener: Arc<L>) -> u64 {
        let id = NEXT_ID.fetch_add(1, Ordering::Relaxed);
        self.listeners.lock().unwrap().push((id, listener));
        self.changed.notify_all();
        id
    }

    /// Removes the listener of [id]; `false` when this registry does not hold it.
    pub(crate) fn remove(&self, id: u64) -> bool {
        let mut listeners = self.listeners.lock().unwrap();
        let before = listeners.len();
        listeners.retain(|(each, _)| *each != id);
        listeners.len() != before
    }

    /// The listeners at this moment. Callers fan out without holding the lock, so a callback may
    /// subscribe or unsubscribe.
    pub(crate) fn snapshot(&self) -> Vec<Arc<L>> {
        self.listeners.lock().unwrap().iter().map(|(_, listener)| listener.clone()).collect()
    }
}

/// Whether anyone listens to a service, for the thread that does the work.
pub(crate) trait Audience: Sync {
    /// Whether the service has no listener now.
    fn is_empty(&self) -> bool;

    /// Blocks while the service has no listener. Returns `true` when it had to wait, so the caller
    /// knows its earlier readings are stale.
    fn wait_for_listeners(&self) -> bool;
}

impl<L: ?Sized + Send + Sync> Audience for Registry<L> {
    fn is_empty(&self) -> bool {
        self.listeners.lock().unwrap().is_empty()
    }

    fn wait_for_listeners(&self) -> bool {
        let mut listeners = self.listeners.lock().unwrap();
        if !listeners.is_empty() {
            return false;
        }
        while listeners.is_empty() {
            listeners = self.changed.wait(listeners).unwrap();
        }
        true
    }
}

pub(crate) static WINDOWS: Registry<dyn WindowListener> = Registry::new();
pub(crate) static MEDIA: Registry<dyn MediaListener> = Registry::new();
pub(crate) static VOLUME: Registry<dyn VolumeListener> = Registry::new();
pub(crate) static WORKSPACES: Registry<dyn WorkspaceListener> = Registry::new();
pub(crate) static CPU: Registry<dyn CpuListener> = Registry::new();
pub(crate) static MEMORY: Registry<dyn MemoryListener> = Registry::new();
pub(crate) static GPUS: Registry<dyn GpuListener> = Registry::new();
pub(crate) static DISKS: Registry<dyn DiskListener> = Registry::new();
pub(crate) static TEMPERATURES: Registry<dyn TemperatureListener> = Registry::new();
pub(crate) static SPECTRUM: Registry<dyn SpectrumListener> = Registry::new();
pub(crate) static BATTERY: Registry<dyn BatteryListener> = Registry::new();
pub(crate) static HYPRLAND: Registry<dyn HyprlandListener> = Registry::new();
pub(crate) static NETWORK: Registry<dyn NetworkListener> = Registry::new();
pub(crate) static NOTIFICATIONS: Registry<dyn NotificationListener> = Registry::new();

/// Removes the subscription [id] from whichever registry holds it; `false` for an unknown id.
pub(crate) fn remove_listener(id: u64) -> bool {
    WINDOWS.remove(id)
        || MEDIA.remove(id)
        || VOLUME.remove(id)
        || WORKSPACES.remove(id)
        || CPU.remove(id)
        || MEMORY.remove(id)
        || GPUS.remove(id)
        || DISKS.remove(id)
        || TEMPERATURES.remove(id)
        || SPECTRUM.remove(id)
        || BATTERY.remove(id)
        || HYPRLAND.remove(id)
        || NETWORK.remove(id)
        || NOTIFICATIONS.remove(id)
}

// ---------------------------------------------------------------------------
// Broadcast helpers
// ---------------------------------------------------------------------------

/// Delivers a window-list snapshot to every registered listener.
pub(crate) fn broadcast_windows(windows: Vec<WindowInfo>) {
    let listeners: Vec<Arc<dyn WindowListener>> = WINDOWS.snapshot();
    for listener in listeners {
        listener.on_windows(windows.clone());
    }
}

/// Delivers a media state to every registered listener.
pub(crate) fn broadcast_media(state: MediaState) {
    let listeners: Vec<Arc<dyn MediaListener>> = MEDIA.snapshot();
    for listener in listeners {
        listener.on_media(state.clone());
    }
}

/// Delivers the default-sink volume to every registered listener.
pub(crate) fn broadcast_volume(volume: i32) {
    let listeners: Vec<Arc<dyn VolumeListener>> = VOLUME.snapshot();
    for listener in listeners {
        listener.on_volume(volume);
    }
}

/// Delivers a workspace-list snapshot to every registered listener.
pub(crate) fn broadcast_workspaces(workspaces: Vec<WorkspaceInfo>) {
    let listeners: Vec<Arc<dyn WorkspaceListener>> = WORKSPACES.snapshot();
    for listener in listeners {
        listener.on_workspaces(workspaces.clone());
    }
}

/// Delivers a sample to every registered [`CpuListener`].
pub(crate) fn broadcast_cpu(stats: CpuStats) {
    let listeners: Vec<Arc<dyn CpuListener>> = CPU.snapshot();
    for listener in listeners {
        listener.on_cpu(stats.clone());
    }
}

/// Delivers a sample to every registered [`MemoryListener`].
pub(crate) fn broadcast_memory(stats: MemoryStats) {
    let listeners: Vec<Arc<dyn MemoryListener>> = MEMORY.snapshot();
    for listener in listeners {
        listener.on_memory(stats.clone());
    }
}

/// Delivers a sample to every registered [`GpuListener`].
pub(crate) fn broadcast_gpus(gpus: Vec<GpuStats>) {
    let listeners: Vec<Arc<dyn GpuListener>> = GPUS.snapshot();
    for listener in listeners {
        listener.on_gpus(gpus.clone());
    }
}

/// Delivers a sample to every registered [`DiskListener`].
pub(crate) fn broadcast_disks(stats: DiskStats) {
    let listeners: Vec<Arc<dyn DiskListener>> = DISKS.snapshot();
    for listener in listeners {
        listener.on_disks(stats.clone());
    }
}

/// Delivers a sample to every registered [`TemperatureListener`].
pub(crate) fn broadcast_temperatures(readings: Vec<TemperatureReading>) {
    let listeners: Vec<Arc<dyn TemperatureListener>> = TEMPERATURES.snapshot();
    for listener in listeners {
        listener.on_temperatures(readings.clone());
    }
}

/// Delivers one spectrum frame to every registered listener.
pub(crate) fn broadcast_spectrum(bars: Vec<i32>) {
    let listeners: Vec<Arc<dyn SpectrumListener>> = SPECTRUM.snapshot();
    for listener in listeners {
        listener.on_spectrum(bars.clone());
    }
}

/// Delivers a battery state to every registered listener.
pub(crate) fn broadcast_battery(state: BatteryState) {
    let listeners: Vec<Arc<dyn BatteryListener>> = BATTERY.snapshot();
    for listener in listeners {
        listener.on_battery(state.clone());
    }
}

/// Delivers the newly focused window to every registered listener.
pub(crate) fn broadcast_active_window(window: ActiveWindow) {
    let listeners: Vec<Arc<dyn HyprlandListener>> = HYPRLAND.snapshot();
    for listener in listeners {
        listener.on_active_window(window.clone());
    }
}

/// Delivers a submap change to every registered listener.
pub(crate) fn broadcast_submap(name: String) {
    let listeners: Vec<Arc<dyn HyprlandListener>> = HYPRLAND.snapshot();
    for listener in listeners {
        listener.on_submap(name.clone());
    }
}

/// Delivers a network-state sample to every registered listener.
pub(crate) fn broadcast_network(state: NetworkState) {
    let listeners: Vec<Arc<dyn NetworkListener>> = NETWORK.snapshot();
    for listener in listeners {
        listener.on_network(state.clone());
    }
}

/// Delivers a new notification to every registered listener.
pub(crate) fn broadcast_notification(notification: NotificationInfo) {
    let listeners: Vec<Arc<dyn NotificationListener>> =
        NOTIFICATIONS.snapshot();
    for listener in listeners {
        listener.on_notification(notification.clone());
    }
}

/// Delivers a notification-closed event to every registered listener.
pub(crate) fn broadcast_notification_closed(id: u64, reason: u32) {
    let listeners: Vec<Arc<dyn NotificationListener>> =
        NOTIFICATIONS.snapshot();
    for listener in listeners {
        listener.on_notification_closed(id, reason);
    }
}

// ---------------------------------------------------------------------------
// Crate-internal names used by the service modules
// ---------------------------------------------------------------------------

pub(crate) use broadcast_active_window as publish_active_window;
pub(crate) use broadcast_battery as publish_battery;
pub(crate) use broadcast_cpu as publish_cpu;
pub(crate) use broadcast_disks as publish_disks;
pub(crate) use broadcast_gpus as publish_gpus;
pub(crate) use broadcast_memory as publish_memory;
pub(crate) use broadcast_media as publish_media;
pub(crate) use broadcast_network as publish_network;
pub(crate) use broadcast_notification as publish_notification;
pub(crate) use broadcast_notification_closed as publish_notification_closed;
pub(crate) use broadcast_spectrum as publish_spectrum;
pub(crate) use broadcast_submap as publish_submap;
pub(crate) use broadcast_temperatures as publish_temperatures;
pub(crate) use broadcast_volume as publish_volume;
pub(crate) use broadcast_windows as publish_windows;
pub(crate) use broadcast_workspaces as publish_workspaces;

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::AtomicBool;
    use std::time::Duration;

    trait Probe: Send + Sync {}
    struct Listener;
    impl Probe for Listener {}

    #[test]
    fn a_subscription_is_removed_by_its_id_only() {
        let registry: Registry<dyn Probe> = Registry::new();
        let first = registry.add(Arc::new(Listener));
        let second = registry.add(Arc::new(Listener));
        assert_ne!(first, second);
        assert!(registry.remove(first));
        assert!(!registry.remove(first));
        assert_eq!(registry.snapshot().len(), 1);
        assert!(registry.remove(second));
        assert!(Audience::is_empty(&registry));
    }

    #[test]
    fn a_thread_waits_until_someone_listens() {
        static REGISTRY: Registry<dyn Probe> = Registry::new();
        static WOKE: AtomicBool = AtomicBool::new(false);
        let waiter = std::thread::spawn(|| {
            let waited = REGISTRY.wait_for_listeners();
            WOKE.store(true, Ordering::SeqCst);
            waited
        });
        std::thread::sleep(Duration::from_millis(100));
        assert!(!WOKE.load(Ordering::SeqCst), "the thread must sleep without listeners");
        let id = REGISTRY.add(Arc::new(Listener));
        assert!(waiter.join().unwrap(), "it reports that it waited");
        assert!(!REGISTRY.wait_for_listeners(), "with a listener it does not wait");
        REGISTRY.remove(id);
    }
}
