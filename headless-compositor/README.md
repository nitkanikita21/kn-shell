# headless-compositor

A Wayland compositor with no screen, written in Rust: exactly as much of the protocol as a GTK 4 client
needs to run without a display. It draws nothing and needs no system compositor. The GTK tests of the
repository, the visual check of the atlas and its MCP daemon all run on it.

```bash
cargo run --release --manifest-path headless-compositor/Cargo.toml -- -- <command> [args]
```

| Invocation | What it does |
|---|---|
| `headless-compositor [<socket>]` | serves until killed; start clients with that `WAYLAND_DISPLAY` |
| `headless-compositor [<socket>] -- <command>` | runs the command as a client of a private display and exits with its status |

| Variable | Meaning |
|---|---|
| `HEADLESS_COMPOSITOR_SCALE` | a whole number, 1 by default: the scale of the output |
| `HEADLESS_COMPOSITOR_KEYS` | set by the compositor itself for the command: the socket through which it presses keys |

Without `XDG_RUNTIME_DIR` (a CI container, a bare shell) a private directory is made and removed again.

## What it can do

- windows and popups (a popup stands where its anchor and gravity put it);
- a virtual keyboard;
- `linux-dmabuf` when there is a render node, otherwise software rendering through `wl_shm`.

There is **no pointer** and no layer-shell. One compositor has one keyboard and one focus, so parallel
runs start one each.
