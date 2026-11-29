package stories.element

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
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCellAlign
import dev.knshell.uikit.components.element.UColumn
import dev.knshell.uikit.components.element.UTable
import dev.knshell.uikit.core.UVariant
import stories.support.SampleRow
import stories.support.Samples

private data class Pkg(val id: String, val name: String, val version: String, val size: Int)

private val packages = listOf(
    Pkg("core", "core", "1.4.0", 212),
    Pkg("ui", "ui-kit", "0.9.2", 548),
    Pkg("net", "net", "2.0.1", 96),
)

private val columns = listOf(
    UColumn<Pkg>("Name", 160) { it.name },
    UColumn<Pkg>("Version", 110) { it.version },
    UColumn<Pkg>("Size", 90, align = UCellAlign.End) { "${it.size} KB" },
)

/** A table that keeps its own selection, starting at [initial]. The selection is shown in a label. */
@Composable
private fun SampleTable(selectable: Boolean = true, initial: String = "core") {
    var selected by remember { mutableStateOf(initial) }
    val choose: (Pkg) -> Unit = { selected = it.id }
    Column(spacing = 8) {
        UTable(
            columns = columns,
            rows = packages,
            key = { it.id },
            accessibleLabel = "Packages",
            modifier = Modifier.testTag("table"),
            selected = selected,
            onSelect = if (selectable) choose else null,
            rowTag = { "row-${it.id}" },
        )
        Label("Selected: $selected", align = 0f, modifier = Modifier.testTag("result"))
    }
}

val uTableStories = group("UTable", category = "Element") {
    docs(
        "Rows of data under a header of titles. Selectable rows are a single Tab stop: Up and Down move " +
            "between them, Home and End go to the ends, Enter, Space and a click select. Without onSelect " +
            "the table takes no focus.",
    )

    val selectable by boolean(true)

    render { v ->
        SampleTable(selectable = v[selectable])
    }

    story("Playground")

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "row-ui") {
        Samples {
            SampleRow("the second row selected; hover and focus are forced on it") {
                SampleTable(initial = "ui")
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("row-core")
            press(Key.Down)
            expect("row-ui").focused()
            press(Key.Down)
            expect("row-net").focused()
            // The ends do not wrap: Down on the last row stays there.
            press(Key.Down)
            expect("row-net").focused()
            press(Key.Home)
            expect("row-core").focused()
            press(Key.End)
            expect("row-net").focused()
            press(Key.Enter)
            expect("result").text("Selected: net")
            expect("row-net").selected()
            press(Key.Up)
            expect("row-ui").focused().selected(false)
            press(Key.Space)
            expect("result").text("Selected: ui")
            expect("row-ui").selected()
            expect("row-net").selected(false)
        },
    ) {
        SampleTable()
    }

    story(
        "Accessibility",
        play = Play {
            expect("table").role("grid").name("Packages")
            expect("row-core").role("row").selected()
            expect("row-ui").selected(false)
        },
    ) {
        SampleTable()
    }

    story("Examples") {
        var selected by remember { mutableStateOf<String?>("ui") }
        Samples {
            SampleRow("selected from outside") {
                UButton("Select “net”", onClick = { selected = "net" }, variant = UVariant.Outline)
            }
            UTable(
                columns = columns,
                rows = packages,
                key = { it.id },
                accessibleLabel = "Packages",
                selected = selected,
                onSelect = { selected = it.id },
                rowTag = { "row-${it.id}" },
            )
            SampleRow("read only: without onSelect the table takes no focus") {
                UTable(columns = columns, rows = packages, key = { it.id }, accessibleLabel = "Packages, read only")
            }
        }
    }
}
