# Architecture

```
┌──────────────────────────────────────────────────────────────────────┐
│ your shell (example: demo/shell-app + demo/shell-ui-kit)             │
└───────────────▲──────────────────────────────────────────────────────┘
                │
┌───────────────┴──────────────────────────────────────────────────────┐
│ framework (Kotlin/Native library)                                    │
│                                                                      │
│  Compose Runtime              GtkApplier              GTK 4 (cinterop)│
│  Recomposer, State   ───▶     Applier<GtkNode>  ───▶  widgets        │
│  animations                   Modifier → CSS          CSS providers  │
│       ▲                                                    │         │
│       │ GtkFrameClock (vsync, only when a frame is needed) │         │
│       │ GLibDispatcher (g_idle_add)                        ▼         │
│                                          gtk4-layer-shell ──▶ Wayland│
└───────────────▲──────────────────────────────────────────────────────┘
                │ UniFFI (Kotlin/Native ←→ Rust)
┌───────────────┴──────────────────────────────────────────────────────┐
│ rust-core (staticlib)                                                │
│  windows · workspaces and submap (Hyprland IPC) · media (MPRIS)      │
│  audio (pactl) · network · battery · CPU and memory · spectrum (cava)│
│  notifications (freedesktop)                                         │
└──────────────────────────────────────────────────────────────────────┘
```

One process has exactly one GTK initialisation, one GLib loop, dispatcher, frame clock, Recomposer and
service registry. Windows only add a `Composition`.

## How the composition is driven

1. **`GLibDispatcher`** is a `CoroutineDispatcher` that posts work with `g_idle_add`, so recomposition
   runs on the GTK main thread.
2. **`GtkFrameClock`** is a `MonotonicFrameClock` on top of `GdkFrameClock`. One frame reaches everyone
   waiting in `withFrameNanos`; the frame callback is installed only while somebody needs a frame. A
   still interface **requests no frames at all**. State changes are gathered into one notification of
   the Recomposer.
3. **`GtkApplier`** carries the Compose tree over to GTK widgets: it creates, inserts, moves and removes
   them.
4. **`Modifier`** turns into GTK calls (margins, size, alignment) and into the CSS of one widget. The
   desktop theme paints nothing: everything visible comes from modifiers.
5. **Layout** is done by a `GtkLayoutManager` of our own in C (`rust-core/src/kn_box_layout.c`); the
   rules are in [`layout-model.md`](layout-model.md).

## Animations

`animation-core` of Compose is not published for `linuxX64`, so the framework has its own spring on top
of `withFrameNanos` and a separate engine for container sizes: Compose owns the animated value, a
passive layout manager only applies it. Colours animate through GTK CSS transitions.

## Memory

Kotlin/Native has its own garbage collector, GTK counts references. One rule holds on the boundary:
**everything handed to a GTK callback has to be released together with the widget.** The only ways to do
it are `connectSignal`, `addTimeout` or the pair `pinned` / `releasePinned` (`compose/Pinned.kt`). A
bare `StableRef` without a matching `dispose` keeps its object forever. `NodeReleaseGraphicsTest`
watches over this.

## UniFFI and threads

- The state of the Rust services lives in global registries; the callbacks are `Send + Sync`.
- Rust calls Kotlin from its own threads. A callback only writes to a `MutableStateFlow` and never
  touches GTK.
- All GTK calls happen on the GLib main thread.

## Decisions that differ from the obvious

| Decision | Why |
|---|---|
| Our own C interop instead of `gtk-kn` | `gtk-kn` is archived and not published to Maven; it has no Compose module |
| `pactl` instead of libpulse or pipewire-rs | `pipewire-pulse` speaks the PulseAudio protocol; less unsafe code |
| `--allow-shlib-undefined` when linking | the Kotlin/Native sysroot is older than the glibc the system GTK needs; symbols resolve at run time |
| Our own headless compositor | KWin, weston or cage are heavy system dependencies; a small piece of Rust is enough here |

All versions are collected in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml) and the
`Cargo.toml` files of the crates.

## Limitations

- The volume service polls `pactl` every 500 ms.
- MPRIS is polled and the first available player is used.
- Workspaces and submap are tied to Hyprland; without the event socket workspaces are polled.
- The GTK renderer is the default one (GL or Vulkan); without a GPU use `GSK_RENDERER=cairo`.
