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
import dev.knshell.uikit.components.form.UCombobox
import dev.knshell.uikit.components.form.UComboboxDefaults
import dev.knshell.uikit.components.form.UComboboxUi
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

private val fonts = listOf("Adwaita Sans", "Cantarell", "JetBrains Mono", "Noto Sans", "Source Serif")

/**
 * A combobox that keeps its own value, starting at [initial], with the value shown in a label. Only a
 * [tagged] one carries test tags, which must be unique within a story.
 */
@Composable
private fun SampleCombobox(
    initial: String? = null,
    placeholder: String = "Type a font",
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    invalid: Boolean = false,
    tagged: Boolean = true,
) {
    var value by remember { mutableStateOf(initial) }
    Samples {
        UCombobox(
            items = fonts,
            value = value,
            onValueChange = { value = it },
            label = { it },
            modifier = if (tagged) Modifier.testTag("field") else Modifier,
            placeholder = placeholder,
            color = color,
            size = size,
            disabled = disabled,
            invalid = invalid,
            accessibleLabel = "Font",
            ui = if (tagged) UComboboxUi(list = Modifier.testTag("list")) else UComboboxUi(),
        )
        Label(
            "Picked: ${value ?: "nothing"}",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("result") else Modifier,
        )
    }
}

val uComboboxStories = group("UCombobox", category = "Form") {
    docs(
        "A text field that filters a list as you type. The focus stays in the field: Down opens the list " +
            "or moves down it, Up moves up, Enter picks, Escape closes and then clears, Tab closes.",
    )

    val placeholder by string("Type a font")
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)
    val invalid by boolean(false)

    render { v ->
        SampleCombobox(
            placeholder = v[placeholder],
            color = v[color],
            size = v[size],
            disabled = v[disabled],
            invalid = v[invalid],
        )
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "field") {
        Samples {
            SampleRow("selected, empty, disabled, invalid") {
                SampleCombobox(initial = "JetBrains Mono")
                SampleCombobox(tagged = false)
                SampleCombobox(disabled = true, tagged = false)
                SampleCombobox(invalid = true, tagged = false)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("field")
            // Down opens the whole list, the first item highlighted.
            press(Key.Down)
            expect("list").role("listbox")
            expect("field").expanded(true)
            snapshot("open", "list")
            press(Key.Down)
            press(Key.Enter)
            expectAbsent("list")
            expect("result").text("Picked: Cantarell")
            // Escape closes a list; with the list closed it clears the text, and the value stays.
            press(Key.Escape)
            type("so")
            press(Key.Down)
            press(Key.Enter)
            expect("result").text("Picked: Source Serif")
            press(Key.Escape)
            type("zz")
            expect("list").role("listbox")
            press(Key.Escape)
            expectAbsent("list")
            expect("result").text("Picked: Source Serif")
            // Tab closes the list.
            press(Key.Down)
            press(Key.Tab)
            expectAbsent("list")
        },
    ) {
        SampleCombobox()
    }

    story(
        "Accessibility",
        play = Play {
            expect("field").role("combobox").name("Font").expanded(false)
            focus("field")
            press(Key.Down)
            expect("field").expanded(true)
            expect("list").role("listbox").name("Font")
            press(Key.Escape)
            expect("field").expanded(false)
        },
    ) {
        SampleCombobox()
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UComboboxDefaults(…))") {
                UTheme(config = UThemeConfig(UComboboxDefaults(color = UColor.Success, size = USize.Sm))) {
                    SampleCombobox(initial = "Noto Sans", tagged = false)
                }
            }
        }
    }
}
