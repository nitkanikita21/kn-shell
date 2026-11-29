package stories.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.form.URadioGroup
import dev.knshell.uikit.components.form.URadioGroupDefaults
import dev.knshell.uikit.components.form.URadioItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

private val positions = listOf(
    URadioItem("top", "Top", description = "The bar stays above windows.", testTag = "top"),
    URadioItem("bottom", "Bottom", testTag = "bottom"),
    URadioItem("hidden", "Hidden", disabled = true, testTag = "hidden"),
)

private val untagged = positions.map { it.copy(testTag = null) }

/**
 * A group that keeps its own choice, starting at [initial], with the choice shown in a label. Only a
 * [tagged] group carries test tags, which must be unique within a story.
 */
@Composable
private fun SampleRadio(
    initial: String = "top",
    orientation: UOrientation = UOrientation.Vertical,
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    legend: String = "Bar position",
    tagged: Boolean = true,
) {
    var value by remember { mutableStateOf(initial) }
    val items = if (tagged) positions else untagged
    Samples {
        URadioGroup(
            items = items,
            value = value,
            onValueChange = { value = it },
            legend = legend,
            modifier = if (tagged) Modifier.testTag("group") else Modifier,
            orientation = orientation,
            color = color,
            size = size,
            disabled = disabled,
        )
        Label(
            "Selected: ${positions.first { it.value == value }.label}",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("result") else Modifier,
        )
    }
}

val uRadioGroupStories = group("URadioGroup", category = "Form") {
    docs(
        "One choice among a few visible options. A single Tab stop; the arrows move and select," +
            "Space and a click select. The selected item takes the focus.",
    )

    val legend by string("Bar position")
    val orientation by enum(UOrientation.Vertical)
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)

    render { v ->
        SampleRadio(
            legend = v[legend],
            orientation = v[orientation],
            color = v[color],
            size = v[size],
            disabled = v[disabled],
        )
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    variants("Orientation") { axis(orientation) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "top") {
        Samples {
            SampleRow("vertical, horizontal, disabled") {
                SampleRadio()
                SampleRadio(orientation = UOrientation.Horizontal, initial = "bottom", tagged = false)
                SampleRadio(disabled = true, tagged = false)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("top")
            expect("top").focused().checked("true")
            press(Key.Down)
            expect("bottom").focused().checked("true")
            expect("result").text("Selected: Bottom")
            // The disabled item is skipped, and the ends meet.
            press(Key.Down)
            expect("top").focused().checked("true")
            press(Key.Up)
            expect("bottom").focused().checked("true")
            press(Key.Home)
            expect("top").focused().checked("true")
            press(Key.End)
            expect("bottom").focused().checked("true")
            press(Key.Space)
            expect("result").text("Selected: Bottom")
        },
    ) {
        SampleRadio()
    }

    story(
        "Accessibility",
        play = Play {
            expect("group").role("radiogroup").name("Bar position")
            expect("top").role("radio").name("Top").description("The bar stays above windows.").checked("true")
            expect("bottom").role("radio").name("Bottom").checked("false")
            expect("hidden").state("disabled", "true").checked("false")
        },
    ) {
        SampleRadio()
    }

    story("Examples") {
        var value by remember { mutableStateOf("top") }
        Samples {
            SampleRow("selected from outside") {
                UButton("Bottom", onClick = { value = "bottom" }, variant = UVariant.Outline)
            }
            URadioGroup(
                items = untagged,
                value = value,
                onValueChange = { value = it },
                legend = "Bar position",
            )
            SampleRow("defaults from the theme: UThemeConfig(URadioGroupDefaults(…))") {
                UTheme(config = UThemeConfig(URadioGroupDefaults(color = UColor.Success))) {
                    URadioGroup(
                        items = untagged,
                        value = value,
                        onValueChange = { value = it },
                        legend = "Bar position",
                    )
                }
            }
        }
    }
}
