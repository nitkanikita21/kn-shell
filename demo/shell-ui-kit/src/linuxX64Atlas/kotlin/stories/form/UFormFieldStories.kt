package stories.form

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Modifier
import dev.knshell.compose.padding
import dev.knshell.compose.testTag
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.form.UFormField
import dev.knshell.uikit.components.form.UFormFieldDefaults
import dev.knshell.uikit.components.form.UFormFieldUi
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uFormFieldStories = group("UFormField", category = "Form") {
    docs(
        "A label, a hint or an error, and the field they belong to. A click on the label moves focus" +
            "into the field; an error makes the field invalid.",
    )

    val label by string("Host name")
    val description by string("Latin letters and hyphens only.")
    val error by string("")
    val required by boolean(false)

    render { v ->
        UFormField(
            label = v[label],
            description = v[description].ifEmpty { null },
            error = v[error].ifEmpty { null },
            required = v[required],
        ) {
            UInput(value = "workstation", onValueChange = {}, modifier = Modifier.testTag("target"))
        }
    }

    story("Playground")

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "field") {
        Samples {
            SampleRow("a hint, required") {
                UFormField(label = "Host name", description = "Latin letters and hyphens only.", required = true) {
                    UInput(
                        value = "workstation",
                        onValueChange = {},
                        modifier = Modifier.testTag("field"),
                        accessibleLabel = "Host name",
                    )
                }
            }
            SampleRow("an error instead of the hint") {
                UFormField(label = "Email", error = "The address is incomplete: add the domain.") {
                    UInput(value = "bad@", onValueChange = {}, invalid = true, accessibleLabel = "Email")
                }
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            // A click on the name moves the focus into the field.
            click("name")
            expect("field").focused()
            press(Key.Tab)
            expect("after").focused()
            expect("name").text("Email")
        },
    ) {
        var mail by remember { mutableStateOf("") }
        Samples {
            UFormField(
                label = "Email",
                description = "Used to recover access.",
                ui = UFormFieldUi(label = Modifier.testTag("name")),
            ) {
                UInput(
                    value = mail,
                    onValueChange = { mail = it },
                    modifier = Modifier.testTag("field"),
                    accessibleLabel = "Email",
                )
            }
            UInput(value = "", onValueChange = {}, modifier = Modifier.testTag("after"), accessibleLabel = "After")
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("field").role("textbox").name("Host name").description("Latin letters and hyphens only.")
            expect("bad").role("textbox").state("invalid", "true").description("The address is incomplete: add the domain.")
        },
    ) {
        SampleRow("the label and the hint are tied to the field") {
            UFormField(label = "Host name", description = "Latin letters and hyphens only.") {
                UInput(value = "", onValueChange = {}, modifier = Modifier.testTag("field"))
            }
            UFormField(label = "Email", error = "The address is incomplete: add the domain.") {
                UInput(value = "bad@", onValueChange = {}, modifier = Modifier.testTag("bad"))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UFormFieldDefaults(…))") {
                UTheme(config = UThemeConfig(UFormFieldDefaults(ui = UFormFieldUi(base = Modifier.padding(all = 8))))) {
                    UFormField(label = "Language", description = "Used by the interface.") {
                        UInput(value = "English", onValueChange = {}, accessibleLabel = "Language")
                    }
                }
            }
        }
    }
}
