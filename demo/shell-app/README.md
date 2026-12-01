# shell-app

An **example** shell on `framework` and [`shell-ui-kit`](../shell-ui-kit/README.md), not a part of the
framework.

Today it is a layer-shell bar at the top of the screen with islands for the workspace switcher and
the CPU, GPU and RAM indicators. The theme comes from the current wallpaper: the theme service asks `awww` every three
seconds, and `palette-core` extracts a palette from the picture. Without `awww` the theme stays
neutral.

All text of the shell is set in `JetBrainsMono Nerd Font`, which must be installed on the system
(`ttf-jetbrains-mono-nerd` on Arch Linux).

Developing it: [`docs/shell-app-guide.md`](../../docs/shell-app-guide.md). The design and what is
left: [`docs/shell-app-architecture.md`](../../docs/shell-app-architecture.md).

## Running

```bash
./gradlew run                         # release (LTO, slower to link)
./gradlew dev                         # debug, the log in the terminal
./gradlew -t dev                      # rebuild and restart after every change of the sources
```

`-t` is Gradle's continuous build: it watches every input of the build, Kotlin, Rust and C alike. The
shell is replaced once a build succeeds; a failed one leaves the running shell as it is. `Ctrl+D`
or `Ctrl+C` stops both. With `run` and `dev` the shell is a child of the Gradle daemon; to run it on
its own, start `build/bin/linuxX64/releaseExecutable/shell-app.kexe`.

The bar needs a compositor with wlr-layer-shell. `hyprctl layers` shows it in the `TOP` layer with the
namespace `kn-shell`. If another bar is already running (waybar, for example), this one is placed
below it.

## Config

The bar and the theme come from a config file in KDL. Start from the example:

```bash
mkdir -p ~/.config/kn-shell
cp config.example.kdl ~/.config/kn-shell/config.kdl
```

The shell reads the first of these that is set:

1. `$KN_SHELL_CONFIG`, a path to the file;
2. `$XDG_CONFIG_HOME/kn-shell/config.kdl`;
3. `~/.config/kn-shell/config.kdl`.

It reloads the file on every save; no restart is needed. Next to it, `settings.kdl` (or
`$KN_SHELL_SETTINGS`) is read over it: that file is for the settings GUI, the shell never writes
`config.kdl`. A node of `settings.kdl` with the same name and first argument as one of `config.kdl`
(`bar "main"`, `theme`) overrides its properties; if it has children, they replace the earlier
children as a whole. Other nodes are added. `config path` prints both files.

The schema:

```kdl
bar "<id>" position="top" output="*" {   // repeatable; the id is unique; position is "top" or "bottom" (optional);
                                         // output is "*" (every monitor), a monitor such as "DP-1",
                                         // or left out (the compositor chooses)
    start  { cpu; ram display="percent" }   // start, center and end are each optional and at most once
    center { workspaces }
    end    { gpu }
}
theme mode="dark" tuning="balanced"        // at most once; mode is "auto", "dark" or "light";
                                           // tuning is "off", "subtle", "balanced" or "vivid"
```

A widget is a node named by its id. Its properties are its params, for example `display="percent"`
for `ram`. KDL 2.0 syntax applies: booleans are `#true` and `#false`.

Every widget also takes `on-click="<command>"`, a command line run when the widget is clicked, for
example `workspaces on-click="theme reload"`. The command is one of the commands listed below; a line
that names no command shows a red placeholder for that widget.

What happens on errors:

- **A syntax or structure error** (an unknown node, a bad value, a duplicate bar id) keeps the last valid
  config. A red "⚠ config" badge appears at the end of the bar; its tooltip shows the error as
  `file:line: message`. Fixing the file removes the badge.
- **A bad widget entry** (an unknown id or a bad param) shows a red placeholder in place of that widget.
  The rest of the bar keeps working.
- **No file** means the defaults, the same bar as `config.example.kdl`.

## Commands

Every feature registers its commands on one bus. The same commands can be run three ways: from the
config (`on-click`, above), from the command line, and over the socket.

### The command line

```bash
shell-app.kexe msg <command…>     # e.g. shell-app.kexe msg bar toggle
shell-app.kexe msg help           # every command, with its arguments and a short help
```

`msg` sends the command to the running shell and prints its output. It exits 0 on success and 1 when
the shell reports an error or is not running; errors go to stderr. Quote arguments that contain spaces:
`shell-app.kexe msg workspaces focus "work 1"`.

To toggle the bars from Hyprland, bind the command:

```conf
bind = SUPER, B, exec, /path/to/shell-app.kexe msg bar toggle
```

### The socket

The shell listens on a Unix socket, by default `$XDG_RUNTIME_DIR/kn-shell.sock` (or
`/tmp/kn-shell-<uid>.sock` without it). `$KN_SHELL_SOCKET` sets another path. The socket is `0600`,
so only the owner can use it.

The protocol is one line each way, then the connection closes:

- the client sends a JSON array of strings, the command's tokens, and a newline:
  `["bar","toggle"]`;
- the shell answers with a JSON object and a newline: `{"ok":true,"output":"…"}` or
  `{"ok":false,"error":"…"}`. A malformed request gets `{"ok":false,"error":"Bad request: …"}`.

Requests are limited to 64 KiB. `msg help` answers the list of commands.

### The commands

| Command | What it does |
|---|---|
| `help` | lists every command |
| `bar show [id]`, `bar hide [id]`, `bar toggle [id]` | shows or hides the bar `id`, or every bar when there is no id; `toggle` hides all of them if any is shown, and shows them all otherwise |
| `theme reload` | re-reads the wallpaper and re-derives the theme |
| `workspaces focus <name>` | switches to the workspace `name` |
| `config path` | prints the paths of the config files, `config.kdl` and `settings.kdl` |
| `config problem` | prints what is wrong with the config file, or `ok` |
| `config set <node[:arg]> <key> <value>` | writes a setting to `settings.kdl`, e.g. `config set bar:main position bottom`; the rest of the file stays |
| `config unset <node[:arg]> [key]` | removes a setting, or a whole node, from `settings.kdl` |
| `shell services` | lists the services, whether they run and how many widgets use them |
| `shell quit` | stops the shell |

## Where things are

The code is in `src/linuxX64Main/kotlin/`:

| Path | Contents |
|---|---|
| `main.kt` | the composition root: starts Koin and the services, declares the windows and wires the features |
| `dev/knshell/app/core/` | process scope (`AppScope`), Koin (`di/`), the framework services module (`services/`), the command bus (`commands/`), the Unix socket server and CLI client (`ipc/`), formatting (`format/`) |
| `dev/knshell/app/core/config/` | `ShellConfig`, the KDL tree and its decoder, the config file's path and watcher (`KdlConfigService`), the default config in code (`DefaultConfig.kt`) |
| `dev/knshell/app/core/widgets/` | `WidgetFactory`, `WidgetRegistry` and `WidgetSlot`: widgets register by id and the config refers to them by that id |
| `dev/knshell/app/core/surfaces/` | `SurfaceManager`: reconciles the windows a feature wants with the windows open (`SurfaceKey` = owner, id, output); `OutputTarget`: which monitors a surface is on |
| `dev/knshell/app/core/services/` | the framework services in Koin, and `ServiceUsage`: a service runs while a widget that declares it is shown |
| `dev/knshell/app/feature/bar/` | the islands and the layout of the bar |
| `dev/knshell/app/feature/workspaces/` | the workspace switcher |
| `dev/knshell/app/feature/system/` | CPU, GPU and RAM indicators |
| `dev/knshell/app/feature/theme/` | wallpapers, palette, theme service, `ShellTheme` |

Writing a bar of your own: [`docs/bar-api.md`](../../docs/bar-api.md) and
[`docs/shell-api.md`](../../docs/shell-api.md). How a wallpaper becomes a theme:
[`docs/theme.md`](../../docs/theme.md).
