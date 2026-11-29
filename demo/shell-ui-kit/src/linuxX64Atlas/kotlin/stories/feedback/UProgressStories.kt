package stories.feedback

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.uikit.components.feedback.UProgress
import dev.knshell.uikit.components.feedback.UProgressDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uProgressStories = group("UProgress", category = "Feedback") {
    docs("How far something has got. Role progressbar with a minimum, a maximum and a value; without a value it is indeterminate and busy.")

    val value by float(0.5f, 0f..1f)
    val indeterminate by boolean(false)
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)

    render { v ->
        UProgress(
            value = if (v[indeterminate]) null else v[value],
            accessibleLabel = "Downloading updates",
            modifier = Modifier.testTag("target"),
            color = v[color],
            size = v[size],
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story(
        "Accessibility",
        play = Play {
            expect("bar").role("progressbar").name("Downloading updates")
            expect("bar").state("valuenow", "0.5").state("valuemax", "1.0")
            expect("busy").state("busy", "true")
        },
    ) {
        Samples {
            SampleRow("determinate and indeterminate") {
                UProgress(0.5f, accessibleLabel = "Downloading updates", modifier = Modifier.testTag("bar"))
                UProgress(null, accessibleLabel = "Please wait", modifier = Modifier.testTag("busy"))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UProgressDefaults(…))") {
                UTheme(config = UThemeConfig(UProgressDefaults(color = UColor.Success, size = USize.Lg))) {
                    UProgress(0.8f, accessibleLabel = "Copying")
                }
            }
        }
    }
}
