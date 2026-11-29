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
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.compose.width
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.form.USelect
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.form.USettingGroup
import dev.knshell.uikit.components.form.USettingRow
import dev.knshell.uikit.components.form.USettingRowDefaults
import dev.knshell.uikit.components.form.USettingRowUi
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

private val languages = listOf("English", "Deutsch", "Français")

/**
 * A group with a language and a device name, each in a row. Only a [tagged] sample carries test tags
 * and the echo of what was set, which must be unique within a story.
 */
@Composable
private fun SettingsGroupSample(
    title: String = "Interface",
    description: String? = "Used by the interface.",
    tagged: Boolean = false,
) {
    var language by remember { mutableStateOf<String?>("English") }
    var name by remember { mutableStateOf("") }
    Column(spacing = 8, modifier = Modifier.width(420)) {
        USettingGroup(title = title) {
            USettingRow(
                title = "Language",
                description = description,
                ui = if (tagged) USettingRowUi(title = Modifier.testTag("title-language")) else USettingRowUi(),
            ) {
                USelect(
                    items = languages,
                    value = language,
                    onValueChange = { language = it },
                    label = { it },
                    modifier = if (tagged) Modifier.testTag("language") else Modifier,
                )
            }
            USeparator()
            USettingRow(
                title = "Device name",
                description = "Latin letters and hyphens only.",
                ui = if (tagged) USettingRowUi(title = Modifier.testTag("title-name")) else USettingRowUi(),
            ) {
                UInput(
                    value = name,
                    onValueChange = { name = it },
                    modifier = if (tagged) Modifier.testTag("name") else Modifier.width(160),
                )
            }
        }
        if (tagged) {
            Label("Language: ${language ?: "nothing"}", align = 0f, modifier = Modifier.testTag("language-value"))
            Label("Device name: $name", align = 0f, modifier = Modifier.testTag("name-value"))
            UButton("After", onClick = {}, modifier = Modifier.testTag("after"))
        }
    }
}

val uSettingRowStories = group("USettingRow", category = "Form") {
    docs(
        "A setting: its name and help text on the left, its control on the right. The control takes the name " +
            "and the help text, as in a form field. A group puts settings under a heading in one card; a click " +
            "on a name moves the focus to its control.",
    )

    val title by string("Interface")
    val description by string("Used by the interface.")

    render { v ->
        SettingsGroupSample(title = v[title], description = v[description].ifEmpty { null })
    }

    story("Playground")

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "language",
    ) {
        Samples {
            SettingsGroupSample(tagged = true)
        }
    }

    story(
        "Keyboard",
        play = Play {
            // A click on the name moves the focus into the control.
            click("title-name")
            expect("name").focused()
            type("kn-shell")
            expect("name-value").text("Device name: kn-shell")
            press(Key.Tab)
            expect("after").focused()
            focus("language")
            press(Key.Down)
            press(Key.Down)
            press(Key.Enter)
            expect("language").focused()
            expect("language-value").text("Language: Deutsch")
        },
    ) {
        SettingsGroupSample(tagged = true)
    }

    story(
        "Accessibility",
        play = Play {
            expect("language").role("combobox").name("Language").description("Used by the interface.")
            expect("name").role("textbox").name("Device name").description("Latin letters and hyphens only.")
        },
    ) {
        SettingsGroupSample(tagged = true)
    }

    story("Examples") {
        Samples {
            SettingsGroupSample(description = null)
            UTheme(config = UThemeConfig(USettingRowDefaults(ui = USettingRowUi(base = Modifier.padding(all = 6))))) {
                SettingsGroupSample(title = "Themed rows")
            }
        }
    }
}
