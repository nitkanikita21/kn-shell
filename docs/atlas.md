# Atlas

A component catalog for `framework`: the counterpart of Storybook or `@Preview`, but with native GTK
widgets. In it you look at a component with different parameters, check the keyboard and accessibility,
compare pictures and drive all of this from Claude over MCP.

![The variant matrix of a button with the environment and args panels](images/atlas-matrix.png)

This is the short guide. Every detail and corner case is in the
[full description](storybook/README.md).

## Adding it to a module

```kotlin
// settings.gradle.kts
pluginManagement { includeBuild("atlas/plugin") }

// the root build.gradle.kts
plugins {
    id("dev.knshell.atlas") apply false
    alias(libs.plugins.ksp) apply false
}

// build.gradle.kts of a module with the linuxX64 target
plugins { id("dev.knshell.atlas") }

atlas {                                   // all of it is optional
    title = "My kit"
    categories("Showcase", "Form")        // these categories come first
    fonts("src/fonts")                    // fonts of the pictures: a folder or fonts { url(…) }
}
```

Stories live in `src/linuxX64Atlas/kotlin`, so they do not end up in the application. There is nothing
to register: every top level `val` that is not `private` and holds a group, a canvas or `controls` is
in the atlas.

## A story

```kotlin
val buttonStories = group("UButton", category = "Element") {
    docs("An action. Role button: Enter, Space and a click run onClick.")

    val label by string("Save")
    val variant by enum(UVariant.Solid)
    val color by enum(UColor.Primary)
    val loading by boolean(false)

    render { v ->
        UButton(
            v[label],
            onClick = {},
            modifier = Modifier.testTag("target"),
            color = v[color],
            variant = v[variant],
            loading = v[loading],
        )
    }

    story("Playground")
    variants("Variants", view = MatrixView.Table) { axis(color); axis(variant) }
}
```

- `string`, `boolean`, `enum`, `choice`, `int`, `float`, `color` become fields in the panel on the right.
- `variants` builds a matrix: every combination of the axes, in groups or as a table.
- `story("Name") { … }` may have content of its own instead of the group's `render`.

## Scripts: keyboard and accessibility

```kotlin
story(
    "Keyboard",
    states = listOf(InteractionState.Hover, InteractionState.Focus),
    play = Play {
        focus("save")
        press(Key.Enter)
        expect("count").text("Pressed: 1")
        press(Key.Tab)
        expect("busy").focused()
        snapshot("tabbed")
    },
) { SaveButtons() }
```

The keys are real: the virtual keyboard of the compositor presses them. `expect` checks role, name,
text, focus and ARIA states. `states` and `snapshot` produce extra pictures.

![The script of a menu, step by step](images/atlas-script.png)

The “Script” tab shows a frame of every step; “Watch live” runs it in front of you, with pause, single
stepping and a choice of speed.

## Canvases

One surface that pans and zooms, with your own blocks and entries of groups side by side.

```kotlin
val showcase = canvas("UI kit", category = "Showcase") {
    section("Buttons") {
        block("Actions", width = 480) { Actions() }
        include(buttonStories, "Variants", width = 760)
    }
}
```

![The canvas of the UI kit](images/atlas-canvas.png)

With a mouse: drag the background, scroll with the wheel, `Ctrl`+wheel to zoom. On a touchpad: two
fingers and pinch. With keys: arrows, `Ctrl` `+`/`-`, `Ctrl+0`, `Ctrl+9`.

## Environment

The atlas styles nothing by itself: what surrounds the stories and what can be changed about it is
decided by the catalog.

```kotlin
val look = controls {
    section("Theme")
    val mode by choice("Mode", listOf("Dark", "Light"), "Dark")
    val radius by int("Corner radius", 8, 0..24)

    golden("Dark") { mode set "Dark" }      // each set has reference pictures of its own
    golden("Light") { mode set "Light" }

    wrap { v, story -> MyTheme(v[mode] == "Dark", v[radius]) { story() } }
}
```

## The visual check

```bash
./gradlew :demo:shell-ui-kit:atlasGoldenRecord                        # record reference pictures
./gradlew :demo:shell-ui-kit:atlasGoldenCheck                         # compare and run the scripts
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Pstory=UButton/Keyboard
./gradlew :demo:shell-ui-kit:atlasGoldenCheck -Patlas.goldenWorkers=8
```

- Pixel by pixel comparison with no tolerance; pictures are 2× by default.
- A run happens with no screen, under `headless-compositor`, with software rendering and only the
  declared fonts.
- Reference pictures are not kept in git. After a clone run `atlasGoldenRecord` first, then change the
  looks.
- A run is split between processes: 4 by default, your own number goes in `local.properties`
  (`atlas.goldenWorkers=8`).

The window can do the same: the buttons “Check all snapshots”, “Check story”, “Check group”.

![The check screen during a run](images/atlas-check.png)

Differences are on the “Diff” tab (side by side, overlaid or flipping), and so is “Accept”.

## MCP for Claude

```bash
cargo install --path atlas/mcp                  # once per machine
claude mcp add --scope user atlas -- atlas-mcp
```

Claude opens the atlas on a private display (nothing appears on the desktop), finds stories, changes
parameters, reads the widget tree, presses keys, takes pictures and runs checks. The list of tools is
in the [full description](storybook/README.md#mcp-driving-the-atlas-from-claude).

## Limitations

- The compositor has no pointer: the inspector performs clicks, and hover and pressed are forced.
- The compositor has no layer-shell, so bars cannot be checked this way.
- `framework` and `atlas:core` are not published yet: the atlas works only inside this repository.
