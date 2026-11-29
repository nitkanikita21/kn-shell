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
import dev.knshell.uikit.components.form.UTextarea
import dev.knshell.uikit.components.form.UTextareaDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

/**
 * A text area that keeps its own text, starting at [initial], with its length written under it. Only
 * a [tagged] sample carries the test tags `note` (the field), `length` and `after` (a button after it).
 */
@Composable
private fun SampleTextarea(
    initial: String = "",
    placeholder: String = "Write a note",
    rows: Int = 3,
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    invalid: Boolean = false,
    tagged: Boolean = true,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    Column(spacing = 6) {
        UTextarea(
            value = text,
            onValueChange = { text = it },
            rows = rows,
            placeholder = placeholder,
            color = color,
            size = size,
            disabled = disabled,
            invalid = invalid,
            accessibleLabel = "Notes",
            modifier = if (tagged) Modifier.testTag("note") else Modifier,
        )
        Label(
            "Length: ${text.length}",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("length") else Modifier,
        )
        if (tagged) {
            UButton(label = "After", onClick = {}, modifier = Modifier.testTag("after"))
        }
    }
}

val uTextareaStories = group("UTextarea", category = "Form") {
    docs(
        "Several lines of text in a frame of fixed height; longer text scrolls inside it. Enter starts a " +
            "line, Tab leaves the field. The placeholder shows while the field is empty and a click on it " +
            "starts typing.",
    )

    val rows by int(3, 1..8)
    val placeholder by string("Write a note")
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)
    val invalid by boolean(false)

    render { v ->
        SampleTextarea(
            rows = v[rows],
            placeholder = v[placeholder],
            color = v[color],
            size = v[size],
            disabled = v[disabled],
            invalid = v[invalid],
        )
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    variants("Colors") { axis(color) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "note",
    ) {
        Samples {
            SampleRow("empty, with placeholder (target of the states)") { SampleTextarea() }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("note")
            expect("note").focused()
            type("Hi")
            expect("length").text("Length: 2")
            // Enter starts a new line inside the field.
            press(Key.Enter)
            expect("length").text("Length: 3")
            type("there")
            expect("length").text("Length: 8")
            // Tab leaves the field by itself.
            press(Key.Tab)
            expect("after").focused()
            snapshot("keyboard")
        },
    ) {
        SampleTextarea(initial = "")
    }

    story(
        "Accessibility",
        play = Play {
            expect("note").role("textbox").name("Notes")
        },
    ) {
        SampleTextarea()
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UTextareaDefaults(…))") {
                UTheme(config = UThemeConfig(UTextareaDefaults(color = UColor.Success, size = USize.Lg))) {
                    SampleTextarea(initial = "A note that is already written", rows = 2, color = UColor.Success, tagged = false)
                }
            }
            SampleRow("invalid") {
                SampleTextarea(invalid = true, tagged = false)
            }
        }
    }
}
