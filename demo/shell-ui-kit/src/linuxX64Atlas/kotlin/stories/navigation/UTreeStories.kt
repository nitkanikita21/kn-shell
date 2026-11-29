package stories.navigation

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
import dev.knshell.compose.width
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.navigation.UTree
import dev.knshell.uikit.components.navigation.UTreeNode
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.support.SampleRow
import stories.support.Samples

private val files = listOf(
    UTreeNode(
        value = "src",
        testTag = "node-src",
        label = "src",
        icon = Lucide.Folder,
        children = listOf(
            UTreeNode(
                value = "src/ui",
                testTag = "node-src/ui",
                label = "ui",
                icon = Lucide.Folder,
                children = listOf(
                    UTreeNode("src/ui/Button.kt", "Button.kt", testTag = "node-src/ui/Button.kt", icon = Lucide.File),
                    UTreeNode("src/ui/Tabs.kt", "Tabs.kt", testTag = "node-src/ui/Tabs.kt", icon = Lucide.File),
                ),
            ),
            UTreeNode("src/Main.kt", "Main.kt", testTag = "node-src/Main.kt", icon = Lucide.File),
        ),
    ),
    UTreeNode(
        value = "docs",
        testTag = "node-docs",
        label = "docs",
        icon = Lucide.Folder,
        children = listOf(UTreeNode("docs/README.md", "README.md", testTag = "node-docs/README.md", icon = Lucide.File)),
    ),
    UTreeNode("LICENSE", "LICENSE", testTag = "node-LICENSE", icon = Lucide.File),
)

/** A tree that keeps its own expansion and selection. The selection is shown in a label. */
@androidx.compose.runtime.Composable
private fun SampleTree(
    initialExpanded: Set<String> = emptySet(),
    initialSelected: String? = null,
    color: UColor = UColor.Primary,
) {
    var expanded by remember { mutableStateOf(initialExpanded) }
    var selected by remember { mutableStateOf(initialSelected) }
    Column(spacing = 8) {
        UTree(
            nodes = files,
            expanded = expanded,
            onExpandedChange = { expanded = it },
            selected = selected,
            onSelect = { selected = it },
            accessibleLabel = "Project files",
            modifier = Modifier.width(260).testTag("tree"),
            color = color,
        )
        Label("Selected: ${selected ?: "none"}", align = 0f, modifier = Modifier.testTag("result"))
    }
}

val uTreeStories = group("UTree", category = "Navigation") {
    docs(
        "A tree of parents and children. A single Tab stop. Up and Down move over the visible rows; " +
            "Right opens a parent or enters it, Left closes it or goes to the parent, Home and End go to " +
            "the ends. Enter and Space select, a click selects and opens a parent.",
    )

    val color by enum(UColor.Primary)

    render { v ->
        // A selected row, so that the colour shows.
        SampleTree(initialSelected = "LICENSE", color = v[color])
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "node-docs") {
        Samples {
            SampleRow("a closed parent, a selected leaf") {
                SampleTree(initialSelected = "LICENSE")
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("node-src")
            // Right on a closed parent opens it and keeps the focus there.
            press(Key.Right)
            expect("node-src").focused().expanded()
            // Right on an open parent moves to its first child.
            press(Key.Right)
            expect("node-src/ui").focused()
            press(Key.Right)
            expect("node-src/ui").expanded()
            press(Key.Right)
            expect("node-src/ui/Button.kt").focused()
            // Left on a leaf moves to its parent; on an open parent it closes it.
            press(Key.Left)
            expect("node-src/ui").focused()
            press(Key.Left)
            expect("node-src/ui").expanded(false)
            press(Key.Left)
            expect("node-src").focused()
            press(Key.Left)
            expect("node-src").expanded(false)
            press(Key.Right)
            press(Key.Down)
            expect("node-src/ui").focused()
            press(Key.End)
            expect("node-LICENSE").focused()
            press(Key.Home)
            expect("node-src").focused()
            press(Key.Enter)
            expect("result").text("Selected: src")
            press(Key.Down)
            press(Key.Space)
            expect("result").text("Selected: src/ui")
            expect("node-src/ui").selected()
        },
    ) {
        SampleTree()
    }

    story(
        "Accessibility",
        play = Play {
            expect("tree").role("tree").name("Project files")
            expect("node-src").role("treeitem").name("src").state("level", "1").expanded()
            expect("node-LICENSE").state("level", "1")
        },
    ) {
        SampleTree(initialExpanded = setOf("src"), initialSelected = "src/Main.kt")
    }

    story("Examples") {
        var selected by remember { mutableStateOf<String?>("docs") }
        Samples {
            SampleRow("selected from outside") {
                UButton("Show “docs”", onClick = { selected = "docs" }, variant = UVariant.Outline)
            }
            UTree(
                nodes = files,
                expanded = setOf("src", "docs"),
                onExpandedChange = {},
                selected = selected,
                onSelect = { selected = it },
                accessibleLabel = "Project files, all open",
            )
        }
    }
}
