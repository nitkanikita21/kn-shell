package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.size
import dev.knshell.compose.testTag
import dev.knshell.compose.width
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.components.element.USeparatorDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uSeparatorStories = group("USeparator", category = "Element") {
    docs("A line between blocks, horizontal or vertical, with an optional label. Not interactive; reports its orientation.")

    val label by string("or")
    val orientation by enum(UOrientation.Horizontal)
    val color by enum(UColor.Neutral)

    render { v ->
        Box(modifier = Modifier.size(width = 260, height = 60)) {
            USeparator(
                modifier = Modifier.testTag("target"),
                orientation = v[orientation],
                label = v[label].ifEmpty { null },
                color = v[color],
            )
        }
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story(
        "Accessibility",
        play = Play {
            expect("plain").role("separator")
            expect("labelled").role("separator")
        },
    ) {
        SampleRow("role separator, with and without a label") {
            Column(spacing = 8, modifier = Modifier.width(260)) {
                Label("Above", align = 0f)
                USeparator(modifier = Modifier.testTag("plain"))
                USeparator(modifier = Modifier.testTag("labelled"), label = "or")
                Label("Below", align = 0f)
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("with a label and a colour") {
                Column(spacing = 8, modifier = Modifier.width(260)) {
                    Label("Sign in with email", align = 0f)
                    USeparator(label = "or")
                    Label("Sign in with an app", align = 0f)
                    USeparator(color = UColor.Primary)
                }
            }
            SampleRow("defaults from the theme: UThemeConfig(USeparatorDefaults(…))") {
                UTheme(config = UThemeConfig(USeparatorDefaults(color = UColor.Error))) {
                    Column(spacing = 8, modifier = Modifier.width(260)) {
                        Label("Danger zone", align = 0f)
                        USeparator()
                    }
                }
            }
        }
    }
}
