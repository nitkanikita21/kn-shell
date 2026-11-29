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
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.form.UNumberInput
import dev.knshell.uikit.components.form.UNumberInputDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

/**
 * A number input that keeps its own value, starting at [initial], with the value written under it.
 * Only a [tagged] sample carries the test tags `amount` (the field), `readout` and `after` (a button
 * after it, to show that the buttons are not Tab stops).
 */
@Composable
private fun SampleNumber(
    initial: Int = 5,
    min: Int = 0,
    max: Int = 100,
    step: Int = 1,
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    tagged: Boolean = true,
) {
    var value by remember(initial) { mutableStateOf(initial) }
    Column(spacing = 6) {
        UNumberInput(
            value = value,
            onValueChange = { value = it },
            min = min,
            max = max,
            step = step,
            color = color,
            size = size,
            disabled = disabled,
            accessibleLabel = "Quantity",
            modifier = if (tagged) Modifier.testTag("amount") else Modifier,
        )
        Label(
            "Value: $value",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("readout") else Modifier,
        )
        if (tagged) {
            UButton(label = "After", onClick = {}, modifier = Modifier.testTag("after"))
        }
    }
}

val uNumberInputStories = group("UNumberInput", category = "Form") {
    docs(
        "A whole number with a minus and a plus button. The number is one Tab stop: Up and Down step it, " +
            "Page Up and Page Down move it by ten steps, Home and End go to the limits. Typed text counts " +
            "once it is a number in range; Enter puts the value back.",
    )

    val step by int(1, 1..25)
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)

    render { v ->
        SampleNumber(step = v[step], color = v[color], size = v[size], disabled = v[disabled])
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    variants("Colors") { axis(color) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "amount",
    ) {
        Samples {
            SampleRow("default (target of the states)") { SampleNumber() }
            SampleRow("success") { SampleNumber(initial = 40, color = UColor.Success, tagged = false) }
            SampleRow("disabled") { SampleNumber(initial = 0, disabled = true, tagged = false) }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("amount")
            expect("amount").focused()
            press(Key.Up)
            expect("readout").text("Value: 6")
            press(Key.PageUp)
            expect("readout").text("Value: 16")
            press(Key.PageDown)
            expect("readout").text("Value: 6")
            press(Key.Down)
            expect("readout").text("Value: 5")
            press(Key.End)
            expect("readout").text("Value: 100")
            // At the top, an arrow goes no further.
            press(Key.Up)
            expect("readout").text("Value: 100")
            press(Key.Home)
            expect("readout").text("Value: 0")
            // Typed text: a number in range counts, anything else waits for Enter.
            setText("amount", "42")
            expect("readout").text("Value: 42")
            setText("amount", "250")
            expect("readout").text("Value: 42")
            expect("amount").text("250")
            press(Key.Enter)
            expect("amount").text("42")
            expect("readout").text("Value: 42")
            // The buttons are not Tab stops: Tab goes from the number to the next control.
            press(Key.Tab)
            expect("after").focused()
            snapshot("keyboard")
        },
    ) {
        SampleNumber()
    }

    story(
        "Accessibility",
        play = Play {
            expect("amount").role("spinbutton").name("Quantity").state("valuenow", "5.0")
            expect("amount").state("valuemin", "0.0").state("valuemax", "100.0")
        },
    ) {
        SampleNumber()
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UNumberInputDefaults(…))") {
                UTheme(
                    config = UThemeConfig(
                        UNumberInputDefaults(
                            color = UColor.Success,
                            size = USize.Lg,
                            decreaseLabel = "Fewer",
                            increaseLabel = "More",
                        ),
                    ),
                ) {
                    SampleNumber(initial = 3, tagged = false)
                }
            }
        }
    }
}
