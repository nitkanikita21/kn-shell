package stories.feedback

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.testTag
import dev.knshell.uikit.components.feedback.USpinner
import dev.knshell.uikit.components.feedback.USpinnerDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uSpinnerStories = group("USpinner", category = "Feedback") {
    docs(
        "A busy indicator: an arc that turns while motion is on and stands still otherwise. " +
            "Role status, busy; a screen reader announces its label.",
    )

    val label by string("Loading")
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)

    render { v ->
        USpinner(
            modifier = Modifier.testTag("target"),
            color = v[color],
            size = v[size],
            accessibleLabel = v[label],
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story("States") {
        Samples {
            SampleRow("sizes, from Xs to Xl") {
                USize.entries.forEach { USpinner(size = it, accessibleLabel = "Loading") }
            }
            SampleRow("colours") {
                UColor.entries.forEach { USpinner(color = it, accessibleLabel = "Loading") }
            }
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("spinner").role("status").name("Saving changes").state("busy", "true")
        },
    ) {
        Samples {
            SampleRow("role status, busy, named") {
                USpinner(accessibleLabel = "Saving changes", modifier = Modifier.testTag("spinner"))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("beside text") {
                Row(spacing = 8) {
                    USpinner(size = USize.Xs, accessibleLabel = "Saving")
                    Label("Saving…", align = 0f)
                }
            }
            SampleRow("defaults from the theme: UThemeConfig(USpinnerDefaults(…))") {
                UTheme(config = UThemeConfig(USpinnerDefaults(color = UColor.Success, size = USize.Lg))) {
                    USpinner()
                }
            }
        }
    }
}
