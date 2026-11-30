# KN Shell API

KN Shell is a Quickshell-like Wayland shell: windows and bar modules are declared in
Kotlin, the widget tree is rendered by GTK4, and system integration lives in a Rust
backend exposed through UniFFI. Bar tutorial: [`bar-api.md`](bar-api.md).

## Architecture

```
Shell.run { barWindow { … }; window(…) { … } }        "your shell code"
      │
      ▼
Compose Runtime ── Recomposer · mutableStateOf · Snapshot
      │  GLibDispatcher (g_idle_add) — all GTK calls happen on the GTK thread
      │  GtkFrameClock (GdkFrameClock; a frame is requested only when something needs one)
      ▼
GtkApplier : AbstractApplier<GtkNode>
      GtkBox · GtkCenterBox · GtkLabel · GtkButton · GtkScale · GtkDrawingArea
      ▼
GTK4 + gtk4-layer-shell ── wlr-layer-shell surface (wlroots compositors)
      ▲
      │ UniFFI callback interfaces (called from Rust threads)
rust-core: windows (sctk) · workspaces (Hyprland IPC) · media (MPRIS via playerctl)
           audio (pactl) · system (/proc)
```

One process owns exactly **one** GTK init, GLib loop, dispatcher, frame clock, Recomposer
and service registry. Windows only add a `Composition`; all recompose on the same frame.

## `Shell.run`

The lambda is a `ShellScope`: it *declares* windows, it is not a composition. Afterwards the
call blocks in the GLib main loop until the last window closes (which quits the loop); with
no declared window it logs and returns. The runtime is created lazily on first use, which
initialises GTK and starts the frame clock. `barWindow` / `window` return a `WindowHandle`
whose `close()` closes that window through GTK's close-request path (useful for toggled
panels).

```kotlin
fun main() = Shell.run {
    barWindow { MyBar() }                     // your layer-shell bar
    window(WindowSpec("Panel", 420, 260)) { MyPanel() }
}
```

An app that opens and closes its windows at runtime (from a config) passes
`Shell.run(exitWithLastWindow = false) { … }`. It may declare no window at all, and closing the last
window does not end the loop. Such an app ends the process with `ShellScope.quit()`. Inside the
lambda, `ShellScope.coroutineScope` is the runtime's own scope on the GTK main thread: launch the work
that opens or closes windows there. `exitWithLastWindow` defaults to `true`, which keeps the behaviour
above.

## Windows and the bar surface

`WindowSpec(title, width, height, background = null, decorations = true, cssClass = null)`
is a normal toplevel; `background` installs a per-window CSS rule and plain windows get
12 px horizontal / 6 px vertical margins around their root box.

`BarWindowSpec` describes a layer-shell surface; every field has a default, so
`barWindow { MyBar() }` mounts your bar as the production layer surface:

| Field | Default | Meaning |
| --- | --- | --- |
| `title` | `"KN Shell"` | GTK window title |
| `height` / `width` | `40` / `1280` | requested surface size (px) |
| `layer` | `GTK_LAYER_SHELL_LAYER_TOP` | `TOP`, `BOTTOM`, `OVERLAY` or `BACKGROUND` |
| `anchors` | `Top, Left, Right` | edges the surface is pinned to (`BarAnchor.*`) |
| `margins` | `top = 8, left = 10, right = 10, bottom = 0` | per-edge offsets (px) |
| `exclusiveZone` | `ExclusiveZone.Auto` | reserved space: `Auto`, `None`, `Fixed(px)` |
| `keyboardMode` | `GTK_LAYER_SHELL_KEYBOARD_MODE_NONE` | when the surface may take focus |
| `namespace` | `"kn-shell"` | layer namespace in `hyprctl layers` |

```kotlin
barWindow(
    BarWindowSpec(
        height = 36,
        anchors = setOf(BarAnchor.Bottom, BarAnchor.Left, BarAnchor.Right),
        margins = Margins(top = 0, left = 8, right = 8, bottom = 6),
        exclusiveZone = ExclusiveZone.None,           // floating bar
        keyboardMode = GTK_LAYER_SHELL_KEYBOARD_MODE_ON_DEMAND,
    ),
) { BottomBar() }
```

`Auto` reserves exactly the surface height, `None` reserves nothing and `Fixed(px)` reserves an
explicit amount. Layer-shell needs a wlroots compositor (Hyprland / Sway / Niri); on
GNOME/Mutter `gtk_layer_is_supported()` is false and the window degrades to a normal toplevel.
Bars are transparent by default (`window.kn-window.kn-bar`); the kit pills paint the
background.

### One bar, several islands

A bar is ONE layer-shell surface spanning the output, so several islands go into one window
placed by `CenterBox` — not into several `barWindow` calls, which would each claim their own
exclusive zone and stack on top of each other:

```kotlin
barWindow(BarWindowSpec(width = -1, height = -1, anchors = setOf(BarAnchor.Top, BarAnchor.Left, BarAnchor.Right))) {
    CenterBox(
        modifier = Modifier.fillWidth(),
        start = { Island(Modifier.inputRegion()) { Workspaces() } },
        center = { Island(Modifier.inputRegion()) { Clock() } },
        end = { Island(Modifier.inputRegion()) { Status() } },
    )
}
```

### Input region

Wayland delivers pointer input to the whole **surface rectangle**, transparent pixels included,
so the gaps between islands would swallow every click meant for the window behind the bar.
wlr-layer-shell has no input-region API, so the runtime shapes the surface itself
(`dev.knshell.shell.InputRegion`): the clickable area is the union of the bounds of the widgets
tagged `Modifier.inputRegion()`.

- Tag each island, not the bar root — the tag is not inherited.
- No tagged widget in a bar = the default full-surface region (a bar that does not opt in
  behaves exactly as before).
- The union is re-read every 250 ms and pushed to the compositor only when it changed, so
  reshaping lags a geometry change by at most that much (a permanent frame tick would make the
  bar render at 60 fps forever).
- Wayland only: on X11 the region code is a no-op.

## Reactive services

`Services` (`dev.knshell.services.Services`) is the framework-style entry point: each
service is a small object with a `state: StateFlow` fed from Rust plus its own actions.
Services start **lazily on first access**, so touching `Services.media` subscribes it, and
the ones in `Services` run for the rest of the process.

Every service is a `ShellService` with `start()` and `stop()`, both idempotent. An app that wants a
service to run only while something shows it creates its own instance and stops it (`shell-app`
counts the widgets that use each service). A stopped service keeps its last state; in `rust-core`
the thread behind it stops sampling, or stops CAVA, until the next subscriber.

| Service | Flow | Type | Source |
| --- | --- | --- | --- |
| `Services.windows` | `state` | `List<WindowInfo>` | `ext-foreign-toplevel-list-v1` events |
| `Services.workspaces` | `state` | `List<WorkspaceInfo>` | Hyprland event socket |
| `Services.media` | `state` | `MediaState` | `playerctl --follow` (event-driven) |
| `Services.volume` | `state` | `Int` (0–150) | `pactl` poll |
| `Services.cpu` | `state`, `history` | `CpuStats?` | `/proc/stat`, cpufreq, `hwmon` (1 s) |
| `Services.memory` | `state`, `history` | `MemoryStats?` | `/proc/meminfo` (1 s) |
| `Services.gpu` | `state`, `history` | `List<GpuStats>?` | NVML (NVIDIA), sysfs (AMD, Intel), `i915` performance counters (1 s) |
| `Services.disks` | `state`, `history` | `DiskStats?` | `/proc/diskstats` (1 s), `statvfs` (10 s) |
| `Services.sensors` | `state`, `history` | `List<TemperatureReading>?` | `hwmon` (1 s) |
| `Services.spectrum` | `state` | `List<Int>` (16 × 0..100) | CAVA raw stream |
| `Services.battery` | `state` | `BatteryState` | `/sys/class/power_supply` poll (2 s) |
| `Services.hyprland` | `activeWindow`, `currentSubmap` | `ActiveWindow?`, `String` | Hyprland event socket + safety refresh |
| `Services.network` | `state` | `NetworkState` (rx/tx rates, totals, interface, `connection_type`, `ssid`, `signal_strength`, `ip_address`) | `/proc/net/dev` on the default-route interface (1 s) + `ip`/`nmcli` details (5 s) |
| `Services.notifications` | `state` (id, app, summary, body, urgency, icon, actions), `doNotDisturb` | `List<NotificationInfo>`, `Boolean` | server: own `org.freedesktop.Notifications` (expiry timers, DND, actions, closed events); observer fallback: `dbus-monitor` |

### Machine statistics

`cpu`, `memory`, `gpu`, `disks` and `sensors` share one shape: `state` is the latest sample and
`null` until the first one arrives (rates need two samples, so after a second), `history` holds the
last 60 samples, the oldest first. A service samples from its start until the process ends.

```kotlin
val cpu by Services.cpu.state.collectAsState()
val history by Services.cpu.history.collectAsState()

Label(cpu?.usagePercent?.let { "${it.whole()}%" } ?: "—")
Sparkline(history.map { it.usagePercent })
```

(`Sparkline` stands for a chart of your own.) A value the machine does not report is `null`, never
zero. Sizes are in bytes, rates in bytes per second.

| Type | Fields |
|---|---|
| `CpuStats` | `usagePercent`, `frequencyMhz`, `temperatureCelsius`, `cores` (`id`, `usagePercent`, `frequencyMhz` of each logical processor) |
| `MemoryStats` | `totalBytes`, `usedBytes`, `availableBytes`, `swapTotalBytes`, `swapUsedBytes` |
| `GpuStats` | `id` (PCI address), `vendor`, `name`, `state` (`ACTIVE`, `SUSPENDED`), `usagePercent`, `memoryUsedBytes`, `memoryTotalBytes`, `temperatureCelsius`, `frequencyMhz`, `powerWatts`, `encoderPercent`, `decoderPercent` |
| `DiskStats` | `filesystems` (`device`, `mountPoint`, `fsType`, `totalBytes`, `usedBytes`, `availableBytes`), `disks` (`name`, `readBytesPerSec`, `writeBytesPerSec`) |
| `TemperatureReading` | `id`, `chip`, `label`, `celsius` |

Filesystems are those on block devices, one per device (the subvolumes of btrfs count once);
network and virtual filesystems are left out. Rates are listed for physical disks only.

#### Graphics cards

| | NVIDIA | AMD | Intel |
|---|---|---|---|
| load | yes | yes | `i915` only, with the right to read performance counters |
| video memory | yes | yes | no |
| temperature, power | what NVML reports | what `amdgpu` reports | discrete cards |
| clock | yes | yes | yes |
| encoder, decoder | yes | no | no |

NVIDIA cards need the proprietary driver: NVML is loaded at run time. AMD and Intel support is
tested against made up `/sys` trees only.

A card that runtime power management has powered down is listed as `SUSPENDED` without readings and
is not woken. A card that is awake is read every second, which may keep it from ever getting idle
enough to power down; that matters on a laptop running on battery.

The load counters of Intel cards cover the whole machine, so the kernel gives them to a process with
`CAP_PERFMON`, or to anyone after

```bash
sudo sysctl kernel.perf_event_paranoid=0
```

This lets every local user watch system-wide performance events, so decide whether you want that.
Giving the capability to the shell itself with `setcap` is not recommended: such a program runs in
secure-execution mode, where the dynamic loader and GLib ignore parts of the environment.

`cargo run --example stats_dump` in `rust-core` prints what the services read on your machine.

Workspaces are event-driven: the service listens on
`$XDG_RUNTIME_DIR/hypr/$HYPRLAND_INSTANCE_SIGNATURE/.socket2.sock` and re-reads
`hyprctl -j workspaces` on `workspace>>`, `movewindow>>`, `renameworkspace>>`, … events.
Without the socket it polls every 400 ms; while listening a 2 s safety poll catches missed
events. The instance signature used for `hyprctl` is discovered automatically, so the
polling fallback also works when the shell was started outside the compositor environment.

```kotlin
@Composable
fun MyModule() {
    val volume by Services.volume.state.collectAsState()
    val media by Services.media.state.collectAsState()

    Label("$volume%  ${media.artist} - ${media.title}",
        modifier = Modifier.onClick { Services.media.togglePlayPause() })
}
```

Actions live on the service itself: `Services.volume.setVolume(45)`,
`Services.media.togglePlayPause()`, `Services.workspaces.focus("2")`.

**StateFlow → Compose path:** Rust invokes a UniFFI callback on its own thread → the
the service's listener writes `flow.value` → `collect` in `LaunchedEffect` runs on
`GLibDispatcher` and writes Compose state → the next 16 ms tick calls
`Snapshot.sendApplyNotifications()`, the Recomposer recomposes and the applier calls `gtk_*`
on the GTK thread. The same tick advances animations (`withFrameNanos`): time-based `durationMs` + `Easing`, spring, or a shared `Animate { t -> … }` progress; callbacks
never touch GTK, so UI code needs no locking.

**Notifications have two modes.** If `org.freedesktop.Notifications` is free (the user's
daemon — swaync/mako/dunst — is stopped), the shell **is** the notification server: it serves
the freedesktop spec (`Notify`, `CloseNotification`, `GetCapabilities`,
`GetServerInformation`, plus `KnInvokeAction`) and emits `NotificationClosed` /
`ActionInvoked`. Control API: `Services.notifications.dismiss(id)`,
`invokeAction(id, action)`, `isServer`, `clear()`. If another daemon owns the name (common:
swaync holds it and refuses replacement), the service degrades to a passive observer that
only parses `Notify` calls for history. Expiry timeouts are not implemented yet.

`Shell.run` does not start any service. Lazy access starts the services a module touches, or call
`Services.startAll()` yourself to subscribe everything. `Shell.services` refers to `Services`.

## Monitors

`ShellScope.monitors` is a `StateFlow<List<Monitor>>` of the display's monitors, updated when one is
plugged in or unplugged. A `Monitor` has its `connector` (`DP-1`, as the compositor names it),
`description`, logical geometry and `scale`. `BarWindowSpec(output = "DP-1")` puts a bar on that
monitor; `null` lets the compositor choose. To keep a bar on every monitor, collect `monitors` in
`coroutineScope` and open and close the windows per connector.

## Actions

```kotlin
Shell.Hyprland.focusWorkspace("2")                            // workspace chip click
Shell.Hyprland.dispatch("hl.dsp.focus({ workspace = \"2\" })") // raw Lua dispatcher
Shell.Hyprland.spawn("foot")                                  // sh -c, detached
```

Hyprland ≥ 0.56 evaluates dispatchers as Lua, so `dispatch` takes a full expression (legacy
`workspace N` payloads fail there). `focusWorkspace` tries the Lua form first and falls back
to legacy `dispatch workspace <name>`. `spawn` discards stdio, reaps the child in a thread
and never blocks the shell.

## Utilities

The library ships **no bar, no modules and no theme**. Layout comes from the generic
widgets, data from `Services`, styling from the Modifier DSL, and a few utilities
remove boilerplate:

`dev.knshell.ui.primitives`:

| Utility | What it is |
| --- | --- |
| `Space(width, height)`, `HSpace(w)`, `VSpace(h)`, `Spacer(modifier)` | empty boxes for spacing |
| `Text(text, modifier, size = 13, color = null, transitionMs = 200, ellipsize = false, maxWidthChars = -1)` | plain label |

Layout: `Row`, `Column`, `Box`, `CenterBox`, `Stack`, `Overlay` from `dev.knshell.compose`.
`Box` is the **block-flow** container (the "div": children one under another), not Compose's
`Box`; put children on top of each other with `Stack` (container = largest child) or, when the
overlay must not affect the measured size, with `Overlay`.
Colours: the `Catppuccin` palette object (`dev.knshell.compose`); build any other palette
with the Modifier DSL. Icons are not a font glyph: `Icon` lives in `:icons:core`
(`dev.knshell.compose.Icon(icon: IconRef, modifier, size = 24, color = null, transitionMs = 200, strokeWidth = null)`)
and renders the pack's SVG through librsvg — see [`icons.md`](icons.md).

```kotlin
@Composable
fun MyBar() {
    CenterBox(
        modifier = Modifier.align(h = Align.Fill).height(40)
            .fontFamily("JetBrainsMono Nerd Font").fontSize(13),
        start = { Row(spacing = 6) { Clock() } },
        center = { Space(16) },
        end = { Row(spacing = 6) { Volume() } },
    )
}
```

`start`, `center` and `end` are three **regions**, and each region is a real box: anything you
compose into one region shares that box, so `start = { Clock(); Space(8); Workspaces() }` needs no
wrapper `Row`. The slot is structural (`CenterSlot.Start/Center/End`), so conditional content in
one region can never move the others. Sizing is GTK's, not Compose's: the centre region is centred
on the **whole width** of the box and keeps its natural width while the sides shrink; a side takes
the leftover only when it contains an expanding child (`Modifier.fillWidth()` inside `start`
stretches it up to the centre). The full allocation order, the push-in clamps and the
`shrink-center-last` default are in [layout-model.md](layout-model.md) → "CenterBox: who gets the
width".

Services are plain `StateFlow`s — collect them into Compose state yourself:

```kotlin
@Composable
fun Volume() {
    val volume by Services.volume.state.collectAsState()

    Row(
        spacing = 6,
        modifier = Modifier.padding(horizontal = 14, vertical = 5)
            .background(Catppuccin.Surface0, radius = 16, shadow = true)
            .margin(horizontal = 5).textColor(Catppuccin.Green),
    ) {
        Icon("\uF028")
        Text(volume.toString() + "%")
        Slider(value = volume.toFloat(), min = 0f, max = 100f, step = 5f) {
            Services.volume.setVolume(it.toInt())
        }
    }
}
```

### Plain widgets (reset)

Every widget created by the DSL — `Row`, `Column`, `Box`, `CenterBox`, `Label`, `Button`,
`Canvas`, `Slider` — carries the `kn-plain` class. A single global stylesheet at provider
priority **650** strips Adwaita's defaults: backgrounds, borders, box-shadow, outline and
focus ring, padding, margins, min-width/min-height, text shadows, transitions, colour and
font overrides, the `:hover/:active/:checked/:focus/:focus-visible/:disabled/:backdrop`
button states and the `GtkScale` `trough`/`highlight`/`slider` sub-nodes.

It is the GTK analogue of an HTML CSS reset: a widget paints only what your Modifier says.
Per-widget modifier CSS is registered at priority **700** (above the reset), so
`Modifier.background(...)`, `textColor(...)`, `fontSize(...)` always win.

Everything the reset removes is styleable with **typed modifiers** (no rawStyle needed):

```kotlin
Button(
    "ok",
    modifier = Modifier
        .padding(horizontal = 10, vertical = 4)
        .minWidth(48)
        .background(Catppuccin.Surface0, radius = 8, transitionMs = 150)
        .hoverBackground(Catppuccin.Surface1)
        .pressedBackground(Catppuccin.Surface3)
        .hoverTextColor(Color.White)
        .focusRing(Catppuccin.Mauve),
) { }

Slider(
    value = 50f,
    modifier = Modifier.width(96).height(16).slider(
        troughColor = Catppuccin.Surface1,
        troughHeight = 6,
        highlightColor = Catppuccin.Green,
        knobColor = Catppuccin.Text,
        knobSize = 12,
    ),
    onValueChange = { },
)

Label("selectable", Modifier.selection(Catppuccin.Base, Catppuccin.Mauve))
```

The reset is installed once after `gtk_init()`, by both `Shell.run` and the legacy
`runComposeWindow`. Implementation: `compose/Reset.kt`.

### Modifier reference (`dev.knshell.compose`)

| Modifier | Effect |
| --- | --- |
| `padding(horizontal, vertical)` / `padding(all)` | CSS padding |
| `margin(horizontal, vertical)` | GTK start/end and top/bottom margins |
| `background(color, radius, shadow, borderWidth, borderColor, transitionMs)` | CSS background, radius, optional shadow/border, CSS transition |
| `radius(px)` | all corners: `border-radius: Npx` (circle: `size / 2`, pill: `height / 2`) |
| `radius(horizontal, vertical)` | elliptical corners: `border-radius: Hpx Vpx` |
| `radius(topLeft, topRight, bottomRight, bottomLeft)` | per-corner radii (clockwise) |
| `radius(Corner(h, v), …)` | per-corner elliptical radii (`Corner(10, 4)`) |
| `hoverBackground(color)` | `:hover` background rule |
| `pressedBackground(color)` / `checkedBackground(color)` / `disabledBackground(color)` | `:active` / `:checked` / `:disabled` background rules |
| `hoverTextColor(color)` / `checkedTextColor(color)` | text colour for `:hover` / `:checked` |
| `focusRing(color, width = 2, offset = 0)` | keyboard focus outline for `:focus-visible` |
| `minWidth(px)` / `minHeight(px)` / `minSize(w, h)` | CSS minimums after the plain reset removed the theme's |
| `maxWidth(px)` / `maxHeight(px)` / `maxSize(w, h)` | ceiling on the size this widget may be given: it clamps an explicit `width()/height()/size()` request **and**, inside a `Row`/`Column`/`Box` (a `KnBoxLayout` container), the size the manager hands the child — natural content included. GTK has no max-size API, so the second half is an emulation by the layout manager; outside one, only an explicit request is capped. The ceiling stops at the child's own minimum (`min` beats `max`, as in CSS), so give the child a way to shrink — `ellipsize`/`wrap` on a `Label` |
| `textColor(color, transitionMs = 200)` / `fontSize(px)` / `fontFamily(name)` / `bold()` | CSS text declarations; `transitionMs` animates the text colour |
| `transition(ms)` | native GTK transition for colour-like props (color/background/border/shadow/opacity) |
| `gradient(colors…, angleDeg)` / `radialGradient(colors…)` | CSS gradient background |
| `glow(color, blur, spread)` | coloured box-shadow glow |
| `italic()` / `underline()` / `strikethrough()` | `font-style: italic` / `text-decoration-line` |
| `fontWeight(weight)` | numeric weight: `100` thin, `300` light, `400` normal, `500` medium, `600` semiBold, `700` bold, `800` extraBold, `900` black |
| `thin()` / `light()` / `medium()` / `semiBold()` / `extraBold()` / `black()` | named aliases for the weights above |
| `letterSpacing(px)` | CSS `letter-spacing` (fractional ok) |
| `selection(color, background)` | text-selection colours inside a label |
| `slider(troughColor, troughHeight, highlightColor, knobColor, knobSize)` | typed styling of `GtkScale` trough/highlight/knob |
| `size(w, h)` / `width(w)` / `height(h)` | `gtk_widget_set_size_request` |
| `animatedWidth` / `animatedHeight` / `animatedSize` (`target`, `minMainSize`, `crossSize`, `spacing`) | Compose-owned size animation as a `Modifier` on the container (see `docs/framework-api.md` → Animated size) |
| `align(h = …, v = …)` / `align(Align.…)` | unified alignment on one or both axes |
| `hExpand()` / `vExpand()` / `expand()` | grow + fill on one axis / both |
| `fillWidth()` / `fillHeight()` / `fillAll()` | shorthand for expand + fill |
| `centerH()` / `centerV()` / `centerBoth()` | shorthand for align(Center) |
| `opacity(value)` | `gtk_widget_set_opacity` |
| `clipOverflow()` | `gtk_widget_set_overflow(GTK_OVERFLOW_HIDDEN)` — clip children to the allocation |
| `onClick { … }` | click gesture on any widget (Label, Icon, Box, …) |
| `onHover(onEnter, onExit)` | hover enter/exit callbacks |
| `cursor(name)` / `pointerCursor()` | mouse cursor while hovering (`pointer`, `text`, `default`, …) |
| `rawStyle(selector, declarations)` | escape hatch: arbitrary CSS scoped to the widget |

### Radius examples

```kotlin
Box(Modifier.size(40, 40).background(color).radius(20))              // circle
Box(Modifier.size(120, 28).background(color).radius(14))             // pill
Box(Modifier.background(color).radius(horizontal = 16, vertical = 6)) // elliptical
Box(Modifier.background(color).radius(topLeft = 12, topRight = 0, bottomRight = 12, bottomLeft = 0))
Box(Modifier.background(color).radius(Corner(10, 4), Corner(10), Corner(2), Corner(2)))
```

Later modifiers win on order as usual: `background(color, radius = 8)` overrides an earlier
`radius(12)` when placed after it.

### Text that does not affect layout

GTK measures children, so a `Label` forces its line height onto the parent — a 16px chip
with a 13px label grows to ~17px. Put such content in `Overlay`: its children are painted on
top (centered) and never affect the measured size. Combine with `clipOverflow()` to clip the
overflow. See `docs/layout-model.md` for the full contract.

```kotlin
Overlay(
    Modifier
        .size(16, 16)
        .radius(8)
        .background(Catppuccin.Surface3)
        .clipOverflow(),
) {
    Text("2", size = 10)   // 10px label: drawn inside 16px, does not stretch the chip
}
```

Give the Overlay its size through the Modifier. It deliberately does **not** set
`hexpand`/`vexpand`: `GtkBox` aggregates its children's expand flags, so an expanding
Overlay would make the surrounding box claim extra space and stretch (e.g. a workspace chip
stretched across the whole row). If you *do* want the overlay to fill a parent that already
allocates space, pass `Modifier.align(Align.Fill)` explicitly.

Verified semantics: a `GtkOverlay` whose children are all in the overlay list with
`measure-overlay` off measures 0×0 even with a 17px overlay label — no placeholder main child
is needed (a main child would always be measured). Use `Overlay` for badges, counters, icons
over fixed-size shapes; keep a regular `Label` where the text *should* size its container, and
use `Stack` when the container should be as large as its largest child.

### Keeping a container width constant

If a child animates its width, the parent (`GtkBox`) width changes every frame. Reserve a
fixed slot per child and animate inside it:

```kotlin
Row(spacing = 0, modifier = Modifier.padding(horizontal = 8, vertical = 4)) {
    list.forEach { workspace ->
        key(workspace.name) {
            Box(Modifier.width(48).height(28)) {   // slot: constant 48px
                WorkspaceChip(workspace)           // chip: 16 → 32 px, centered
            }
        }
    }
}
```

The row width is now `slots * 48 + padding * 2` and never changes when the active item
moves; only the chip inside its slot animates (`Modifier.align(h = Align.Center)` keeps it
centered). This also removes the parent-layout jitter caused by several simultaneous width
animations.

### Text formatting

Whole-label styling uses modifiers (`fontSize`, `fontFamily`, `bold`, `italic`,
`underline`, `strikethrough`, `fontWeight`, `letterSpacing`, `textColor`). Beyond that,
`Label` exposes the GTK text options:

```kotlin
Label(
    text = longTitle,
    modifier = Modifier.fontSize(13).textColor(Grayscale.Foreground),
    wrap = true,          // allow multiple lines
    ellipsize = true,     // truncate with "…" when the width is constrained
    align = 0f,           // 0 = left, 0.5 = center, 1 = right
    maxLines = 2,         // -1 = unlimited (needs wrap)
    maxWidthChars = 26,   // font-aware width clamp + automatic "…"; -1 = off
)
```

For mixed inline styles in one label use Pango markup (`markup = true`, or the `Markup`
helper):

```kotlin
Markup("<b>CPU</b> <span foreground='#e06c75'>54°C</span>  <i>fan</i> 720rpm")
```

Note on truncation: `ellipsize = true` alone does nothing until the label's allocation is
smaller than its natural width. Use `maxWidthChars` — it lowers the label minimum, so Pango
draws "…" at the right place for the current font. A pixel `maxWidth(...)` caps the allocation
as well, but only down to the child's own minimum: a label that neither wraps nor ellipsizes
has minimum == natural, so the cap has nothing to take and the text stays whole (GTK widgets do
not clip — forcing it smaller paints the label over its neighbours). Combine the two:
`Label(…, ellipsize = true, modifier = Modifier.maxWidth(220))`, or just `maxWidthChars`.

Supported markup includes `<b>`, `<i>`, `<u>`, `<s>`, `<big>`, `<small>`, `<tt>`,
`<span foreground=… background=… size=… font_family=…>`. CSS modifiers still apply to the
whole label; GTK CSS has no `line-height` — use Pango `<span>` where needed.

Numbers: `dev.knshell.ui` has `Float.format(decimals)`, `.whole()`, `.percent(decimals)`
(Kotlin/Native has no `String.format`).

## Extending

**Rust service.** Follow the pattern in `rust-core/src/lib.rs`: a `#[derive(uniffi::Record)]`
state struct, a `#[uniffi::export(callback_interface)]` trait (`Send + Sync`), a listener
registry (`static BATTERY: Registry<dyn BatteryListener>` in `listeners.rs`, added to
`remove_listener`), a `broadcast_*` over `BATTERY.snapshot()`, one named thread started on first
subscription that calls `BATTERY.wait_for_listeners()` before its work, and an exported
`subscribe_battery(listener: Box<dyn BatteryListener>) -> u64` returning `BATTERY.add(…)`. Then add
a `RustService` subclass in `framework/.../services/` (a `MutableStateFlow` in the object,
`subscribe()` returning `Subscription(listener, subscribeBattery(listener))`), register it in
`Services` with `by lazy { … .also { it.start() } }` and collect its `state` in a
composable. Gobley regenerates the `dev.knshell.core` bindings on build.

**Widget node.** Subclass `GtkNode` in `framework/.../compose/Widgets.kt`, implement
`attachChild`/`detachChild` if it has children, and emit it with `ComposeNode`. The applier
inserts children bottom-up (children before parents), which is what GTK needs.

```kotlin
class GtkSpinnerNode : GtkNode(gtk_spinner_new()!!)

@Composable
fun Spinner(modifier: Modifier = Modifier) = ComposeNode<GtkSpinnerNode, GtkApplier>(
    factory = { GtkSpinnerNode() },
    update = { set(modifier) { m -> applyModifier(m) } },
)
```

**Bar module.** Add a composable in your own file (there are no built-in visual modules)
built from `Row` / `Column` / `Space` / `Icon` / `Text` and the Modifier DSL; collect
``Services.*` if it needs live data.

## Limitations and caveats

* **GTK CSS has no `@keyframes`**, so every animation runs in Compose (time-based easing or springs, plus per-frame
  opacity). `transitionMs` only animates properties GTK can transition (`background-color`,
  `color`).
* **One GLib loop per process.** `Shell.run` blocks and must own GTK; there is no second
  runtime, and only `linuxX64` is configured.
* **Layer-shell needs wlroots.** On GNOME/Mutter bars become normal windows, and requested
  `width`/`height` are hints because the compositor stretches anchored surfaces.
* **External tools:** `hyprctl` (workspaces/actions), `pactl` (audio), `playerctl`
  (play/pause), MPRIS/DBus (media).
* **Polling:** media 700 ms, audio 500 ms, system 1 s; only windows and workspaces are
  event-driven (workspace fallback poll 400 ms). Media streams MPRIS changes through
  `playerctl --follow`, so play/pause and metadata reach the UI immediately.
* **Keyboard mode `NONE`** never takes focus; use `ON_DEMAND`/`EXCLUSIVE` for typing.
