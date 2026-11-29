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
import dev.knshell.compose.radius
import dev.knshell.compose.testTag
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.form.UInputDefaults
import dev.knshell.uikit.components.form.UInputType
import dev.knshell.uikit.components.form.UInputUi
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

/** A field that keeps the text typed into it. */
@Composable
private fun SampleInput(
    initial: String = "",
    modifier: Modifier = Modifier,
    placeholder: String = "",
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    type: UInputType = UInputType.Text,
    leadingIcon: IconRef? = null,
    trailingIcon: IconRef? = null,
    disabled: Boolean = false,
    invalid: Boolean = false,
    accessibleLabel: String = "Field",
    ui: UInputUi = UInputUi(),
) {
    var text by remember(initial) { mutableStateOf(initial) }
    UInput(
        value = text,
        onValueChange = { text = it },
        modifier = modifier,
        placeholder = placeholder,
        type = type,
        color = color,
        size = size,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        disabled = disabled,
        invalid = invalid,
        accessibleLabel = accessibleLabel,
        ui = ui,
    )
}

val uInputStories = group("UInput", category = "Form") {
    docs(
        "A single line field. Role textbox: text comes from the keyboard, Tab leaves the field." +
            "Without UFormField it needs accessibleLabel.",
    )

    val initial by string("")
    val placeholder by string("Search…")
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val type by enum(UInputType.Text)
    val disabled by boolean(false)
    val invalid by boolean(false)

    render { v ->
        SampleInput(
            initial = v[initial],
            modifier = Modifier.testTag("target"),
            placeholder = v[placeholder],
            color = v[color],
            size = v[size],
            type = v[type],
            disabled = v[disabled],
            invalid = v[invalid],
            accessibleLabel = "Search",
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "field") {
        Samples {
            SampleRow("empty with an icon, filled") {
                SampleInput(
                    modifier = Modifier.testTag("field"),
                    placeholder = "Search…",
                    leadingIcon = Lucide.Search,
                    accessibleLabel = "Search",
                )
                SampleInput(initial = "user", accessibleLabel = "User")
            }
            SampleRow("invalid, disabled, password") {
                SampleInput(initial = "bad@", invalid = true, accessibleLabel = "Mail")
                SampleInput(initial = "disabled", disabled = true, accessibleLabel = "Off")
                SampleInput(initial = "secret", type = UInputType.Password, accessibleLabel = "Password")
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("field")
            expect("field").focused()
            snapshot("focused")
            type("kn")
            expect("echo").text("Text: kn")
            press(Key.Backspace)
            expect("echo").text("Text: k")
            // Tab leaves the field: the focus goes on to the next one.
            press(Key.Tab)
            expect("next").focused()
        },
    ) {
        var text by remember { mutableStateOf("") }
        Samples {
            SampleRow("Tab moves between fields") {
                UInput(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.testTag("field"),
                    placeholder = "Name",
                    accessibleLabel = "Name",
                )
                UInput(
                    value = "",
                    onValueChange = {},
                    modifier = Modifier.testTag("next"),
                    placeholder = "City",
                    accessibleLabel = "City",
                )
            }
            Label("Text: $text", align = 0f, modifier = Modifier.testTag("echo"))
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("field").role("textbox").name("Name")
            expect("bad").state("invalid", "true")
            expect("off").state("disabled", "true").enabled(false)
        },
    ) {
        SampleRow("name from accessibleLabel, invalid, disabled") {
            UInput(
                value = "",
                onValueChange = {},
                modifier = Modifier.testTag("field"),
                accessibleLabel = "Name",
            )
            UInput(
                value = "bad@",
                onValueChange = {},
                modifier = Modifier.testTag("bad"),
                accessibleLabel = "Mail",
                invalid = true,
            )
            UInput(
                value = "",
                onValueChange = {},
                modifier = Modifier.testTag("off"),
                accessibleLabel = "Off",
                disabled = true,
            )
        }
    }

    story("Examples") {
        Samples {
            SampleRow("slots: ui = UInputUi(…)") {
                SampleInput(
                    placeholder = "Search…",
                    leadingIcon = Lucide.Search,
                    accessibleLabel = "Search",
                    ui = UInputUi(base = Modifier.radius(999)),
                )
            }
            SampleRow("defaults from the theme: UThemeConfig(UInputDefaults(…))") {
                UTheme(config = UThemeConfig(UInputDefaults(color = UColor.Success, size = USize.Lg))) {
                    SampleInput(initial = "k-7F2A", accessibleLabel = "Code")
                }
            }
        }
    }
}
