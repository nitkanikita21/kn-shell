# Atlas and the UI kit: state of the work (hand-over to another computer)

A snapshot of 2026-11-30, `master`: the branches `atlas`, `ui-kit` and `atlas-ux` were merged into it as
squash commits, so work goes on from it. How to use the atlas: [`docs/atlas.md`](../atlas.md), the full
description: [`README.md`](README.md), the kit:
[`demo/shell-ui-kit/README.md`](../../demo/shell-ui-kit/README.md). Here is only what is needed to carry
on.

## Setting up a new machine

```bash
git checkout master

./gradlew :demo:shell-ui-kit:runAtlas                      # the catalog of the kit in a window
KN_SHELL_DEMO=1 ./scripts/run.sh                           # the bar and the demo window of the kit
cargo install --path atlas/mcp                             # the MCP tool → ~/.cargo/bin/atlas-mcp
claude mcp add --scope user atlas -- atlas-mcp             # once per machine
```

After registering, restart Claude Code in the root of the repository. The first search for the atlas goes
through Gradle; if there is no atlas binary yet, call the `reload` tool first.

Check the machine with `atlas-mcp doctor`. Needed: GTK 4 with `gio-unix-2.0`, gtk4-layer-shell, librsvg,
fontconfig, libepoxy, Rust (cargo), JDK 21, `pkg-config`; for `a11y-check.py` also `python-gobject` and
`at-spi2-core`. `local.properties` is not committed (a machine path to konan).

## Tests

```bash
./gradlew :framework:linuxX64Test :atlas:core:linuxX64Test :icons:core:linuxX64Test :demo:shell-ui-kit:linuxX64Test
./gradlew :framework:linuxX64GraphicsTest :atlas:core:linuxX64GraphicsTest :icons:core:linuxX64GraphicsTest   # GTK
./gradlew :atlas:mcp:check :headless-compositor:check                                 # cargo test
./gradlew :demo:shell-ui-kit:atlasGoldenCheck                                         # looks and play
./gradlew :demo:shell-ui-kit:linkAtlasDebugExecutableLinuxX64 && scripts/a11y-check.py
```

GTK tests always run under `headless-compositor`: nothing appears on the desktop, and tests can press
keys. Any other client: `headless-compositor -- <command>`.

## History: what came with the branch `ui-kit`

- `demo/shell-app` and `demo/shell-ui-kit`; the design system moved into the kit, services stayed in the
  shell.
- `framework`: ARIA semantics, keyboard and focus, `Popup`, `OverlayHost`/`Portal`, `enabled`, the
  password field; the inspector sees popovers, roles, states and focus.
- `headless-compositor`: a virtual keyboard.
- Atlas: `play { }`, state frames, golden sets (Dark/Light), categories, `docs`.
- The kit: 23 components, stories, reference pictures in `demo/shell-ui-kit/atlas-goldens/` (not in git
  since 2026-11-29).
- `shell-app` moved to the kit; its catalog and the root `atlas-goldens/` were removed.

## History: what came with the branch `atlas-ux`

Search and keys; the bar over the preview (width, measuring, GTK Inspector), hiding panels, remembered
state; checking one story or group, the script tab; the MCP tools `search_stories`, `check_story`,
`check_status`, `set_width`. Mockup: `docs/storybook/mockups/atlas-ux.html`. Deliberately not done: an
accessibility panel and check, an event log.

### Fixed bugs of `framework` (check the `shell-app` bar)

- `width(…).height(…)` overwrote each other; so did two `align` or `fillWidth().vExpand()`.
- A focusable `Box`/`Column` was not a Tab stop.
- The content of a button did not get its width.
- `Label(wrap = true, maxWidthChars = …)` was cut to one line.
- The stacking order in `Stack` / `Overlay` for children added later.
- Older ones: sub-node styles, order and reordering of children, `Icon` after creation, `ShaderCanvas`.

After these fixes the `shell-app` bar only builds: the compositor has no layer-shell, **the bar was not
checked visually**.

## Canvases and the script player (2026-11-28)

- Atlas: `canvas { section { block / include } }`, pan and zoom; the script tab became a player with a
  frame per step. Mockup: `docs/storybook/mockups/atlas-scenario-canvas.html` (the "Player" was chosen
  from it, a canvas as a separate item of the tree, rows from the order in code, no goldens).
- The kit: the canvases "UI kit", "Shell mockup" and "Shell windows" (settings, quick settings, player,
  system indicators; the data is made up) in `src/linuxX64Atlas/kotlin/canvases/`.
- `framework`: `PanZoom` and `PanZoomState`; `Inspector.popups`; positions of widgets in a popover are now
  computed from the popover's surface (the inspector used to report wrong ones); `border(dashed = true)`;
  `chord()` takes digits.
- `headless-compositor`: a popup stands where its anchor and gravity put it.
- Touchpad: pinch, faster scrolling, inertia; the canvas takes a scroll over a slider. Background: dots
  (default), paper grain or plain (`PanZoomBackground`).
- Not verified: dragging a canvas with the mouse, `Ctrl`+wheel and touchpad gestures (the compositor has
  no pointer; tests check the maths, the choice of "whose scroll" and the keys). The touchpad speed
  (`TOUCHPAD_SPEED` in `PanZoom.kt`) and the inertia (`PanZoomGlide.kt`) were picked by eye.

## Environment controls (2026-11-29)

- `controls { }` replaced the list `environments`: switches, lists, numbers, text and colour, sections,
  explanations, `golden(…)` sets and `wrap`. Group args are described by the same methods.
- The environment panel is above the args and present on a canvas; the values are remembered. MCP:
  `get_controls`, `set_controls`, `reset_controls`, `set_environment`.
- The kit: mode, accent, corner radius (`stories/support/Controls.kt`). The Dark and Light reference
  pictures did not change (804).

## Checking from the window (2026-11-29)

- The button that checks all snapshots, a dialog with their number and time, progress with the time left,
  the picture just taken and a mark on the current story, "Stop". Collapsing the tree became an icon by
  the search.
- The report got `latest` (a picture while the run goes) and `seconds` (the length of a full run). A full
  check from the window now goes into `<output>/partial` and is moved after it ends.
- The width of the sidebar is limited (`maxWidth`): without it the content widened it.

## Fonts of the atlas (2026-11-29)

- `atlas { fonts("folder") }` and `fonts { url(…) }` replaced `goldenFonts`, the property
  `atlas.goldenFonts` and the root `golden-fonts/`. The kit downloads the same four files from releases
  (the fingerprint did not change: `5fd0e3c27e930fb2`).
- The first build needs the network: with `--offline` and an empty cache a golden run does not start.
- Plugin tests: `./gradlew -p atlas/plugin test`.

## Generated catalog (2026-11-29)

- `:atlas:processor` (KSP) writes `atlasCatalog` and `main` from the top level `val`s of the atlas that
  are not `private`; the hand-written `catalog.kt` and `main.kt` of the kit are removed. Order:
  `categories(…)`, then the alphabet.
- Processor tests: `./gradlew :atlas:processor:test`.

## Check screen, watching live, sharpness (2026-11-29)

- Any check started from the window opens the check screen; a run writes `live.json` after every step of a
  script, and `--live=<file>` sets the pace. "Watch live" is on the script tab; "Check story" and "Check
  group" are only at the top.
- Pictures are taken at 2× (a compositor with an output scale, `goldenScale`) and shown at the size of the
  story by the widget `PixelImage`.
- The cause of the "blur": at a screen scale ≠ 1 GTK first draws
  `gtk_snapshot_append_scaled_texture` in logical pixels and stretches it. `PixelImage` puts a plain
  texture exactly onto screen pixels; verified with an offscreen Vulkan renderer at 1.25 (pixel for
  pixel). **Do not use a scaled texture for sharp pictures.**
- Fixed: a window opened during a Gradle run overwrote the newer report with what it remembered after its
  own check.

## Memory leaks (2026-11-29)

- `framework`: widgets removed from the screen were not released (`StableRef` without `dispose`, the CSS
  provider of a widget without `unref`, a popover was not unparented), and `FocusScope` focused a
  destroyed widget. **The rule:** hand data to a GTK callback only through `connectSignal`, `addTimeout`
  or `pinned` + `releasePinned` (`compose/Pinned.kt`). `NodeReleaseGraphicsTest` watches over it.
- Atlas: a golden run no longer keeps PNGs in memory (a record waits in `<output>/record`).
- A full run: the process's own memory at the end is about 80 MB instead of 196. The memory of C
  libraries still grows (4 → 17 MB per run); the cause was not investigated.

## Parallel runs (2026-11-29)

- `--workers=N` deals cases out one by one among processes (`GoldenWorkers.kt`): each under a compositor of
  its own, in a shared directory with its own `report.<pid>-<i>.json`. Reference pictures, orphans and the
  all-or-nothing record are decided by the main process. Workers end as soon as it is gone.
- One shared compositor was deliberately not used: it has one keyboard and one focus.
- Measured: 4 processes 105–122 s, 8 processes 61 s (it was about 440 s); all 804 unchanged in three runs.

## Language and colour (2026-11-29)

- The interface of the atlas, the texts of stories and canvases and the built-in texts of the kit are
  English. The older sections here call buttons by their English names.
- The default hue of the kit's catalog and the accent of the atlas itself are blue.
- `demo/shell-app` was not touched: its own texts are Ukrainian.

## New components (2026-11-29)

- The kit: 41 components (it was 23). Added `UToggle`, `UToggleGroup`, `UToolbar`, `UListbox`,
  `USettingRow`, `UStat`, `USparkline`, `UMeter`, `USpinner`, `UTable`, `UTree`, `UCombobox`,
  `UCommandPalette`, `UCalendar`, `UNumberInput`, `UTextarea`, `UContextMenu`, `UDrawer` and submenus.
  Haiku agents wrote them from specifications, then they were fixed by hand. The canvases of the kit still
  build some of these things with code of their own (`canvases/`): they can move to the components.
- `framework`: `TextArea`, `Modifier.onSecondaryClick`, the roles Meter, Table, Grid, Row, Cell,
  GridCell, ColumnHeader, Tree, TreeItem, Toolbar, SpinButton and `Semantics.level`. Under the inspector
  and in golden runs the caret no longer blinks (a picture of a focused field depended on the moment).
- Key caps and the marks of checkboxes, radios and switches are centred on their line.
- A run: 1318 pictures, about 2 minutes with 8 processes.

## Next

1. Look at the bar and the demo: `KN_SHELL_DEMO=1 ./scripts/run.sh` (after the leak fixes also the
   popovers of the bar and closing windows).
2. On the PC: there are no reference pictures in git, so first
   `./gradlew :demo:shell-ui-kit:atlasGoldenRecord` on unchanged code, then `atlasGoldenCheck`.
3. Listen to the kit with Orca, following the checklist in the README of the kit.
4. Check the canvas with a mouse and a touchpad: dragging, scrolling, pinch, `Ctrl`+wheel, a slider inside
   a block (it must not move the canvas).

## Known limitations and what is not verified

- `reload` and `set_visible` restart the atlas, but the daemon restores the selected story, the matrix
  view and the values of args from the new atlas (`Session` in `atlas.rs`). The daemon lists in its answer
  whatever the new build no longer has.
- An open `DropDown` list shows up neither in a screenshot nor in `tree`; `set_state` does not call
  `Modifier.onHover`.
- `atlas-mcp` was not installed on this machine: the new tools (`press`, `set_environment`,
  `set_controls`) are verified by the daemon's tests with a fake atlas, not through MCP.
- An inspector screenshot may fail while an endless animation runs in the window ("the window painted
  nothing"); animations are off in the catalog of the kit.
- `UModal` and `UToasterHost` do not create a separate layer-shell window themselves (the README of the kit
  says how).
- `framework` and `atlas:core` are not published: another repository cannot get the libraries yet
  (postponed). The tool was not tried on a second real project.
- Closing a visible window by hand is verified only by a test with a fake atlas.
- The `HoverPopover` trigger and `ShaderCanvas` were fixed without tests of their own.

## Conventions

- Fix bugs in our own code at their cause, do not work around them.
- Do not drag heavy dependencies in (that is why KWin was rejected as a headless display).
- Everything about the atlas lives in `atlas/`.
- Answers to the user are in Ukrainian; documentation is in English. The only Ukrainian document is
  `README.uk.md`, the copy of the root `README.md`; change both together.
