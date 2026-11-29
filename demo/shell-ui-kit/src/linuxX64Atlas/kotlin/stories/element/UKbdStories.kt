package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.uikit.components.element.UKbd
import dev.knshell.uikit.components.element.UKbdDefaults
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uKbdStories = group("UKbd", category = "Element") {
    docs("A key or a key combination. Not interactive; a screen reader hears the keys joined by “plus”.")

    val keys by string("Ctrl+K")
    val size by enum(USize.Md)

    render { v ->
        UKbd(v[keys].split("+"), modifier = Modifier.testTag("target"), size = v[size])
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    story(
        "Accessibility",
        play = Play {
            expect("shortcut").name("Ctrl plus K")
            expect("single").name("Esc")
        },
    ) {
        SampleRow("name = the keys joined by “plus”") {
            UKbd(listOf("Ctrl", "K"), modifier = Modifier.testTag("shortcut"))
            UKbd(listOf("Esc"), modifier = Modifier.testTag("single"))
        }
    }

    story("Examples") {
        Samples {
            SampleRow("in text") {
                Label("Search", align = 0f)
                UKbd(listOf("Super"))
                UKbd(listOf("Space"))
            }
            SampleRow("defaults from the theme: UThemeConfig(UKbdDefaults(…))") {
                UTheme(config = UThemeConfig(UKbdDefaults(size = USize.Sm))) {
                    UKbd(listOf("Ctrl", "K"))
                }
            }
        }
    }
}
