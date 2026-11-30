# shell-app

An **example** shell on `framework` and [`shell-ui-kit`](../shell-ui-kit/README.md), not a part of the
framework.

Today it is a layer-shell bar at the top of the screen with an island in the middle (a workspace
switcher). The theme comes from the current wallpaper: the theme service asks `awww` every three
seconds, and `palette-core` extracts a palette from the picture. Without `awww` the theme stays
neutral.

## Running

```bash
./gradlew run                         # release (LTO, slower to link)
./gradlew dev                         # debug, the log in the terminal
./gradlew -t dev                      # rebuild and restart after every change of the sources

./gradlew run -Pdemo                  # plus a window that demonstrates the kit (also with dev)
```

`-t` is Gradle's continuous build: it watches every input of the build, Kotlin, Rust and C alike. The
shell is replaced once a build succeeds; a failed one leaves the running shell as it is. `Ctrl+D`
or `Ctrl+C` stops both. With `run` and `dev` the shell is a child of the Gradle daemon; to run it on
its own, start `build/bin/linuxX64/releaseExecutable/shell-app.kexe`.

The bar needs a compositor with wlr-layer-shell. `hyprctl layers` shows it in the `TOP` layer with the
namespace `kn-shell`. If another bar is already running (waybar, for example), this one is placed
below it.

## Where things are

The code is in `src/linuxX64Main/kotlin/`:

| Path | Contents |
|---|---|
| `main.kt` | the windows of the shell |
| `dev/knshell/app/ui/bar/` | the island and the workspaces |
| `dev/knshell/app/ui/demo/` | the demo window of the kit |
| `dev/knshell/app/ui/notifications/` | a notification centre on the cards of the kit |
| `dev/knshell/app/theme/` | wallpapers, palette, theme service |
| `dev/knshell/app/ipc/` | a Unix socket server |
| `dev/knshell/app/di/` | Koin |

Writing a bar of your own: [`docs/bar-api.md`](../../docs/bar-api.md) and
[`docs/shell-api.md`](../../docs/shell-api.md). How a wallpaper becomes a theme:
[`docs/theme.md`](../../docs/theme.md).
