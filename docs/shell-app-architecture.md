# shell-app architecture

**Status:** steps 1–5 are implemented, steps 6–8 are not. See [Not done yet](#not-done-yet).

`shell-app` is the real shell, a product built on `framework` and `shell-ui-kit`. It is no longer an
example. Everything a user sees is configurable at runtime from a file, without recompiling.

## Principles

- **One module, packages by feature.** A feature imports only `core`, never another feature.
- **One way to reach services: Koin.** The app never touches `Services.*`. Composables never call
  `injectDi()`: they get their dependencies as parameters.
- **Background work lives in services**, in `AppScope`, a `CoroutineScope` that lives as long as the
  process. `LaunchedEffect` is only for visual concerns: animations, timers that show or hide things.
- **The config is data, the widgets are code.** Widgets are written in Kotlin and registered by id. The
  config only composes them.
- **Features talk only through `CommandBus`.** IPC, Hyprland hotkeys and the config (`on-click`) call
  the same commands.

## Layout

```
dev/knshell/app/
  main.kt                 initKoin → ConfigService → SurfaceManager → Shell.run
  core/
    AppScope.kt
    config/               ShellConfig (@Serializable), ConfigService: StateFlow<ShellConfig>,
                          layers, last valid config, errors
    widgets/              WidgetFactory<P>, WidgetRegistry, rendering a widget from its config entry
    commands/             CommandBus: commands registered by features
    ipc/                  Unix socket server + `kn-shell msg …` client, both routed to CommandBus
    surfaces/             SurfaceManager: reconciles (barId × output) with windows
    services/             consumers of framework services: ref-counting, start/stop
  feature/
    bar/                  Island, bar layout from the config, bar.* commands
    theme/                ThemeService (polls the wallpaper itself), ShellTheme, theme.* commands
    workspaces/
    system/               cpu, gpu, ram widgets with their own *Params
    settings/             later: the settings GUI, which writes only settings.kdl
```

Each feature has its own Koin module. In it the feature binds its `WidgetFactory`s, its commands and
its services.

## Config

- **Format:** KDL, in `~/.config/kn-shell/`.
- **Layers,** later wins:
  1. defaults, in code;
  2. `config.kdl`, written by hand; the shell never writes it;
  3. `settings.kdl`, written only by the GUI.
- **Pipeline:** `rust-core` parses KDL with the `kdl` crate, merges the layers, watches the files with
  inotify and hands over JSON. Kotlin decodes the JSON into `ShellConfig` with
  `kotlinx.serialization.json`. The KDL → JSON convention is written down and tested: repeated nodes
  become an array, `node "x"` becomes `"x"`, `node a=1 b=2` becomes an object.
- **Errors on hot reload:**
  - A syntax error keeps the previous config whole.
  - A local error, such as an unknown widget id or a bad parameter, puts a red placeholder in place of
    that widget. The rest keeps working.
  - Both kinds of error raise a notification with the error text.

```kdl
bar "main" position="top" output="*" {
    start { workspaces }
    end {
        cpu tooltip="cores" on-click="launcher toggle"
        gpu
        ram unit="GiB"
    }
}
theme source="wallpaper" mode="dark" tuning="balanced"
```

## Widgets

```kotlin
interface WidgetFactory<P : Any> {
    val id: String
    val params: KSerializer<P>
    val defaults: P
    @Composable fun Content(params: P)
}

class CpuWidget(private val cpu: CpuService) : WidgetFactory<CpuParams> { … }
```

- Dependencies come through the constructor, injected by Koin.
- `Content` reads their `StateFlow`s and passes the values to a pure UI composable.
- A separate state holder exists only where there is real logic, such as a launcher with search.
- The typed params let a parse catch bad parameters, and they let the GUI generate a widget's form.

## Surfaces

`SurfaceManager` holds the `ShellScope` and reconciles the config with the open windows by the key
`(barId, output)`:

| Change | Action |
|---|---|
| a new bar | open a window |
| a bar removed | close its window |
| anchor or exclusive zone changed | recreate the window |
| only widgets changed | recompose; the window stays |

`output="*"` means every monitor. Plugging in or unplugging a monitor runs the reconciliation again.

## Services

A service starts on its first consumer and stops when no consumers are left (ref-counting). A widget or
a feature declares the services it needs.

## Changes outside shell-app

- **framework:**
  - `stop()` in `ShellService`;
  - opening and closing windows after `Shell.run` has started;
  - a list of monitors, with events when one is plugged in or unplugged.
- **rust-core:** KDL → JSON, merging the layers, an inotify watch.

## Steps

1. **Clean-up. — done**
   - Delete the demo: `ui/demo/`, `NotificationCenter`, `KN_SHELL_DEMO`, `-Pdemo`.
   - Use Koin only. This also removes the duplicate `WindowsService()`, `AudioService()` and others that
     `infrastructureModule` creates next to the instances in `Services.*`.
   - Move the code into `core/` and `feature/*`.
   - Add `AppScope`. `ThemeService` polls the wallpaper itself.
2. **Widget registry — done** with typed params. The bar is built from a `ShellConfig` written in code.
3. **Windows at runtime — done.** framework opens and closes windows after the start; `SurfaceManager`
   for one monitor.
4. **Config file — done.** rust-core: KDL → JSON, layers, inotify. Add `ConfigService`, hot reload and error handling.
5. **Commands, IPC and the CLI — done.** Add `on-click` in the config.
6. **Ref-counting of services.** Add `stop()` in framework and rust-core.
7. **Several monitors** in framework and `SurfaceManager`.
8. **The settings GUI** on `settings.kdl`.

## Not done yet

### Steps still open

- **Step 6, ref-counting of services.** Every service in `servicesModule` still starts in `main` and runs
  for the whole session, whether a widget uses it or not. `ShellService` has no `stop()`, and the
  listener registries in `rust-core` (`listeners.rs`) cannot unsubscribe.
- **Step 7, several monitors.** `SurfaceManager` keys surfaces by `(owner, id, output)`, but `output` is
  always the default one. The framework has no list of monitors and no hotplug events, so
  `output="*"` is not supported.
- **Step 8, the settings GUI.** Not started.

### Gaps in the finished steps

- **Config layers.** `rust-core` reads and watches only `config.kdl`. The merge with `settings.kdl` waits
  for step 8.
- **Errors are not notifications.** A config error shows a red `⚠ config` badge in the bar, not a
  notification. With zero bars it shows only in the log.
- **`on-click` on widgets with their own clicks.** On `workspaces`, both the widget's click and
  `on-click` may fire. Not checked.
- **Not checked at runtime:** steps 3–5 pass their tests and build, but nobody has run them in a live
  shell yet:
  - hot reload;
  - hiding a bar;
  - `msg` commands;
  - `shell quit` and the removal of the socket.

### Known bugs

- **`RamIndicator` percent.** In `display=percent` mode it computes `totalBytes / usedBytes`: the ratio
  is inverted and uses integer division.
- **A Json warning** in `KdlConfigService.kt`, left over from before.
