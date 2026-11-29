# Atlas: research results (hot swap, preview process, Wayland)

Status: researched, hot swap rejected, the `spike-wl` spike (child → host) finished. Next: implementing
Atlas without hot swap. Details of the experiments: `~/CODING/preview-poc/KNOWLEDGE.md` (sections 8–9),
the spike `~/CODING/preview-poc/spike-wl/`.

## 1. Hot swap in Kotlin/Native: we do not do it

- There is no official hot reload for K/N. JetBrains Compose Hot Reload is JVM Desktop only.
- In-process `dlopen`/`dlclose`: every .so has its own K/N runtime, GC roots, TLS destructors and GTK
  callbacks on pointers into the .so. After `dlclose` a SIGSEGV follows with a delay. Confirmed by an
  analysis of `keel` (`README.md`, `doc/前序讨论.md`).
- The model of `keel` (no `dlclose`, a new .so on every reload): RSS grows with every reload.
- LLVM JIT (KotlinConf 2026, relinking into the process): `~/.konan/dependencies/llvm-21-*` has no
  `libLLVM`/ORC, so it is not available.
- Decided: a code change = a restart of the process. State is saved separately.

## 2. Flicker on restart

- Cause: the child is a visible toplevel window on the desktop.
- Solution: the child must not be on the desktop (in-process, or a separate Wayland client of our server,
  see section 4).

## 3. Broadway: an optional transport, not the core

- Gives: running without a desktop window, viewing in a browser, real GDK events.
- Does not give: hot reload, zero copy, isolation of a component.
- The frame rate under broadway depends on the activity of the browser (a background tab gets no rAF).
- Trap: `/usr/sbin/broadwayd` is a gtk3 binary. GTK4 needs `/usr/bin/gtk4-broadwayd`.

## 4. Zero copy: what there is and what there is not

- `GskRenderer.render_texture` returns a `GdkDmabufTexture` (ngl and vulkan), but there is no public
  getter of the fd or GL id.
- Fallback: `texture.download` into RAM ≈ 1.7 ms a frame for 400×300 (≈480 KB). Acceptable for a preview.
- Headless options (Xvfb, sway, weston headless) are either software or need sudo or packages. Not
  chosen.
- `waylandcraft` (GPLv3, a compositor in Minecraft) is a reference for the same dmabuf direction. Do not
  copy the code.

## 5. Spike: the host is a Wayland compositor (`spike-wl`)

Verified:
- A GTK4 child with the `WAYLAND_DISPLAY` of our server. No window on the desktop.
- The child sends `linux-dmabuf`; the host imports it through `GdkDmabufTextureBuilder` → `Gtk.Picture`.
  A screenshot confirmed it.
- Input: `GtkEventControllerMotion` + `GtkGestureClick` → `wl_pointer`. A click through `/dev/uinput`
  gives `clicks: N`.

What GTK 4.24.1 requires of a server (`gdk/wayland/gdkdisplay-wayland.c`): `wl_compositor`, `wl_shm`,
`wl_data_device_manager` (mandatory), further `wl_subcompositor`, `xdg_wm_base`, `wl_seat`. Without them:
`Gdk-WARNING: does not provide one or more of the required interfaces`.

Traps:
- GDK does not close the dup'ed fds passed to the builder → a destroy callback is needed (otherwise about
  1 fd per frame).
- `wl_pointer.enter` has to come before motion/button.
- Without `wp_presentation` GDK keeps half the rate (60 commits/s instead of 144). Fix: send `presented`
  from the host's frame clock. Sending it right in commit gives a runaway of about 4800 commits/s.
- Release control: a replaced dmabuf is released on the host's next tick (the previous frame has been
  sent already). This is not full tracking of render completion, but no tearing was observed.
- Not verified: child and host on the same GPU.

State of the spike: finished for the demo. `comp_host.c` holds several surfaces (one `Gtk.Picture` per
surface), `child_elements.py` provides three elements (button/slider/progress). Verified: dmabuf on all
surfaces, input into the right surface (`SPIKE_SELFTEST=1`), release of a replaced buffer on the host's
next tick, destroying one surface without a crash, restarting the child (`kill -9` → the host lives, new
surfaces after 500 ms), a stable number of fds, about 144 commits/s per surface. Fixed traps: SIGPIPE
when a client dies, a use-after-free in `pending_fb` (iterate from the end). Limitations: the host has to
be visible (otherwise the frame clock stands and the child gets no release), no keyboard, subsurface or
popup, release does not track render completion fully.

## 6. The preview option "one element = one surface"

- The child creates a separate toplevel per element, without CSD (`gtk_window_set_decorated(FALSE)`), the
  size of the element.
- The host has one `Gtk.Picture` per surface, input is routed to the Picture under the cursor.
- Verified in `spike-wl`: three toplevels → three Pictures; `SPIKE_SELFTEST` clicks the button surface,
  the child sees the click in exactly it.
- Alternatives (one surface with a host-side crop; a subsurface) are rejected: extra rendering, complex
  routing.

## 7. Open decisions for Atlas

- Process: an in-process catalog (simple, no dmabuf) vs out of process through a Wayland surface
  (isolation, zero copy). The spike proved the out-of-process way for several surfaces (dmabuf + input +
  release), but without hot swap isolation is needed less → in-process by default.
- Modules: core/ui-kit as one module with two packages or two Gradle modules.
- Where the runner goes: **a separate consumer module** (like `shell-app`) depending on `framework`. Not
  inside `framework`: the framework is a library for outside developers, Atlas is a tool, separate from
  it.
- Phases: A, a runner for one component (`Shell.run`); B, a catalog with controls.

**Decisions taken (in force, they refine the items above):**
- In-process; out of process through a Wayland surface is postponed.
- A module `atlas:core` (directory `atlas/core`) (DSL, args model, runner, UI) separate from `framework`;
  `framework` knows nothing about Atlas.
- The runner is the compilation `linuxX64Atlas` in `shell-app` (`demo/shell-app/src/linuxX64Atlas`), not
  a separate module; the executable `atlas` (debug) with the entry point `atlas.main`.

## 8. A headless display for the MCP daemon (accepted)

Context: `atlas/mcp` has to drive the atlas invisibly, with no window on the desktop and no input
devices.

- **Our own minimal compositor in Rust** (`headless-compositor/src/lib.rs`, protocol bindings of
  `wayland-server`). Accepted. It only provides the handshake, `configure` and `wl_callback.done`; it
  draws nothing, and `wl_seat` has neither keyboard nor mouse. Input goes through the inspector.
- **GPU through `linux-dmabuf`** (`headless-compositor/src/dmabuf.rs`). With `wl_shm` alone GTK could not
  show a frame from the GPU (`GskVulkanRenderer`: "Queue family does not support surface", GL crashed on
  llvmpipe). Announcing protocol v4 with a render node in the feedback is enough: buffers are accepted
  and released at once without import, and the compositor needs no graphics libraries. Verified on NVIDIA
  (RTX 4060): `GskVulkanRenderer`, 100 cycles of "change → screenshot" with no errors.
- **KWin rejected** as a heavy dependency: it drags the whole desktop stack in for the sake of a headless
  mode.
- **Broadway rejected** for this task: `gtk4-broadwayd` froze the frame clock without a browser client,
  so recomposition and layout did not happen. Item 3 above describes the same dependency on a client.
- Details of the daemon, its tools and limitations: `docs/storybook/README.md`, section "MCP".

## 9. An MCP tool that is not tied to a project (accepted)

- A project configures nothing for the tool: the tool asks Gradle with its own init script which modules
  have the task `runAtlas…Executable…`. A config file and guessing from the directory structure are
  rejected.
- Creating that task is moved into the plugin `dev.knshell.atlas` (`atlas/plugin`).
- The plugin is compiled with `kotlin("jvm")` and not `kotlin-dsl`: the Kotlin built into Gradle 8.10 is
  older than the metadata of the Kotlin Gradle plugin 2.x.
- Postponed: publishing `framework` and `atlas:core`, without which another repository cannot get the
  libraries.
