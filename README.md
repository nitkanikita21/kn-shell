# kn-shell

**English** · [Українська](README.uk.md)

**A Wayland desktop shell in Kotlin/Native: the interface is written in Compose and drawn with native
GTK 4 widgets, while the system side (compositor, audio, media, notifications) lives in Rust.**

![Shell windows built from the UI kit](docs/images/shell-windows.png)

<sub>The "shell windows" canvas of the kit's catalog: settings, quick settings, a system monitor and a
media player. The data is made up, the widgets are real.</sub>

## What is inside

| | |
|---|---|
| **Framework** [`framework/`](framework/MODULE.md) | Compose Runtime on top of GTK 4: `Row`/`Column`/`Box`, `Modifier`, animations, windows and layer-shell bars, popovers, keyboard, focus, ARIA semantics, reactive system services |
| **Atlas** [`atlas/`](docs/atlas.md) | A component catalog in the spirit of Storybook: stories, variant matrices, canvases, keyboard scripts, visual regression checks and an MCP server |
| **UI kit** [`demo/shell-ui-kit/`](demo/shell-ui-kit/README.md) | 41 accessible components following the WAI-ARIA patterns, with an API in the spirit of Nuxt UI and a theme derived from the wallpaper |
| **Example shell** [`demo/shell-app/`](demo/shell-app/README.md) | A layer-shell bar built on the framework and the kit |
| **Headless compositor** [`headless-compositor/`](headless-compositor/README.md) | A small Wayland compositor in Rust: GTK tests and screenshots with no window on your desktop |

> `demo/` is an **example** of using the framework, not a part of it: do not depend on it. Dependencies
> go one way only: `shell-app` → `shell-ui-kit` → `framework`.

## A taste of the code

```kotlin
fun main() = Shell.run {
    barWindow(BarWindowSpec(height = 36)) {
        val volume by Shell.services.volume.state.collectAsState()

        CenterBox(
            modifier = Modifier.fillWidth(),
            start = { Label("kn-shell") },
            center = { Space(16) },
            end = { Label("Volume $volume%") },
        )
    }
}
```

Windows are declared rather than assembled by hand; GTK draws everything, Compose recomposes it, and
the state of the system arrives as `StateFlow`s.

## Components

<picture>
  <source media="(prefers-color-scheme: light)" srcset="docs/images/components-light.png">
  <img alt="Components of the UI kit" src="docs/images/components-dark.png">
</picture>

<sub>These are the reference pictures of the visual check: this is how the components actually render,
in the dark and the light theme.</sub>

```kotlin
UTheme(tokens) {
    val toaster = rememberUToaster()
    OverlayHost(Modifier.expand()) {
        USurface(Modifier.expand()) {
            UButton("Save", onClick = { toaster.add(UToast("Saved", color = UColor.Success)) })
        }
        UToasterHost(toaster)
    }
}
```

## Atlas

Every component has stories: parameters change on the fly, and a matrix shows all variants at once.

![Variant matrix of the button](docs/images/atlas-matrix.png)

<table>
  <tr>
    <td width="50%"><img src="docs/images/atlas-canvas.png" alt="A canvas with pan and zoom"></td>
    <td width="50%"><img src="docs/images/atlas-script.png" alt="A keyboard script, step by step"></td>
  </tr>
  <tr>
    <td><b>Canvases.</b> The whole kit or entire screens on one surface that pans and zooms.</td>
    <td><b>Scripts.</b> Keyboard behaviour written as code, replayed step by step or watched live.</td>
  </tr>
</table>

![A full visual check in progress](docs/images/atlas-check.png)

The **visual check** renders every story without a screen, compares it with its reference picture pixel
by pixel and runs the scripts. A run is split between processes: the 1318 pictures of the kit take
about 2 minutes with 8 processes (on a 12-thread CPU).

More in [`docs/atlas.md`](docs/atlas.md).

## Quick start

You need Linux x86_64, GTK 4.24+, gtk4-layer-shell, librsvg, fontconfig, libepoxy, Rust (rustup) and
JDK 21. The full list is in [`docs/getting-started.md`](docs/getting-started.md).

```bash
git clone https://github.com/nitkanikita21/kn-shell.git
cd kn-shell

./gradlew :demo:shell-ui-kit:runAtlas       # the component catalog in a window
./gradlew run                               # the example bar (needs a layer-shell compositor)
./gradlew run -Pdemo                        # the same, plus a demo window of the kit
./gradlew -t dev                            # debug build, restarted after every change
```

The first build is long and needs the network: Gradle, the Kotlin/Native toolchain, crates and fonts.

Tests and the visual check:

```bash
./gradlew :framework:linuxX64Test :atlas:core:linuxX64Test :demo:shell-ui-kit:linuxX64Test
./gradlew :framework:linuxX64GraphicsTest :atlas:core:linuxX64GraphicsTest      # GTK, headless

./gradlew :demo:shell-ui-kit:atlasGoldenRecord    # record reference pictures on this machine
./gradlew :demo:shell-ui-kit:atlasGoldenCheck     # compare against them
```

## How it fits together

```
 your code          Shell.run { barWindow { MyBar() } }
                         │
 framework          Compose Runtime ──▶ GtkApplier ──▶ GTK 4 + gtk4-layer-shell ──▶ Wayland
                         ▲
                         │  UniFFI
 rust-core          windows · workspaces · media · audio · network · battery · notifications
```

Details in [`docs/architecture.md`](docs/architecture.md).

## Modules

| Module | Contents |
|---|---|
| [`framework/`](framework/MODULE.md) | the GTK bridge, the Compose DSL, windows, services, the inspector |
| [`rust-core/`](rust-core/README.md) | system services exported to Kotlin through UniFFI |
| [`palette-core/`](palette-core/README.md) | a palette from the wallpaper |
| [`icons/core/`](icons/core/MODULE.md), `icons-packs/`, [`icons-plugin/`](icons-plugin/MODULE.md) | typed icons (Lucide) and their generation |
| `atlas/core`, `atlas/plugin`, `atlas/processor`, `atlas/mcp` | the catalog: DSL and UI, Gradle plugin, KSP processor, MCP daemon |
| [`headless-compositor/`](headless-compositor/README.md) | the Wayland compositor with no screen |
| [`demo/`](demo/shell-app/README.md) | examples: the UI kit and the shell |

## Documentation

| Using | Writing an interface |
|---|---|
| [Getting started](docs/getting-started.md) | [Shell API](docs/shell-api.md) |
| [Architecture](docs/architecture.md) | [Writing a bar](docs/bar-api.md) |
| [Using Atlas](docs/atlas.md) | [Framework API contract](docs/framework-api.md) |
| [UI kit](demo/shell-ui-kit/README.md) | [Layout model](docs/layout-model.md) |
| [Colour tokens](docs/color-tokens.md) | [Icons](docs/icons.md) |
| [Full documentation index](docs/README.md) | [Theme](docs/theme.md) |

## Status

This is a work in progress, not a finished product.

- `linuxX64` only. Bars need a compositor with wlr-layer-shell (Hyprland, Sway, Niri); on
  GNOME/Mutter they become ordinary windows.
- `framework` and `atlas` are not published anywhere yet: they can only be used inside this repository.
- Reference pictures are not kept in git: they depend on the versions of GTK, cairo and the fonts, so
  each machine records its own.

## License

[MIT](LICENSE). Third-party libraries and the downloaded fonts and icons keep their own licences.
