# Developing shell-app

How to add things to the shell: widgets, commands, services, windows, config. The design behind it is
in [shell-app-architecture.md](shell-app-architecture.md); this page is the practical side.

## The loop

```bash
./gradlew -t :demo:shell-app:dev        # debug build; replaced after every successful rebuild
```

- `-t` watches every input of the build (Kotlin, Rust, C). A failed build leaves the running shell
  as it is. `Ctrl+D` or `Ctrl+C` stops both.
- The log of the shell is in the same terminal.
- Only one shell runs per socket. With another bar already running, point the dev shell elsewhere:
  `KN_SHELL_CONFIG=/tmp/dev.kdl KN_SHELL_SOCKET=/tmp/dev.sock ./gradlew -t :demo:shell-app:dev`.
- The config reloads on save; no rebuild is needed to move widgets around.
- `KN_HOVER_DEBUG=1` logs pointer enter and leave on widgets with hover handlers, and every popup
  opening and closing: the first thing to look at when a tooltip or menu misbehaves.

Talk to the running shell:

```bash
shell-app.kexe msg help                       # every command
shell-app.kexe msg shell services             # which services run, and for how many widgets
shell-app.kexe msg config problem             # what is wrong with the config, or "ok"
shell-app.kexe msg config set theme mode light
```

(`shell-app.kexe` is `demo/shell-app/build/bin/linuxX64/debugExecutable/shell-app.kexe`; pass the same
`KN_SHELL_SOCKET` as the shell.)

## Where code goes

```
dev/knshell/app/
  main.kt         the composition root: Koin, the feature modules, the windows
  core/           the mechanisms: config, widgets, commands, ipc, surfaces, services
  ui/             shared looks of the shell: Indicator, IndicatorLook
  feature/<name>/ one feature: its widgets, commands, services, windows, Koin module
```

Rules:

- **A feature imports `core` and `ui`, never another feature.** Features talk through commands
  (`CommandBus`).
- **Dependencies come through constructors**, bound in the feature's Koin module. Composables never
  look anything up: a widget's `Content` passes what it needs down as parameters.
- **Background work runs in a service**, in `AppScope`. `LaunchedEffect` is for visual things only
  (animations, timers that show or hide something).
- **UI is built from `shell-ui-kit`** (`UBadge`, `UTooltip`, `UButton`, …). Colours, sizes and fonts
  come from `UTheme.tokens`; every window is already inside `ShellTheme`.

A new feature is a package plus one line in `main.kt`:

```kotlin
initKoin(listOf(themeModule, workspacesModule, systemModule, barModule, batteryModule))
```

Add the module to `KoinGraphTest` as well (see [Tests](#tests)).

## A widget

A widget is a `WidgetFactory`: an id the config refers to, typed params, the services it reads, and
its content.

```kotlin
// feature/battery/BatteryWidget.kt
@Serializable
data class BatteryParams(
    @SerialName("show-percent") val showPercent: Boolean = true,
)

class BatteryWidget(private val battery: BatteryService) : WidgetFactory<BatteryParams> {
    override val id = "battery"
    override val params: KSerializer<BatteryParams> = BatteryParams.serializer()
    override val services: List<ShellService> = listOf(battery)

    @Composable
    override fun Content(params: BatteryParams) {
        val state by battery.state.collectAsState()
        BatteryIndicator(state, params.showPercent)
    }
}

/** Pure UI: takes values, knows nothing of services. This is the part to preview and test. */
@Composable
fun BatteryIndicator(state: BatteryState, showPercent: Boolean) {
    if (!state.present) return
    UBadge(
        label = if (showPercent) "${state.percent}%" else "",
        leadingIcon = if (state.charging) Lucide.BatteryCharging else Lucide.Battery,
        variant = UVariant.Subtle,
    )
}
```

```kotlin
// feature/battery/BatteryModule.kt
val batteryModule = module {
    single { BatteryWidget(get()) } bind WidgetFactory::class
}
```

Then in the config:

```kdl
bar "main" {
    end { battery show-percent=#false on-click="theme reload" }
}
```

An indicator (a value with an icon in the bar) is better built on `ui/Indicator`: its params class
implements `IndicatorLook` (`style`, `color`, `icon`), and `Indicator(text, look = params, icon, …)`
draws it as a badge or as text, in the configured colour, with a tooltip. The user then configures
it like every other indicator.

What you get without writing it:

- **Params.** The node's properties are decoded into `BatteryParams` strictly: an unknown key or a
  wrong type shows a red `⚠ battery` placeholder with the message in its tooltip, and the rest of the
  bar keeps working. Defaults fill in what the config leaves out. Name params in kebab case with
  `@SerialName`, as KDL configs are written.
- **Services on demand.** The services in `services` run while at least one widget that lists them is
  shown, and stop 5 s after the last one goes. List every service the widget reads; a service it does
  not list may not be running. Actions (`WorkspacesService.focus`) work without a subscription.
- **`on-click`.** Any widget takes `on-click="<command>"`. Clicks the widget handles itself (a button
  inside it) do not run it; the innermost click handler wins.
- **Hot reload.** Moving, adding or changing widgets in the config recomposes the bar without
  reopening its window.

A service keeps its last value when stopped, and a `SampledService` (CPU, memory, GPU, disks,
sensors) keeps a minute of `history` for charts.

## A command

Commands are how features are driven from outside: the CLI, Hyprland key bindings
(`bind = SUPER, B, exec, shell-app.kexe msg bar toggle`) and `on-click`.

```kotlin
class BatteryCommands(private val battery: BatteryService) : CommandProvider {
    override val namespace = "battery"
    override val commands = listOf(
        CommandSpec(name = "status", help = "Print the charge") { args ->
            args.expect(0..0, "battery status") ?: CommandResult.Ok("${battery.state.value.percent}%")
        },
    )
}
```

```kotlin
single { BatteryCommands(get()) } bind CommandProvider::class
```

- Handlers run on IPC threads as well as on the UI thread: change state through `StateFlow`s.
- Return `CommandResult.Error("…")` for a user mistake; a thrown exception becomes an error too.
- A command that reads a service's state needs the service running. If no widget guarantees that,
  start it in the handler and stop it afterwards, or keep a lease with `ServiceUsage`.
- `main` registers every `CommandProvider` after Koin has built the graph, so a provider may depend
  on anything, the bus included.

## A service of the app

Logic of the shell that is not a framework service (a launcher index, a clipboard history) is a class
in the feature, a Koin `single`, working in `AppScope`:

```kotlin
class ClipboardHistory(private val scope: AppScope) {
    private val items = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = items.asStateFlow()

    fun start() {
        scope.launch { /* collect, poll, … */ }
    }
}
```

Expose state as `StateFlow`, actions as methods. Start it from `main` if it runs for the whole
process (as the theme does). If widgets should switch it on and off, implement `ShellService`
(`start`, `stop`, both idempotent) and list it in the widgets' `services`.

## A framework service (new data from the system)

Data the machine provides (a new sensor, a D-Bus API) goes into `rust-core` and `framework`, not into
the shell. The steps are in [shell-api.md, Extending](shell-api.md#extending): a Rust registry and
thread that sleeps without listeners, a `subscribe_*` that returns an id, a `RustService` in
`framework`. Then bind it in `core/services/ServicesModule.kt`:

```kotlin
single { BatteryService() } bind ShellService::class
```

Bind it there and nowhere else: one instance per service. `shell services` lists it from then on.

## A window of its own

The bar is one owner of surfaces; a feature can own others (a panel, an OSD, a notification stack).
Describe the windows you want from state, and let `SurfaceManager` open and close them:

```kotlin
class VolumeOsd(private val volume: AudioService) {
    private val visible = MutableStateFlow(false)

    fun attach(surfaces: SurfaceManager, scope: CoroutineScope): Job = scope.launch {
        visible.collect { shown ->
            surfaces.reconcile(OWNER, if (shown) listOf(request()) else emptyList())
        }
    }

    private fun request() = SurfaceRequest(
        key = SurfaceKey(OWNER, "osd"),
        window = BarWindowSpec(
            anchors = setOf(BarAnchor.Bottom),
            exclusiveZone = ExclusiveZone.None,
            layer = BarLayer.Overlay,
            width = -1,
            height = -1,
        ),
    ) { VolumeOsdContent(volume) }

    private companion object { const val OWNER = "osd" }
}
```

and attach it in `main`, inside `Shell.run`, next to the bars:

```kotlin
koin.get<VolumeOsd>().attach(surfaces, coroutineScope)
```

- `reconcile(owner, requests)` opens new keys, closes keys that are gone, and reopens a key whose
  `BarWindowSpec` changed. The same key and spec keep the window; its content recomposes by itself.
- One window per monitor: one request per `Monitor.connector`, with `SurfaceKey(…, output = it)` and
  `BarWindowSpec(output = it)`. `OutputTarget.resolve` turns `"*"` or a connector into that list;
  collect `ShellScope.monitors` with your state, as `BarSurfaces` does.
- Every surface is wrapped in `ShellTheme`, so the kit's components look right without anything else.
- Keyboard input in a layer surface needs `keyboardMode = GTK_LAYER_SHELL_KEYBOARD_MODE_ON_DEMAND`.
- Call `reconcile` on the GTK main thread: collect in `coroutineScope` of `Shell.run`.

## Config

**Params of a widget** need nothing in `core`: add a field to its `@Serializable` params class.

**A new top-level node** (say `osd position="bottom"`) is part of the schema in `core/config`:

1. a data class and a field with a default in `ShellConfig.kt`;
2. a case in `Decoder.decodeDocument` and a `decodeOsd` in `ConfigDecoder.kt`, which fails with
   `fail(node, "…")` for anything it does not understand (the message gets `file:line:` by itself);
3. a test in `ConfigDecoderTest.kt`: what decodes, and what is rejected with which line.

Read the config live in the feature with `config.config.map { it.osd }.distinctUntilChanged()`.

Layers: `settings.kdl` is read over `config.kdl` with no knowledge of the schema. A node with the same
name and first argument overrides properties key by key; children, when given, replace the earlier
children whole. So keep identities stable (`bar "main"`), and put lists the user edits as children.

## Settings (what the GUI writes)

The settings GUI changes the shell only by writing `settings.kdl` through `SettingsStore`; the
watcher reloads the config, and everything follows it as it follows hand edits.

```kotlin
store.set(SettingTarget("bar", "main"), "position", "bottom")
store.set(SettingTarget("theme"), "mode", "light")
store.unset(SettingTarget("theme"), "mode")            // back to config.kdl or the default
store.setChildren(SettingTarget("bar", "main"), "end { cpu; battery show-percent=#false }")
```

- Each call keeps the rest of the file, comments included, and replaces the file at once.
- A file that does not parse is not touched; the call returns a failure with the reason.
- The calls read and write a file: make them off the GTK main thread.
- The current values to show in a form are `ConfigService.config`, the merged result.

## Tests

The tests run without a display (`./gradlew :demo:shell-app:linuxX64Test`). What to cover, and with
what:

| What | How |
|---|---|
| a pure UI composable | the atlas: a story for its states (see [atlas.md](atlas.md)) |
| widget params | `WidgetRegistry(listOf(MyWidget(…)), Json).resolve(WidgetEntry("id", params))` |
| commands | `CommandBus(listOf(MyCommands(…))).dispatch("ns name arg")` |
| windows a feature wants | `SurfaceManager` with a fake `SurfaceHost` (see `BarSurfacesTest`) |
| config | `StaticConfigService(ShellConfig(…))`, and `ConfigDecoderTest` for new nodes |
| services on demand | `ServiceUsage` with a manual `Later` (see `ServiceUsageTest`) |
| the Koin graph | add the module to `KoinGraphTest`: a cycle in the graph kills the shell at start |

Rust code has `cargo test` in its crate; the framework has `:framework:linuxX64Test` and, for anything
that needs GTK, `:framework:linuxX64GraphicsTest` under headless-compositor.

## Before you commit

- `./gradlew :demo:shell-app:linuxX64Test` passes; `cargo test` too if you touched Rust.
- The feature's module is in `main.kt` and in `KoinGraphTest`.
- A widget lists every service it reads.
- `config.example.kdl` and the schema in `demo/shell-app/README.md` show any new node or param.
- Run it: `./gradlew -t :demo:shell-app:dev`, then `msg shell services` and `msg config problem`.
