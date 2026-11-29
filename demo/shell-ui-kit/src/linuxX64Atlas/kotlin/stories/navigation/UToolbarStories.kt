package stories.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.navigation.UToolbar
import dev.knshell.uikit.components.navigation.UToolbarItem
import dev.knshell.uikit.core.USize
import stories.support.SampleRow
import stories.support.Samples

/**
 * A toolbar of text commands with its own state: the three style toggles, the alignment and the
 * clipboard. The last command run is written in a label. [showLabels] writes the names beside the icons.
 */
@Composable
private fun SampleToolbar(size: USize = USize.Md, showLabels: Boolean = false) {
    var bold by remember { mutableStateOf(false) }
    var italic by remember { mutableStateOf(true) }
    var underline by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("none") }
    val items = listOf(
        listOf(
            UToolbarItem(
                id = "bold",
testTag = "bold",
                label = "Bold",
                icon = Lucide.Bold,
                onClick = { bold = !bold },
                pressed = bold,
                showLabel = showLabels,
            ),
            UToolbarItem(
                id = "italic",
testTag = "italic",
                label = "Italic",
                icon = Lucide.Italic,
                onClick = { italic = !italic },
                pressed = italic,
                showLabel = showLabels,
            ),
            UToolbarItem(
                id = "underline",
testTag = "underline",
                label = "Underline",
                icon = Lucide.Underline,
                onClick = { underline = !underline },
                pressed = underline,
                showLabel = showLabels,
            ),
        ),
        listOf(
            UToolbarItem(id = "left", testTag = "left", label = "Align left", icon = Lucide.AlignLeft, onClick = { last = "Align left" }),
            UToolbarItem(id = "center", testTag = "center", label = "Align center", icon = Lucide.AlignCenter, onClick = { last = "Align center" }),
            UToolbarItem(id = "right", testTag = "right", label = "Align right", icon = Lucide.AlignRight, onClick = { last = "Align right" }),
        ),
        listOf(
            UToolbarItem(id = "cut", testTag = "cut", label = "Cut", icon = Lucide.Scissors, onClick = { last = "Cut" }),
            UToolbarItem(id = "copy", testTag = "copy", label = "Copy", icon = Lucide.Copy, onClick = { last = "Copy" }),
            UToolbarItem(id = "paste", testTag = "paste", label = "Paste", icon = Lucide.Clipboard, onClick = { last = "Paste" }, disabled = true),
        ),
    )
    Column(spacing = 8) {
        UToolbar(
            items = items,
            accessibleLabel = "Text",
            size = size,
            modifier = Modifier.testTag("toolbar"),
        )
        Label("Last: $last", align = 0f, modifier = Modifier.testTag("result"))
    }
}

val uToolbarStories = group("UToolbar", category = "Navigation") {
    docs(
        "A row of commands in groups. A single Tab stop; Left and Right move between the commands (wrapping, " +
            "skipping disabled ones), Home and End go to the ends. Enter and Space run a command. A toggle " +
            "command is announced as pressed or not.",
    )

    val size by enum(USize.Md)
    val showLabels by boolean(false)

    render { v ->
        SampleToolbar(size = v[size], showLabels = v[showLabels])
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "bold") {
        Samples {
            SampleRow("icons only, with labels") {
                SampleToolbar(showLabels = true)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("bold")
            expect("bold").focused().state("pressed", "false")
            press(Key.Right)
            expect("italic").focused().state("pressed", "true")
            press(Key.Enter)
            expect("italic").state("pressed", "false")
            press(Key.Right)
            // The separator is not a stop: the next command is the first of the alignment group.
            press(Key.Right)
            expect("left").focused()
            press(Key.End)
            // The disabled Paste is skipped.
            expect("copy").focused()
            press(Key.Right)
            expect("bold").focused()
            press(Key.Left)
            expect("copy").focused()
            press(Key.Space)
            expect("result").text("Last: Copy")
            press(Key.Home)
            expect("bold").focused()
        },
    ) {
        SampleToolbar()
    }

    story(
        "Accessibility",
        play = Play {
            expect("toolbar").role("toolbar").name("Text")
            expect("bold").role("button").name("Bold").state("pressed", "false")
            expect("italic").state("pressed", "true")
            expect("left").role("button").name("Align left").state("pressed", null)
            expect("paste").state("disabled", "true")
        },
    ) {
        SampleToolbar()
    }

    story("Examples") {
        var saved by remember { mutableStateOf("nothing") }
        Samples {
            SampleRow("one group, commands without a toggle") {
                UToolbar(
                    items = listOf(
                        listOf(
                            UToolbarItem(id = "undo", testTag = "undo", label = "Undo", icon = Lucide.Undo2, onClick = { saved = "undo" }),
                            UToolbarItem(id = "redo", testTag = "redo", label = "Redo", icon = Lucide.Redo2, onClick = { saved = "redo" }),
                        ),
                    ),
                    accessibleLabel = "History",
                )
                Label("Last: $saved", align = 0f)
            }
        }
    }
}
