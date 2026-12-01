//! Kotlin-callable actions: the `#[uniffi::export]` functions of the built-in services.
//!
//! Every `subscribe_*` function boxes the Kotlin callback interface into the matching
//! registry (see the listener module), starts the backing service thread lazily and returns
//! the id that [`unsubscribe`] takes. A service thread that has no listener left stops working
//! until the next subscription: the samplers stop sampling, CAVA is stopped. The remaining
//! functions are one-shot actions — media key, workspace switch, raw Hyprland dispatch,
//! detached process spawn and default-sink volume — and never touch listener state.
//!
//! The notification control API lives with the notification service and is exported from
//! there; it is part of the same Kotlin surface.

use std::sync::Arc;

use crate::listeners::{
    remove_listener, BatteryListener, CpuListener, DiskListener, GpuListener, HyprlandListener,
    MediaListener, MemoryListener, NetworkListener, NotificationListener, SpectrumListener,
    TemperatureListener, VolumeListener, WindowListener, WorkspaceListener, BATTERY, CPU, DISKS,
    GPUS, HYPRLAND, MEDIA, MEMORY, NETWORK, NOTIFICATIONS, SPECTRUM, TEMPERATURES, VOLUME, WINDOWS,
    WORKSPACES,
};
use crate::config::{self, ConfigEvent, ConfigListener, SettingValue, SettingsError};
use crate::stats::{cpu, disks, gpu, memory, sensors};
use crate::{audio, battery, hyprland, media, network, notifications, spectrum, windows, workspaces};

// ---------------------------------------------------------------------------
// Subscriptions
// ---------------------------------------------------------------------------

/// Subscribes to the list of toplevel windows.
///
/// The first call spawns a dedicated Wayland thread that binds
/// `ext-foreign-toplevel-list-v1` and pushes the full window list on every change.
#[uniffi::export]
pub fn subscribe_windows(listener: Box<dyn WindowListener>) -> u64 {
    let id = WINDOWS.add(Arc::from(listener));
    windows::ensure_started();
    id
}

/// Subscribes to MPRIS media state.
///
/// The first call spawns the `playerctl --follow` watcher thread.
#[uniffi::export]
pub fn subscribe_media(listener: Box<dyn MediaListener>) -> u64 {
    let id = MEDIA.add(Arc::from(listener));
    media::ensure_started();
    id
}

/// Subscribes to default-sink volume changes.
///
/// The first call spawns the `pactl` polling thread (one sample every 500 ms).
#[uniffi::export]
pub fn subscribe_volume(listener: Box<dyn VolumeListener>) -> u64 {
    let id = VOLUME.add(Arc::from(listener));
    audio::ensure_started();
    id
}

/// Subscribes to the Hyprland workspace list.
///
/// The first call starts the workspace watcher, which prefers the compositor event
/// socket and falls back to polling `hyprctl`.
#[uniffi::export]
pub fn subscribe_workspaces(listener: Box<dyn WorkspaceListener>) -> u64 {
    let id = WORKSPACES.add(Arc::from(listener));
    workspaces::ensure_started();
    id
}

/// Subscribes to processor load, clock and temperature.
///
/// The first call spawns the sampler thread, which publishes once per second.
#[uniffi::export]
pub fn subscribe_cpu(listener: Box<dyn CpuListener>) -> u64 {
    let id = CPU.add(Arc::from(listener));
    cpu::ensure_started();
    id
}

/// Subscribes to RAM and swap use.
///
/// The first call spawns the sampler thread, which publishes once per second.
#[uniffi::export]
pub fn subscribe_memory(listener: Box<dyn MemoryListener>) -> u64 {
    let id = MEMORY.add(Arc::from(listener));
    memory::ensure_started();
    id
}

/// Subscribes to the graphics cards.
///
/// The first call spawns the sampler thread, which publishes once per second.
#[uniffi::export]
pub fn subscribe_gpus(listener: Box<dyn GpuListener>) -> u64 {
    let id = GPUS.add(Arc::from(listener));
    gpu::ensure_started();
    id
}

/// Subscribes to filesystems and disk throughput.
///
/// The first call spawns the sampler thread, which publishes once per second.
#[uniffi::export]
pub fn subscribe_disks(listener: Box<dyn DiskListener>) -> u64 {
    let id = DISKS.add(Arc::from(listener));
    disks::ensure_started();
    id
}

/// Subscribes to the temperature sensors.
///
/// The first call spawns the sampler thread, which publishes once per second.
#[uniffi::export]
pub fn subscribe_temperatures(listener: Box<dyn TemperatureListener>) -> u64 {
    let id = TEMPERATURES.add(Arc::from(listener));
    sensors::ensure_started();
    id
}

/// Subscribes to audio spectrum frames.
///
/// The first call spawns CAVA (respawning it if it dies) and forwards one frame per
/// CAVA update.
#[uniffi::export]
pub fn subscribe_spectrum(listener: Box<dyn SpectrumListener>) -> u64 {
    let id = SPECTRUM.add(Arc::from(listener));
    spectrum::ensure_started();
    id
}

/// Subscribes to battery state changes.
///
/// The first call spawns the `/sys/class/power_supply` polling thread (every 2 s);
/// values are published only when they change.
#[uniffi::export]
pub fn subscribe_battery(listener: Box<dyn BatteryListener>) -> u64 {
    let id = BATTERY.add(Arc::from(listener));
    battery::ensure_started();
    id
}

/// Subscribes to Hyprland focus events (active window and submap).
///
/// The first call starts the event-socket listener, with a polling fallback when the
/// socket is unavailable.
#[uniffi::export]
pub fn subscribe_hyprland(listener: Box<dyn HyprlandListener>) -> u64 {
    let id = HYPRLAND.add(Arc::from(listener));
    hyprland::ensure_started();
    id
}

/// Subscribes to network throughput samples.
///
/// The first call spawns the `/proc/net/dev` sampler thread (once per second).
#[uniffi::export]
pub fn subscribe_network(listener: Box<dyn NetworkListener>) -> u64 {
    let id = NETWORK.add(Arc::from(listener));
    network::ensure_started();
    id
}

/// Subscribes to desktop notifications.
///
/// The first call starts the notification service: it either becomes the session
/// notification server or, if another daemon owns the bus name, observes notifications
/// passively.
#[uniffi::export]
pub fn subscribe_notifications(listener: Box<dyn NotificationListener>) -> u64 {
    let id = NOTIFICATIONS.add(Arc::from(listener));
    notifications::ensure_started();
    id
}

/// Ends the subscription [id] that a `subscribe_*` call returned. `false` when there is none.
#[uniffi::export]
pub fn unsubscribe(id: u64) -> bool {
    remove_listener(id)
}

// ---------------------------------------------------------------------------
// Config file
// ---------------------------------------------------------------------------

/// Watches the KDL config files at `paths` and reports every change of their merged state.
///
/// The files are layers, the later over the earlier (`config.kdl`, then `settings.kdl`); see
/// `config/layers.rs` for the rule. Each call starts its own thread, which reads the files
/// immediately, then watches their directories and re-reads after changes (debounced by
/// 150 ms). `on_config` is only called when the result differs from the previous one.
#[uniffi::export]
pub fn watch_config(paths: Vec<String>, listener: Box<dyn ConfigListener>) {
    config::watch(paths, listener);
}

/// Reads and merges the config files at `paths` once, as [`watch_config`] does.
#[uniffi::export]
pub fn load_config(paths: Vec<String>) -> ConfigEvent {
    config::read_layers(&paths.into_iter().map(std::path::PathBuf::from).collect::<Vec<_>>())
}

/// Sets the property `key` of the node `name` in the settings file at `path` (with the first
/// argument `arg`, such as the id of a bar), adding the node when there is none. The rest of the
/// file is kept as it is; a file that does not parse is not touched and the call fails.
#[uniffi::export]
pub fn settings_set(
    path: String,
    name: String,
    arg: Option<String>,
    key: String,
    value: SettingValue,
) -> Result<(), SettingsError> {
    config::set_setting(std::path::Path::new(&path), &name, arg.as_deref(), &key, value)
}

/// Removes the property `key` of the node, or the whole node when `key` is null, from the
/// settings file at `path`. A node left empty goes as well.
#[uniffi::export]
pub fn settings_unset(path: String, name: String, arg: Option<String>, key: Option<String>) -> Result<(), SettingsError> {
    config::unset_setting(std::path::Path::new(&path), &name, arg.as_deref(), key.as_deref())
}

/// Replaces the children of the node in the settings file at `path` with the nodes of the KDL
/// text `children` (an empty text removes them), e.g. `end { cpu; ram }` for a bar.
#[uniffi::export]
pub fn settings_set_children(path: String, name: String, arg: Option<String>, children: String) -> Result<(), SettingsError> {
    config::set_setting_children(std::path::Path::new(&path), &name, arg.as_deref(), &children)
}

/// Converts KDL text into a [`ConfigEvent`] once; `file` names the source in the tree and in
/// error messages.
#[uniffi::export]
pub fn parse_kdl_config(text: String, file: String) -> ConfigEvent {
    config::parse(&text, &file)
}

// ---------------------------------------------------------------------------
// One-shot actions
// ---------------------------------------------------------------------------

/// Sends `playerctl play-pause` to the active MPRIS player.
#[uniffi::export]
pub fn toggle_play_pause() {
    media::toggle_play_pause();
}

/// Sends `playerctl next` to the active MPRIS player.
#[uniffi::export]
pub fn media_next() {
    media::next();
}

/// Sends `playerctl previous` to the active MPRIS player.
#[uniffi::export]
pub fn media_previous() {
    media::previous();
}

/// Runs a raw Hyprland dispatcher payload through `hyprctl dispatch`.
///
/// Hyprland >= 0.56 evaluates dispatchers as Lua, so callers pass a full Lua
/// expression such as `hl.dsp.focus({ workspace = "2" })`.
#[uniffi::export]
pub fn hyprctl_dispatch(lua: String) {
    if !run_hyprctl_dispatch(&lua) {
        eprintln!("[rust/actions] hyprctl dispatch failed: {lua}");
    }
}

/// Launches `sh -c <command>` detached from the shell process.
///
/// Output is discarded so the child never blocks on the shell's stdio; a reaper thread
/// waits for the child to avoid leaving a zombie behind.
#[uniffi::export]
pub fn spawn_command(command: String) {
    match std::process::Command::new("sh")
        .arg("-c")
        .arg(&command)
        .stdin(std::process::Stdio::null())
        .stdout(std::process::Stdio::null())
        .stderr(std::process::Stdio::null())
        .spawn()
    {
        Ok(mut child) => {
            std::thread::spawn(move || {
                let _ = child.wait();
            });
        }
        Err(error) => eprintln!("[rust/actions] failed to spawn `{command}`: {error}"),
    }
}

/// Runs `hyprctl dispatch <lua>`; returns whether the dispatcher was accepted.
fn run_hyprctl_dispatch(lua: &str) -> bool {
    match std::process::Command::new("hyprctl")
        .args(["dispatch", lua])
        .output()
    {
        Ok(output) if output.status.success() => true,
        Ok(output) => {
            eprintln!(
                "[rust/actions] hyprctl dispatch rejected: {}",
                String::from_utf8_lossy(&output.stderr).trim()
            );
            false
        }
        Err(error) => {
            eprintln!("[rust/actions] failed to run hyprctl: {error}");
            false
        }
    }
}

/// Switches the focused Hyprland workspace (click on a workspace chip in the bar).
///
/// Hyprland >= 0.5x evaluates dispatchers as Lua (`hl.dsp.focus({ workspace = "..." })`);
/// older releases use the legacy `dispatch workspace <name>` form. We try the modern
/// spelling first and fall back to the legacy one.
#[uniffi::export]
pub fn focus_workspace(name: String) {
    let escaped = name.replace('\\', "\\\\").replace('"', "\\\"");
    let lua = format!("hl.dsp.focus({{ workspace = \"{escaped}\" }})");

    if run_hyprctl_dispatch(&lua) {
        return;
    }

    // Legacy dispatcher syntax for older Hyprland releases.
    let _ = std::process::Command::new("hyprctl")
        .args(["dispatch", "workspace", &name])
        .status();
}

/// Sets the volume of the default sink (0-150 %).
#[uniffi::export]
pub fn set_volume(volume: i32) {
    audio::set_volume(volume.clamp(0, 150));
}

/// Phase 0 proof that Kotlin can call into Rust.
#[uniffi::export]
pub fn hello() -> String {
    "Hello from Rust via UniFFI".to_string()
}
