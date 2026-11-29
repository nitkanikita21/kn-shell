package stories.form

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
import dev.knshell.uikit.components.form.UToggleGroup
import dev.knshell.uikit.components.form.UToggleItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import stories.support.SampleRow
import stories.support.Samples

private val alignments = listOf(
    UToggleItem("left", "Left", icon = Lucide.AlignLeft, testTag = "left"),
    UToggleItem("center", "Center", icon = Lucide.AlignCenter, testTag = "center"),
    UToggleItem("right", "Right", icon = Lucide.AlignRight, disabled = true, testTag = "right"),
    UToggleItem("justify", "Justify", icon = Lucide.AlignJustify, testTag = "justify"),
)

/** A group that keeps its own choice, starting at [initial], with the choice written in a label. */
@Composable
private fun SampleGroup(
    initial: String = "left",
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    tagged: Boolean = true,
) {
    var selected by remember { mutableStateOf(initial) }
    Column(spacing = 8) {
        UToggleGroup(
            items = alignments,
            selected = selected,
            onSelect = { selected = it },
            accessibleLabel = "Alignment",
            modifier = if (tagged) Modifier.testTag("group") else Modifier,
            color = color,
            size = size,
            disabled = disabled,
        )
        Label(
            "Alignment: ${alignments.first { it.value == selected }.label}",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("result") else Modifier,
        )
    }
}

val uToggleGroupStories = group("UToggleGroup", category = "Form") {
    docs(
        "A segmented choice of exactly one value. A single Tab stop; the arrows move and select, Home and " +
            "End go to the ends, disabled segments are skipped. Enter, Space and a click select.",
    )

    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)

    render { v ->
        SampleGroup(color = v[color], size = v[size], disabled = v[disabled])
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "left") {
        Samples {
            SampleRow("chosen: the first; color Success") {
                SampleGroup(color = UColor.Success)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("left")
            expect("left").focused().checked("true")
            press(Key.Right)
            expect("center").focused().checked("true")
            expect("result").text("Alignment: Center")
            // The disabled segment is skipped, and the ends meet.
            press(Key.Right)
            expect("justify").focused().checked("true")
            press(Key.Right)
            expect("left").focused().checked("true")
            press(Key.Left)
            expect("justify").focused().checked("true")
            // Up and Down move along the same enabled segments.
            press(Key.Up)
            expect("center").focused().checked("true")
            press(Key.Down)
            expect("justify").focused().checked("true")
            press(Key.Home)
            expect("left").focused().checked("true")
            press(Key.End)
            expect("justify").focused().checked("true")
            expect("result").text("Alignment: Justify")
        },
    ) {
        SampleGroup()
    }

    story(
        "Accessibility",
        play = Play {
            expect("group").role("radiogroup").name("Alignment")
            expect("left").role("radio").name("Left").checked("true")
            expect("center").role("radio").name("Center").checked("false")
            expect("right").role("radio").state("disabled", "true").checked("false")
        },
    ) {
        SampleGroup()
    }

    story("Examples") {
        var weight by remember { mutableStateOf(2) }
        Samples {
            SampleRow("values are data: Int, chosen from outside") {
                UToggleGroup(
                    items = listOf(UToggleItem(1, "Thin"), UToggleItem(2, "Regular"), UToggleItem(3, "Bold")),
                    selected = weight,
                    onSelect = { weight = it },
                    accessibleLabel = "Weight",
                )
                Label("Weight: $weight", align = 0f)
            }
        }
    }
}
