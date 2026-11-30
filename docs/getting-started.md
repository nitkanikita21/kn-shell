# Building, running and testing

## What you need

| What | Why |
|---|---|
| Linux x86_64 | the only target (`linuxX64`) |
| GTK **4.24+** with `gio-unix-2.0` | the interface; `PixelImage` uses an API of 4.24 |
| gtk4-layer-shell 1.x | bars and overlays |
| librsvg, fontconfig, libepoxy | icons, fonts, shaders |
| `pkg-config` and the headers of the libraries above, `wayland-client` | C interop |
| Rust through **rustup** | `rust-core`, `palette-core`, the compositor, MCP; Gobley registers the target through rustup |
| JDK 21 | Gradle |
| `cava`, `playerctl`, `pactl` | while the shell runs: spectrum, media, volume |
| `awww` | optional: the example shell takes wallpapers for its palette from it |
| `fc-scan`, `fc-list`, `tar` | the fonts of the atlas |
| `python-gobject`, `at-spi2-core` | only for `scripts/a11y-check.py` |

The libraries on Arch: `pacman -S gtk4 gtk4-layer-shell librsvg fontconfig libepoxy wayland pkgconf`.

Bars need a compositor with the wlr-layer-shell protocol (Hyprland, Sway, Niri). On GNOME/Mutter a bar
becomes an ordinary window. The component catalog and the tests work anywhere.

## The first build

It needs the network: Gradle dependencies, the Kotlin/Native toolchain (about 1 GB), crates, the icon
set and the fonts of the atlas. Afterwards everything comes from the cache.

If there is a `.tools/env.sh` in the root, `gradlew` and the scripts pick it up themselves (a local
`JAVA_HOME`, caches and a Rust toolchain). Without it the system ones are used.

IntelliJ IDEA starts Gradle directly; `Sync` works with no extra setup when the Gradle JVM is JDK 21.

## Running

```bash
./gradlew :demo:shell-ui-kit:runAtlas                  # the component catalog
./gradlew :demo:shell-ui-kit:runAtlas -Pstory=UButton/Keyboard

./gradlew run                                          # the example shell, release
./gradlew run -Pdemo                                   # and the demo window of the kit
./gradlew -t dev                                       # debug, restarted after every change
```

More about the example shell: [`demo/shell-app/README.md`](../demo/shell-app/README.md).

## Tests

```bash
# logic, no display
./gradlew :framework:linuxX64Test :atlas:core:linuxX64Test :icons:core:linuxX64Test :demo:shell-ui-kit:linuxX64Test

# GTK: under headless-compositor, nothing appears on the desktop
./gradlew :framework:linuxX64GraphicsTest :atlas:core:linuxX64GraphicsTest :icons:core:linuxX64GraphicsTest

# Rust, the KSP processor, the Gradle plugin
./gradlew :atlas:mcp:check :headless-compositor:check
./gradlew :atlas:processor:test
./gradlew -p atlas/plugin test
```

## The visual check

There are no reference pictures in git. On a new machine (or after an update of GTK, cairo or the
fonts) record them first, on code without your changes, and check afterwards:

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenRecord         # record
./gradlew :demo:shell-ui-kit:atlasGoldenCheck          # compare
```

How many processes share a run is set for a particular machine:

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Patlas.goldenWorkers=8    # once
echo 'atlas.goldenWorkers=8' >> local.properties                         # for good here, not in git
```

The default is 4 (half the threads on a machine with fewer than 8). Each process, with a compositor of
its own, takes roughly 100 MB of memory.

## Accessibility

```bash
./gradlew :demo:shell-ui-kit:linkAtlasDebugExecutableLinuxX64 :headless-compositor:cargoBuild
scripts/a11y-check.py                                   # what AT-SPI sees
```

How it sounds in Orca is checked by hand, with the checklist in the
[README of the kit](../demo/shell-ui-kit/README.md#checking-with-a-screen-reader-by-hand).
