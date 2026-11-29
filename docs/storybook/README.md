# Atlas: the component catalog (kn-shell)

Atlas is a working catalog for looking at and checking the components of `framework`: every story shows
a component with the current values of the controls, and a variants matrix shows every combination of
the axes at once. The counterpart of `@Preview` in Compose for Android, or of Storybook.

Mockups (design only, an imitation in CSS, not GTK, in Ukrainian): `docs/storybook/mockups/`. Research
and the decisions taken: `RESEARCH.md`. A shorter user guide: [`docs/atlas.md`](../atlas.md).

## Modules

```
framework     the GTK4 bridge, the Compose DSL, UI widgets, the inspector       ← library
atlas/core    the stories DSL, args model, runner, UI of the catalog, commands  ← depends on framework
atlas/plugin  the Gradle plugin dev.knshell.atlas: compilation and tasks        ← included build
atlas/processor  the KSP processor: catalog and main from declarations          ← Gradle module
atlas/mcp     the Rust daemon atlas-mcp (MCP)                                   ← Gradle module :atlas:mcp (cargo)
headless-compositor  a Wayland compositor with no screen                        ← Gradle module (cargo)
shell-ui-kit  compilation linuxX64Atlas: stories, canvases, controls            ← example (demo/shell-ui-kit)
```

- **`atlas:core`** (`atlas/core/`): `group`/`story`/`variants`, the arg types (`Arg`), `LiveArgs`,
  `CellArgs`, `AtlasHostService`, `resolveStory`, `parseStorySpec`, `atlasMain`, the UI of the catalog
  (`runner/ui`). Package `dev.knshell.atlas`.
- **Stories** live in the module whose components they show, in the compilation `linuxX64Atlas`; in this
  repository that is the kit (`demo/shell-ui-kit/src/linuxX64Atlas/kotlin/`). The compilation and tasks
  are added by the plugin `dev.knshell.atlas`. It depends on `:atlas:core`, so an ordinary build of the
  module contains no stories. Nobody writes the list of stories or the entry point: the build generates
  them (see "Registration").
- The runner is neither a separate module nor a Rust process: Atlas is an ordinary Kotlin/Native
  executable (`atlas`, debug), in-process. The Rust daemon `atlas/mcp` only drives that executable on
  behalf of MCP; it does not render and is not the runner.
- **`atlas/mcp`** is the daemon `atlas-mcp`: a cargo crate and the Gradle module `:atlas:mcp`. It takes
  its private display from the crate `headless-compositor` (module `:headless-compositor`). Details in
  the section "MCP" below.

## Adding the atlas to a module

The Gradle plugin `dev.knshell.atlas` (`atlas/plugin`) adds an atlas to a Kotlin Multiplatform module
with the `linuxX64` target:

```kotlin
// settings.gradle.kts
pluginManagement { includeBuild("atlas/plugin") }

// build.gradle.kts (root): a classloader shared with the Kotlin plugin
plugins { id("dev.knshell.atlas") apply false }

// build.gradle.kts of the module
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    id("dev.knshell.atlas")
}

atlas {                                  // everything here is optional
    title = "My kit"                     // the title of the window; the module name by default
    categories("Showcase", "Form")       // these categories come first, see "Registration"
    core = project(":atlas:core")        // the default when such a project exists
    fonts("src/fonts")                   // fonts, see "Fonts"
}
```

The plugin creates:

- the compilation `atlas` (code in `src/linuxX64Atlas/kotlin`), which sees the internals of `main`, so
  stories do not get into the binary of the application;
- the debug executable `atlas` and the tasks `linkAtlasDebugExecutableLinuxX64`,
  `runAtlasDebugExecutableLinuxX64`;
- the catalog and `main` from the declarations (KSP, the plugin applies it itself);
- the task `runAtlas`; `-Pstory=Group/Entry` opens a particular story;
- the task `atlasFonts`, which runs after linking and prepares the fonts.

Give the module's own linker options to all executables
(`binaries.withType<Executable>().configureEach { … }`), then the atlas gets them too.

The libraries `framework` and `atlas:core` are not published anywhere yet: outside this repository you
have to wire them in yourself (publishing is postponed).

The root `build.gradle.kts` has to declare KSP too: `alias(libs.plugins.ksp) apply false`.

### Registration

Every **top level `val` in `src/linuxX64Atlas/kotlin` that is not `private`** and whose type is a story
group, a canvas or `controls { }` gets into the atlas. There is nothing to add by hand.

- A `private val` is not shown. Lists (`listOf(…)`), properties inside an `object` and values of a
  nullable type are not taken.
- Only one non-`private` `controls` is allowed; with two the build fails and names both.
- The order in the sidebar: no category first, then the categories of `categories(…)` in the given order,
  then the rest alphabetically; inside a category by name (latin before cyrillic, Ukrainian letters in
  their alphabetical order, case ignored). Canvases stand above the groups of their category.
- Your own `main`: `atlas { entryPoint = "my.main" }`. The generated list is available as
  `dev.knshell.atlas.generated.atlasCatalog`.
- Without the module `:atlas:processor` in the build, add the processor yourself:
  `dependencies { add("kspLinuxX64Atlas", …) }`.

### Fonts

The atlas ships no fonts: the module declares them, from a folder or by link.

```kotlin
atlas {
    fonts("src/fonts")                       // folders relative to the module, several allowed
    fonts {
        url("https://example.org/Sans-Regular.ttf")
        url("https://example.org/Mono.tar.xz") {
            sha256 = "…"                     // optional
            include("*-Regular.ttf", "*-Bold.ttf")
        }
    }
}
```

| Declared | The atlas window | A golden run |
|---|---|---|
| nothing | system fonts | system fonts: reference pictures may differ between machines |
| anything | system and declared ones; declared ones win | **declared ones only** |

- By link you can take `.ttf`, `.otf`, `.ttc` and the archives `.zip` and `.tar*` (`tar.xz` too; the
  system utility `tar` is needed). `include` picks files of an archive by name (`*`, `?`).
- Downloads are kept in `<Gradle user home>/caches/kn-atlas-fonts`, survive `clean` and are not
  downloaded again while the link stays the same.
- Without `sha256` the build warns and prints the sum you can write in. With a sum, a different file
  behind the same link is rejected.
- If a font cannot be obtained (no network, `--offline` with an empty cache, a wrong sum), the atlas
  starts with what there is, while golden tasks and checks from the window refuse and explain why.
- So that a declared family wins over a newer system copy in the window, the plugin hides the system
  files of the same families (`fc-scan` and `fc-list` are needed). The window gets this however it is
  started: from Gradle, from `atlas-mcp` or as the executable directly.

## DSL

A story is described in a group. Arguments are declared as delegated properties; their values reach
render as `v[arg]`.

```kotlin
package atlas

import dev.knshell.atlas.dsl.group
import dev.knshell.compose.Button
import dev.knshell.compose.Color
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.background
import dev.knshell.compose.padding
import dev.knshell.compose.radius

enum class ButtonSize(val scale: Double) { Small(0.3), Medium(0.6), Large(1.0) }

val buttonStories = group("Button") {
    val text by string("Save")                 // Arg.Text
    val enabled by boolean(true)               // Arg.Flag
    val size by enum(ButtonSize.Medium)        // Arg.Choice<ButtonSize>
    val tone by choice(listOf("ok", "warn"), "ok")   // Arg.Choice<String>
    val radius by int(16, 0..32)               // Arg.IntNum, a Slider control
    val alpha by float(1f, 0f..1f)             // Arg.FloatNum, a Slider control

    // the default render of every story and variants of the group
    render { v ->
        Button(
            modifier = Modifier
                .background(if (v[enabled]) Color.hex(0x00FF00) else Color.hex(0xFF0000))
                .padding((32 * v[size].scale).toInt(), (16 * v[size].scale).toInt())
                .radius(v[radius]),
            onClick = {},
        ) {
            Label(text = "${v[text]} ${v[tone]}")
        }
    }

    story("Primary")                           // uses the group's render
    story("Icon") { v -> /* a render of its own */ }

    variants("Size X State") {                 // a matrix
        axis(size)                             // Arg.Choice: all options
        axis(enabled)                          // Arg.Flag: true, false
        exclude { it[size] == ButtonSize.Large && !it[enabled] }
    }
}
```

The methods of `GroupBuilder`:

| Method | Arg type | Note |
| --- | --- | --- |
| `string(default)` | `Arg.Text` | text in an `Entry` control |
| `boolean(default)` | `Arg.Flag` | `Switch` |
| `choice(options, default)` | `Arg.Choice<E>` | `DropDown` |
| `enum(default)` | `Arg.Choice<E>` | the same, the options are all values of the enum |
| `int(default, range: IntRange)` | `Arg.IntNum` | `Slider` with a range |
| `float(default, range: ClosedFloatingPointRange<Float>)` | `Arg.FloatNum` | `Slider` with a range |
| `color(default, swatches)` | `Arg.Paint` | swatches and a `#RRGGBB` field |
| `section(title, docs?)` | — | a heading over the controls that follow |
| `docs("…")` | — | a paragraph of explanation where it is declared; before the first control and heading it describes the component |
| `render { v -> }` | — | the default render of the group |
| `story(name, states?, stateTarget?, play?) { v -> }` | — | one story; the block is optional when the group has a render |
| `variants(name, render?, view?, states?, stateTarget?, play?) { … }` | — | a matrix; `view` is the view it opens with |

Every arg method also takes a title for the panel as its first argument and a `hint` shown under the
control: `val radius by int("Corner radius", 8, 0..24, hint = "0 gives square corners")`. Without a
title the panel shows the name of the property. In `string` a hint is possible only together with a
title.

`group(title, category = "Form")` puts the group under a category heading in the sidebar. Categories go in
the order of first mention; the name of a story stays `Group/Entry`.

### States and scripts

`states` and `play` are performed only by a golden run (see "The visual check").

```kotlin
story(
    "Keyboard",
    states = listOf(InteractionState.Hover, InteractionState.Focus),  // frames with a forced state
    play = Play {
        focus("target")
        press(Key.Down)
        expect("menu").role("menu").focused()
        snapshot("open")
        press(Key.Escape)
        expectAbsent("menu")
        expect("target").focused()
    },
)
```

- Targets are `testTag`s. States are put on the widget tagged `target` (or `stateTarget`).
- Actions: `focus`, `click`, `hover`, `setText`, `press(Key, shift, ctrl, alt, meta)`, `type(text)`,
  `settle()`, `snapshot(name, target?)` (without `target` a frame of the stage, with it a frame of one
  widget, including one in a popover). Every action waits for the UI to settle.
- Checks: `expect(tag)` with `role`, `name`, `description`, `text`, `focused`, `enabled`, `selected`,
  `expanded`, `checked("true" | "false" | "mixed")`, `state(name, value)`; `expectAbsent(tag)`.
- `press` and `type` are real key presses through the keyboard of `headless-compositor`.

### Canvases

A canvas is one large surface with blocks side by side: examples, whole screens, mockups and entries of
groups. It stands in the tree of the atlas as an item of its own, above the groups of its category. The
blocks are alive: you can interact with them. Golden runs know nothing about canvases.

```kotlin
val showcase = canvas("UI kit", category = "Showcase") {        // rowWidth = 1200
    section("Buttons") {
        block("Actions", width = 480) { Actions() }              // content of its own
        include(uButtonStories, "Variants", width = 760)         // a story or matrix of a group
    }
    section("Screens") {
        block("Bar and notifications", width = 640) { ShellScreen() }
    }
}
```

- Blocks go in the order of declaration from left to right while they fit into `rowWidth`, then a new row
  begins. Every section starts a new row. Blocks outside sections are allowed too.
- The `width` of a block is 360 by default. The content wraps within it; a matrix with two axes takes as
  much as its cells need.
- `include` shows an entry with the default args of the group; the "open" button in the header leads to it.
- Block titles are unique within a canvas, canvas titles within the catalog.
- Every block is wrapped in the environment of the catalog and has a layer of its own for dialogs and
  toasts.

### Environment and controls

The catalog itself decides what surrounds the stories and what can be changed about it; the atlas styles
nothing. Controls are described with the same methods as args:

```kotlin
val look = controls {
    section("Theme")
    val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
    val accent by color("Accent", Color.hex(0x3584E4), swatches = accents)

    section("Form", "Applies to all components.")
    val radius by int("Corner radius", 8, 0..24, hint = "0 gives square corners")

    golden("Dark") { mode set "Dark" }
    golden("Light") { mode set "Light" }

    wrap { v, story ->
        MyTheme(v[mode], v[accent], v[radius]) { story() }
    }
}
```

- The values are the same for the whole atlas: stories, matrices and canvases. Changing a control does not
  reset the state of a story. Only `wrap` reads the values.
- `golden(name)` is a set of values on top of the defaults. Reference pictures are taken for every set:
  `Dark/Group/Entry.png`, `Light/Group/Entry.png`; values from the panel do not get into them. Without any
  set, pictures are taken once with the default values, with no set folder.
- `wrap` is required. A kit with a single theme simply declares no mode switch.

Inside `variants { }`:

- `axis(arg: Arg.Choice<E>)`: all options; `axis(arg: Arg.Flag)`: `true`/`false`;
  `axis(arg, values: List<T>)`: an explicit list of values.
- `exclude { snapshot -> Boolean }` throws combinations out. The predicate receives an `ArgSnapshot`.

The order of combinations: the first axis changes slowest.

Errors (thrown no later than the end of `group { }`):

- `IllegalStateException`: a duplicate arg name; a duplicate story or variants name in a group (case
  ignored); an axis that is not among the args of the group; a story or variants without a render (neither
  its own nor the group's).
- `IllegalArgumentException`: a default outside `range`; more than 500 combinations in a matrix.

## UI

- **Sidebar**: the "Check all snapshots" button on top, the search under it (with an icon next to it that
  collapses or expands all groups) and the tree: categories; in a category canvases first, then groups; in
  a group stories first, then variant matrices, in the order of declaration.
- **Search** looks through the names of categories, canvases, groups and stories, ignoring case; several
  words all have to match (`button key`). Collapsed groups expand while searching.
- **The bar over the preview**: the tabs "Preview", "Script", "Diff"; "Check story" and "Check group";
  buttons that hide the sidebar and the right panel. On the Preview tab there is a second row: the width
  (320, 640, free), "Measure" and "GTK Inspector" (the built-in inspector of GTK: widgets and CSS).
- **Right panel**: "Environment" on top: buttons of the sets (the one the values match is highlighted),
  the controls and "reset"; under it the args of the open story. A canvas has only "Environment".
- **Measuring**: point at a widget of a story to get a frame and a card with its type, `testTag`, size,
  position in the story, role and name. While the mode is on, clicks do not reach the story.
- **Canvas**: drag the background with the mouse, the wheel scrolls (`Shift` sideways), `Ctrl`+wheel
  changes the scale around the cursor (10–400 %). On a touchpad two fingers move the canvas (after a flick
  it keeps rolling a little), a pinch changes the scale. A scroll moves the canvas even over a slider; only
  a scrollable area that has somewhere to go keeps it. In the bar: the background (dots, paper, plain),
  "−", the current scale (returns to 100 %), "+", "fit all". The position is remembered for every canvas
  until the atlas closes.
- **Memory**: the open story or canvas, the environment values, matrix views, collapsed groups, hidden
  panels and the width come back on the next start (`$XDG_STATE_HOME/kn-atlas/`, by default
  `~/.local/state`). Values of args are not saved; an atlas started with `--inspect` reads and writes
  nothing.

### Keys

Shortcuts go by the physical key, so they work in any layout.

| Keys | Action |
|---|---|
| `Ctrl+K`, `/` | focus the search (`/` only outside a text field) |
| `↑` `↓`, `Enter` | in the search: walk the results and open one |
| `Escape` | in the search: clear; a second time leave the field |
| `Ctrl+Enter` | check the open story |
| `M`, `Escape` | switch measuring on or off (outside a text field) |
| `Ctrl+B`, `Ctrl+J` | hide or show the sidebar, the right panel |
| `↑` `↓` `←` `→` | on a canvas: move the view |
| `Ctrl` `+` / `-`, `Ctrl+0`, `Ctrl+9` | on a canvas: closer, farther, 100 %, fit all |
| `←` `→`, `Home`, `End`, `Space` | on the "Script" tab: step back and forward, start, end, play |

- **Preview**: the story in the middle.
- **Matrix**, for `variants`; a view switch on top. Every cell is a render with its combination.
  - `MatrixView.Compose` (default): collapsible groups by the first axis, a title over every preview.
  - `MatrixView.Table`: the first axis is rows, the second columns; only for exactly two axes, otherwise an
    `IllegalArgumentException` while the story is described. A combination removed by `exclude` leaves "—".
  - The default view is set in the story: `variants("Variant X Size", view = MatrixView.Table) { … }`. The
    choice and the collapsed groups are remembered for every matrix until the atlas closes.
  - A mark in the corner of the matrix icon in the sidebar shows the current view.
- **The args panel** on the right has a control for every arg: an `Entry` for text, a `Switch` for a flag,
  a `DropDown` for a choice, a `Slider` with the value for int/float. In a matrix the panel shows only the
  args that are not axes: they act on all cells, the axes are set by the combination itself.
- **Reset** in the panel returns all args of the story to their defaults.
- **Values are remembered per story** until the atlas closes: switching between stories does not reset
  the controls. The values live in `LiveArgs`, which `AtlasHostService` caches per story.
- On start the first story opens; an empty catalog shows an empty state.

### Isolation of the preview

The styles of the atlas do not reach a story: each is rendered in a `StyleReset` container (`framework`),
which resets the inherited colour and font to the state of an empty window. The golden run uses the same
container. Rules that name descendants explicitly (`labelStyle`) are not inheritance, so the atlas does
not put them on ancestors of the preview.

## Running

```bash
./gradlew :demo:shell-ui-kit:runAtlas
```

Choosing a story at start:

```bash
# through Gradle
./gradlew :demo:shell-ui-kit:runAtlas -Pstory="UButton/Keyboard"
# or the same through an environment variable
KN_ATLAS_STORY="UButton/Keyboard" ./gradlew :demo:shell-ui-kit:runAtlas
# the binary
demo/shell-ui-kit/build/bin/linuxX64/atlasDebugExecutable/atlas.kexe --story "UButton/Variants"
# or an environment variable
KN_ATLAS_STORY="UButton/Keyboard" demo/shell-ui-kit/build/bin/linuxX64/atlasDebugExecutable/atlas.kexe
```

- `--story Group/Entry` or `--story=Group/Entry` takes priority over `KN_ATLAS_STORY`.
- `Group/Entry` is case insensitive and split at the first `/`.
- An unknown name gives a warning with the list of available stories, and the first story opens.

### The inspector: `--inspect`

```bash
atlas.kexe --inspect=/run/user/1000/atlas.sock
# or an environment variable
KN_ATLAS_INSPECT=/run/user/1000/atlas.sock atlas.kexe
```

- The server starts **only** with `--inspect=<path>` (or `--inspect <path>`) or `KN_ATLAS_INSPECT`.
  Without them there is no socket, and an ordinary start of the atlas is unchanged.
- The socket is a unix socket with mode `0600`, handled in the GTK main loop (the inspector touches the
  widgets directly, with no threads).
- The protocol is one JSON object per line, one answer per line in the same order:

```
→ {"id":1,"method":"tools/list"}
← {"id":1,"result":{"tools":[{"name","description","inputSchema"}]}}
→ {"id":2,"method":"tools/call","params":{"name":"screenshot","arguments":{"target":"preview"}}}
← {"id":2,"result":{"content":[{"type":"image","data":"<base64>","mimeType":"image/png"}],"isError":false}}
← {"id":3,"error":{"message":"..."}}        # an unknown method
```

  The shape of `result` repeats MCP, so the daemon passes it on unchanged. An error of a tool (an unknown
  tool, a bad argument, an ambiguous `target`) comes back as a `result` with `isError:true`, not as
  `error`.

## The visual check (golden)

Every story and every combination of a matrix is rendered without a screen and compared with the saved
picture (the reference) pixel by pixel, with no tolerance.

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenRecord      # take or update the reference pictures
./gradlew :demo:shell-ui-kit:atlasGoldenCheck       # compare; exit ≠ 0 if anything differs
```

| Property | Effect |
|---|---|
| `-Pstory=Group/Entry` | one story only (or the cell `Group/Entry/caption`) |
| `-Pgoldens=<folder>` | another folder of reference pictures; by default `<module>/atlas-goldens` or `atlas { goldenDir = … }` |

**What is captured.** The story only, on a constant background, with default args. The first frame is the
initial state; then one frame per state of `states` (`Entry@hover.png`) and per `snapshot` of the script
(`Entry@open.png`). Values from the panel do not get into a reference picture. A frame is cropped to the
story, so the content of an open popover is not part of the stage frame: it is captured with
`snapshot(name, target)`. An endless animation never gives two equal frames and is an error.

**A failed script** (`▷` in the atlas window, `Entry@play` in the report) means a check of `play` did not
pass; the message names the step. Such a check fails, and a record writes nothing.

**The result.** `Button/Toolbar.png`, `Button/Variant X Size/Primary · Small.png`, with
`environment.txt` beside them. Differences are collected in `<module>/build/atlas-golden/`:
`*.expected.png`, `*.actual.png`, `*.diff.png` and `report.json`.

- A check fails if a picture changed, a reference is missing, a story crashed or a reference matches no
  story. Extra references are only named, not removed.
- A record is written only if all stories rendered, and rewrites only the changed PNGs.
- If a story breaks the composition, the run ends on it: nothing further is rendered.

### The environment of the reference pictures

**Parallelism.** A run is split between several processes, each under a compositor of its own; the main
process only gathers their results into one report, so the window and Gradle see an ordinary run. The
default is 4 processes (half the threads on a machine with fewer than eight). Say how many your machine
should use, the first of these winning:

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Patlas.goldenWorkers=8   # once
echo 'atlas.goldenWorkers=8' >> local.properties                          # on this machine, not in git
```

The same for a module: `atlas { goldenWorkers = 4 }`. Measured on 804 pictures (12 threads): 1 process
≈ 7.5 min, 4 ≈ 2 min and ~400 MB of memory, 8 ≈ 1 min and ~640 MB. A run is not split into fewer than 8
cases per process; watching live always uses one. The window takes the number from the last build of the
atlas.

A run always happens under `headless-compositor` with software rendering (`GSK_RENDERER=cairo`, the
graphics card takes no part), the output scale `goldenScale` (`HEADLESS_COMPOSITOR_SCALE`, 2 by default)
and without the settings of the desktop. `environment.txt` keeps the scale when it is greater than 1. The
list of variables is in `atlas/plugin/.../AtlasGolden.kt`; the plugin writes it next to the executable
(`atlas-golden.properties`).

The fonts of a run are those declared in `atlas { fonts … }` (see "Fonts"). **All fonts the stories use
have to be among them**: whatever is missing gets drawn by another declared font in the reference picture
and by a system font in the window. The kit downloads Adwaita Sans and JetBrains Mono Nerd Font from their
releases (`demo/shell-ui-kit/build.gradle.kts`).

The reference pictures of the kit are in `demo/shell-ui-kit/atlas-goldens/`, **not in git**
(`.gitignore`): every machine records its own. So after a clone and before changing the looks run
`atlasGoldenRecord` first and only then `atlasGoldenCheck`: without recorded references everything is `+`
(new).

`environment.txt` keeps the versions of GTK, Pango and cairo, the renderer and a fingerprint of the fonts.
If they differ, the run says so in its first line, recording a single story is refused, and in the UI only
"Accept all" is possible.

### In the atlas window

- **Starting.** Before a full check the atlas asks, naming the number of pictures and the time of the
  previous full run (`Enter` to start, `Escape` to cancel). A check of a story or group starts at once.
- **The check screen** takes the main part of the window for any check started from the window: a bar, a
  counter and the time left, the picture just taken with its name, and while a script runs, its steps and
  the story as it goes. Below, the differences with thumbnails; a click opens the "Diff" of the story (for
  a failed script, "Script"). After the end it shows the summary of what was checked, and "Close" returns
  to the story. You can look at other things: the sidebar keeps a line with a bar that leads back. A check
  through MCP does not switch the window.
- The tree marks the story the run is on, and during a full check the marks of differences appear as it
  goes.
- **"Stop"** interrupts a run. What was checked goes into the report instead of the previous results, the
  rest stays from last time (from another build it is stale and cannot be accepted). The report says how
  much was checked.

A check runs as a separate process (the window does not take pictures itself: it has another renderer). It
can be started for the whole catalog (the button in the sidebar) or for one group or story (the buttons
over the preview, `Ctrl+Enter`). A partial check takes seconds and its results add to the previous report;
results of a previous build stay visible but cannot be accepted.

Changed stories are marked `●`, new ones `+`, with an error `✕`, with a failed script `▷`; there is a
"changed only" filter. The "Diff" tab shows the reference, the new picture and the difference (modes "Side
by side", "Diff", "Flip"), and "Accept" copies the picture already taken into the references.

The window has two different actions. **"Check"** (the sidebar and the bar over the preview) compares
pictures with the references. **"Watch live"** (only on the "Script" tab) shows one script being
performed.

The "Script" tab is a player of `play` from the last run. On the left the list of steps: the initial state
and a step per action. In the middle the story as it was at the end of the step, open popovers included; a
dashed outline marks the widget of the step (the widget of the action or the focused one; in a failed step
the one whose check did not pass is red). Under the frame the checks of that step, at the bottom a
timeline with ⏮ ▶ ⏭. The buttons "1×", "2×", "4×" enlarge the frame; if the step has a `snapshot`, it can
be shown instead of the frame. The player opens on the failed step. For a matrix with a script you pick a
combination on top.

**"Watch live: Dark"** performs the script of the open story (in a matrix, of the chosen combination) in
the golden set named on the button and shows it as it goes: after every action the run waits (0.7 s by
default). There are "Pause", "Next step", the speeds 0.5×, 1×, 2× and "Stop". Values of the "Environment"
panel are not applied; the result goes into the report instead of the previous one for that combination
only. A script is not performed right in the window: only `headless-compositor` can press keys.

**Sharpness.** Pictures are taken twice as detailed as the story (`atlas { goldenScale = 2 }`, the
default) and shown at its size: the picture is resampled once to exactly the pixels of your screen and
placed onto them, whatever the scale. `goldenScale = 1` is quicker, but on a scaled screen its text is
soft. Pictures of different scales are not comparable: after a change record them again.

The frames of steps are in `<output>/steps/`. They are for viewing only: they are not compared with
references, and a frame that could not be taken does not fail the check.

## Tests

```bash
./gradlew :atlas:core:linuxX64Test
./gradlew :atlas:core:linuxX64GraphicsTest                # golden runs in a real window
./gradlew :framework:linuxX64Test
./gradlew :atlas:mcp:check :headless-compositor:check     # cargo test of both crates
cargo clippy --manifest-path atlas/mcp/Cargo.toml
```

`GoldenRunnerGraphicsTest` checks states, keys, popovers, `play` and the frames of steps;
`CanvasWindowGraphicsTest`, `ScriptPlayerGraphicsTest` and `CheckWindowGraphicsTest` check the canvas, the
player, the check screen and a live run in the window. The other tests of `atlas:core` cover logic without
a GTK window: building groups and matrices (`GroupBuilderTest`), `LiveArgs` (`LiveArgsTest`),
`AtlasHostService` (args kept per story), `resolveStory` and `parseStorySpec` (`StorySelectionTest`).

`cargo test` of `atlas/mcp` checks the daemon on a fake atlas (`examples/fake_atlas.rs`): proxying
`tools/call`, errors, the timeout, rebuilding, staleness of the binary, stopping and a name clash. Run it
through `cargo test`, because the test finds the example in the build directory. The compositor can be
started on its own:
`cargo run --manifest-path headless-compositor/Cargo.toml -- <socket-name>`.

## MCP: driving the atlas from Claude

`atlas/mcp` is the daemon `atlas-mcp` (Rust, the official SDK `rmcp`, stdio transport). It gives Claude
tools to open a story invisibly, change args, take a screenshot, read the widget tree and perform an
action (click, text, switch, slider, dropdown, forced hover/pressed/focus). By default the atlas window
does not appear on the desktop and does not take focus.

### Architecture

```
Claude ──MCP/stdio──> atlas-mcp (Rust) ──JSON lines / unix socket──> atlas.kexe --inspect=<socket>
                        │                                              │
                        ├─ finding the atlas, reload / status          └─ framework: tree, actions, PNG
                        └─ a private headless Wayland compositor
                           (headless-compositor/)
```

- The daemon itself **knows nothing about components**. The tools of the atlas are described in the atlas
  (`tools/list`), the daemon proxies them; its own tools are `list_atlases`, `use_atlas`, `set_visible`,
  `reload`, `status`, `logs`, `stop`.
- The atlas starts with `WAYLAND_DISPLAY=atlas-mcp-<pid>` and `GDK_BACKEND=wayland`. So it renders into the
  daemon's private socket, not onto your Hyprland display.

### Why a private headless compositor

- **Invisibility.** The atlas connects only to the private `WAYLAND_DISPLAY` socket, so there is no window
  on your desktop and focus does not change. That `hyprctl clients` does not see it is checked by an end to
  end test, not by the code.
- **No system dependencies.** No KWin, weston, cage, broadway, browser or sudo. The compositor is a small
  piece of Rust in `headless-compositor/src/lib.rs` with no rendering: it provides the handshake,
  `configure` and the stream of `wl_callback.done`, without which GTK 4 stops recomposing.
- **A keyboard without a mouse.** The compositor provides a virtual keyboard
  (`HEADLESS_COMPOSITOR_KEYS`), there is no mouse. Clicks and other actions are performed by the inspector
  (`dev.knshell.inspect.Inspector`): it emits the same GTK signals as the user, so `Modifier.onClick`,
  `onValueChange` and `onCheckedChange` fire.
- Screenshots are drawn by the client itself (the GTK renderer of the atlas), the compositor draws nothing.

### Installing and connecting

Once per machine:

```bash
cargo install --path atlas/mcp                       # → ~/.cargo/bin/atlas-mcp
claude mcp add --scope user atlas -- atlas-mcp       # for all projects
```

After changes in `atlas/mcp` or `headless-compositor` repeat `cargo install` (so does
`./gradlew :atlas:mcp:cargoInstall`). The tool knows nothing about a particular project, so a repository
has neither a config nor a `.mcp.json` for it.

### How the tool finds an atlas

- **Root**: the closest directory from the working one upwards that has `settings.gradle(.kts)`; or
  `--root`.
- **Atlases**: the daemon runs the Gradle of the project with its own init script (`-I`, built into the
  binary), which lists the modules with the plugin `dev.knshell.atlas` and the task
  `runAtlas…ExecutableLinux…` and returns the link task, the path of the executable, the working directory
  and the source folders of the Kotlin modules. An `atlas` executable declared by hand without the plugin
  is not counted.
- **Cache**: the answer is kept in `$XDG_CACHE_HOME/atlas-mcp/` until some build script changes.
- **Projects without an atlas**: if no build file mentions `dev.knshell.atlas`, Gradle is not run at
  start; only the daemon's own tools are available (`list_atlases` forces asking Gradle).
- **Several atlases**: pick a module with `use_atlas`.

### The daemon's tools

| Tool | Arguments | What it does |
| --- | --- | --- |
| `set_visible` | `visible` | Shows the atlas window on the desktop or hides it again (hidden by default). The atlas restarts, and story, matrix view and args are restored in the new one. A closed window brings back the invisible mode. |
| `list_atlases` | — | Asks Gradle again and lists the modules with an atlas; the active one is marked `*`. |
| `use_atlas` | `module` (a Gradle path, e.g. `:app`) | Switches to the atlas of another module. |
| `reload` | — | The link task of the active atlas, then a restart. Story, matrix view and values of args are restored in the new atlas. On a compile error the answer contains the `e:` lines and the old atlas keeps running. After success `tools/list_changed` arrives. |
| `status` | — | Project root, found atlases, module, pid, paths, the last start error and a staleness warning. |
| `logs` | `lines?` (a whole number ≥ 1, 50 by default) | The last lines of the atlas's stdout and stderr. |
| `stop` | — | Stops the atlas; the next call starts it again. |

If the atlas has a tool with the same name as one of the daemon's, the daemon hides it (a log line in
stderr).

### Visible mode

The atlas is invisible by default. `set_visible {visible: true}` restarts it in an ordinary window of the
current graphical session, so that a person sees what Claude is driving. Remember:

- the window takes focus, and your key presses and clicks change the same state as the tools;
- if you close the window, the next call starts the atlas invisible and says so;
- screenshots work also when the window is on a hidden workspace (checked on Hyprland 0.57).

### The tools of the atlas

The atlas builds the list and the daemon serves it; names and arguments:

| Tool | Arguments | Note |
| --- | --- | --- |
| `list_stories` | — | All stories in the form `Group/Entry`. |
| `select_story` | `story: "Group/Entry"` | Opens a story; args are cached per story. |
| `get_args` | — | The current values of the story's args. |
| `set_args` | `values: {name: value}` | All or nothing: type, enum by name and range are checked before applying. |
| `reset_args` | — | Returns the story's args to their defaults. |
| `set_view` | `view`: `compose` \| `table` | The view of the selected matrix; `list_stories` shows the current and available ones. |
| `search_stories` | `query` | Stories whose category, group or name contain all words. |
| `check_story` | `story?` or `group?` | Golden and `play` for a story or group (without arguments, the selected one); answers when done, or after 45 s with `running: true`. |
| `check_status` | — | The result of the last check; waits up to 45 s while it runs. |
| `set_width` | `width`: 320, 640 or 0 | The width of the preview. |
| `get_controls` | — | The environment controls, their values, the golden sets and the active set. |
| `set_controls` | `values: {name: value}` | All or nothing; a colour as `#RRGGBB`. |
| `reset_controls` | — | Returns the environment controls to their defaults. |
| `set_environment` | `name` | Sets the controls after the golden set of that name. |
| `focus` | `target` | Keyboard focus on a widget or its first focusable child. |
| `press` | `key`, `shift?`, `ctrl?`, `alt?`, `meta?` | A key press; only in an invisible atlas. |
| `type` | `text` | Typing (letters, digits, space, `- . , /`) into the focused widget; only in an invisible atlas. |
| `tree` | `target?`, `depth?` | The widget tree (id, type, testTag, bounds, CSS classes, text, role, name, ARIA states, focus) from the root or from `target`. |
| `screenshot` | `target?` | A PNG of the window or of a node's rectangle (with the background of its neighbours); without `target`, the root of the composition. |
| `click` | `target` | A button or `Modifier.onClick`. |
| `set_text` | `target`, `text` | `Entry` or `TextArea`; calls `onValueChange`. |
| `set_checked` | `target`, `checked` | `Switch`; calls `onCheckedChange`. |
| `set_value` | `target`, `value` | `Slider`; a value outside the range is rejected. |
| `select` | `target`, `index` | `DropDown`; an index outside the options is rejected. |
| `set_state` | `target`, `state: "hover" \| "pressed" \| "focus"`, `on` | A forced GTK state; see the limitations. |

Actions that change the UI wait for the atlas to settle (recomposition and layout) before answering; so do
`screenshot` and `tree`.

### Targets (`target`)

- **A number** is the id of a node from `tree`.
- **A string** is a testTag, set by `Modifier.testTag("name")` (see `docs/framework-api.md`). If the tag is
  missing or several nodes carry it, the answer is `isError` with an explanation: use the id.

The built-in testTags of the atlas:

| testTag | What it is |
| --- | --- |
| `sidebar` | The sidebar of the catalog |
| `story:<Group>/<Entry>` | The sidebar item of a particular story |
| `preview` | The preview of the current story |
| `cell:<caption>` | The matrix cell with that caption |
| `args-panel` | The args panel |
| `arg:<name>` | The control of a particular arg |
| `reset` | The Reset button |
| `view:compose`, `view:table` | The buttons of the matrix view switch |
| `group:<value>` | The heading of a group in the Compose view |

### Starting and staleness

- **Autostart.** The atlas starts when Claude Code asks for the list of tools (while connecting) or on the
  first tool call. The daemon does not build the binary itself: if there is none yet, call `reload`. The
  atlas counts as ready when the socket answers `tools/list`; it has 20 s for that. If the process died
  before, the answer contains the tail of the log.
- **Death of the atlas.** The next call starts it again (a message in the daemon's stderr).
- **Timeout.** One request lasts no longer than 60 s. If the atlas hangs it is killed, and the next call
  starts a new one.
- **Staleness.** If a file in the `src` of some module or a build script is newer than max(mtime of the
  binary, start of the last `reload`), the warning `call reload to rebuild` is added to the atlas's answer.
  It is in `status` too.
- **Exit.** On EOF of stdin, SIGTERM or SIGINT the daemon kills the atlas, stops the compositor and removes
  the socket and the log. The atlas gets `PR_SET_PDEATHSIG` from the daemon, so it does not stay hanging if
  the daemon crashed.

### Limitations

- **Popups and popovers are separate surfaces.** The content of `Popup` and `HoverPopover` is in `tree`,
  and a screenshot of its node draws the popover's surface itself; it is not part of the window screenshot.
  An open `DropDown` list is an internal widget of GTK, its options are visible only in the field
  `options`.
- **`set_state` does not call `Modifier.onHover`.** It only sets GTK state flags. Hover callbacks come from
  the GTK motion controller, which it does not touch.
- **No CSS transitions.** Under the inspector GTK transitions are off, so that a picture shows the final
  state (the caret of a text field does not blink either); Compose animations are not affected.
- **GPU.** The compositor announces `linux-dmabuf` and the first render node (`/dev/dri/renderD128+`), so
  GTK renders on the GPU the same way as on the desktop (checked: `GskVulkanRenderer` on NVIDIA). Without a
  render node the client falls back to software rendering through `wl_shm`. Other drivers and machines with
  several GPUs were not checked; neither were shaders.
- **No mouse.** A keyboard exists only in an invisible atlas (`press`, `type`); hover and pressed are
  forced (`set_state`).
- **MCP screenshots are not compared:** they are for looking. Pixels are compared by `check_story` (section
  "The visual check"). There is no container and no CI for it.

## Postponed

These are decisions for later stages; they are not in the code.

- **A Rust runner and KN libraries.** The idea: `shell-kn` / `atlas-kn` as KN libraries with `@CName`, a
  thin Rust runner with a CLI, watching and relinking. Why postponed: the current Kotlin/Native executable
  is enough; hot reload = restarting the process, and that suffices.
- **A Kotlin snippet** under the controls, updated along with the values.
- **Grouping of variants** (as in `mockups/overview.html`).
- **KSP** for generating args.
- **Node tests** based on stories (a dump of the GTK tree for every combination).

Kept from the design: Atlas is isolated from the UI kit and its themes, stories do not pull in the
services of the consumer, and `core` does not import `services/`.

## Limitations

- **No reflection** in Kotlin/Native: args are declared by hand in the DSL.
- **Drift of controls:** `int`/`float`/`enum` may drift apart from the signature of a component. The
  compiler catches most mismatches, because a story calls the component directly.
- **Components have to expose parameters** (`enabled`, `size`, `radius`), otherwise there is nothing to
  control. For example, `Button(text, modifier, onClick)` has no `enabled`/`size`, so stories style it
  through `Modifier`.
- **Hot reload = restarting the process.** A code change requires linking Kotlin/Native again.
