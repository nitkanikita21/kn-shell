# rust-core

Rust backend of the KN Shell. Everything here is system integration — the compositor,
the session bus, `/sys`, PipeWire, the network stack — plus the C layout manager the
Kotlin/Compose DSL packs `Row`/`Column`/`Box` with. There is no UI in this crate.

Exposed to Kotlin/Native through **UniFFI proc-macro mode**; the generated Kotlin lives
in package `dev.knshell.core` (see `framework/src/nativeMain/kotlin/dev/knshell/services/`
for the thin reactive wrappers the UI actually talks to).

## Contract

* Records (`types`), callback interfaces (`listeners`) and export functions (`api`) are the
  public surface. Everything else is `pub(crate)`.
* UniFFI exports must stay `pub` and reachable from the crate root — `lib.rs` re-exports
  them (`pub use api::*; pub use types::*; pub use listeners::{…}`), so moving an item into
  another module never changes the Kotlin side.
* One background thread per service, started lazily on first subscription; listeners are
  held in a process-global `OnceLock<Mutex<Vec<Arc<dyn …>>>>`. Callbacks run on the service
  thread, never on the GTK main loop.

## Files

| File | Contents |
| --- | --- |
| `src/lib.rs` | crate docs, `mod` tree, `uniffi::setup_scaffolding!()`, re-exports — the facade |
| `src/types.rs` | `uniffi::Record` value types shared with Kotlin |
| `src/listeners.rs` | `callback_interface` traits, their registries and `publish_*` helpers |
| `src/api.rs` | `subscribe_*` (each returns the id `unsubscribe` takes; a thread without listeners sleeps), `watch_config` / `load_config` (config layers merged), action functions (`toggle_play_pause`, `hyprctl_dispatch`, `spawn_command`, `focus_workspace`, `set_volume`, …) |
| `src/windows.rs` | toplevel list via `ext-foreign-toplevel-list-v1` (smithay + wayland-client) |
| `src/workspaces.rs` | Hyprland workspaces and submap over its IPC socket |
| `src/hyprland.rs` | raw Hyprland dispatcher (`hyprctl`/IPC Lua) |
| `src/media.rs` | MPRIS player state and commands (D-Bus) |
| `src/audio.rs` | default-sink volume through `pactl` |
| `src/network.rs` | throughput from `/proc/net/dev` |
| `src/stats/` | machine statistics: `cpu.rs`, `memory.rs`, `disks.rs`, `sensors.rs` and `gpu/` (NVML, `amdgpu`, `i915`); public for the example below |
| `examples/stats_dump.rs` | prints what the statistics samplers read on this machine |
| `src/battery.rs` | charge + status from `/sys/class/power_supply` |
| `src/spectrum.rs` | `cava` audio bars |
| `src/notifications/` | `mod.rs` (module docs, exports), `dbus.rs` (server on the session bus), `store.rs` (accepted notifications), `watch.rs` (observer for foreign notifications) |
| `src/config/` | `mod.rs` (`ConfigEvent`, `ConfigListener`), `tree.rs` (KDL → JSON tree), `watch.rs` (file watcher and reload) |
| `src/custom.rs` | extension host (`CustomExtension` / `register_extension`), used by `palette-core` under its `custom-host` feature |
| `src/box_layout.rs`, `src/kn_box_layout.c` | the GTK `GtkLayoutManager` the DSL's boxes are packed with |

## Config

The shell's KDL config file is parsed here and handed to Kotlin as a JSON tree; Rust has no
knowledge of the config schema (Kotlin maps the tree onto its config classes).

* `watch_config(path, listener)` starts a thread for one config file. It reads the file at
  once, then watches the parent directory (editors replace the file by renaming over it) and
  re-reads it 150 ms after the last change. `ConfigListener.on_config` is called only when the
  result differs from the previous one. A missing directory is polled every 2 s.
* `parse_kdl_config(text, file)` converts KDL text once, without a file or watcher.
* `ConfigEvent` is `Loaded { tree }` (the file parsed), `Missing` (no file, use defaults) or
  `Failed { message }` (unreadable or invalid; the message is `<file>:<line>:<col>: <message>`).

The tree is KDL 2.0 converted to JSON:

```json
{"file":"<file>","nodes":[NODE,...]}
NODE = {"name":"bar","line":3,"args":[ARG,...],"props":{"key":ARG,...},"children":[NODE,...]}
ARG  = JSON string | number | true/false | null
```

`line` is the 1-based line where the node starts. Type annotations are dropped, and a repeated
property keeps the position of its first occurrence with the value of its last.

## Build & test

```sh
cd rust-core && cargo test        # statistics samplers against made up /proc and /sys trees
cargo run --example stats_dump    # their readings on this machine
cd ../palette-core && cargo test  # consumes `custom` through its bridge
```

Gradle drives the real build (`:rust-core:*` via Gobley); the static library
(`target/x86_64-unknown-linux-gnu/debug/libkn_shell_core.a`) is linked into the
Kotlin/Native executable by `shell-app`.

## Known limitations

* `audio` shells out to `pactl` (documented in `src/audio.rs`) instead of linking libpulse.
* `hyprland` / `workspaces` assume Hyprland's IPC; other compositors get the toplevel list
  only.
