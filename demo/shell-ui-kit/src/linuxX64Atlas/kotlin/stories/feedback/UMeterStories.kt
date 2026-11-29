package stories.feedback

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.uikit.components.feedback.UMeter
import dev.knshell.uikit.components.feedback.UMeterDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UThemeConfig
import dev.knshell.uikit.theme.UTheme
import stories.support.SampleRow
import stories.support.Samples

val uMeterStories = group("UMeter", category = "Feedback") {
    docs(
        "A level within a known range, such as memory in use. Role meter with a minimum, a maximum and a value. " +
            "It is not progress and never finishes: from high it is a warning, from critical an error.",
    )

    val value by float(42f, 0f..100f)
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)

    render { v ->
        UMeter(
            value = v[value],
            min = 0f,
            max = 100f,
            high = 70f,
            critical = 90f,
            accessibleLabel = "Memory",
            valueText = "${v[value].toInt()}%",
            modifier = Modifier.testTag("target"),
            color = v[color],
            size = v[size],
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story("States") {
        Samples {
            SampleRow("low: the colour") {
                UMeter(0.3f, accessibleLabel = "Low")
            }
            SampleRow("from high: warning") {
                UMeter(0.75f, high = 0.7f, critical = 0.9f, accessibleLabel = "High")
            }
            SampleRow("from critical: error") {
                UMeter(0.95f, high = 0.7f, critical = 0.9f, accessibleLabel = "Critical")
            }
            SampleRow("above max is clamped to full") {
                UMeter(1.4f, accessibleLabel = "Clamped")
            }
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("memory").role("meter").name("Memory").state("valuenow", "42.0").state("valuemax", "100.0")
        },
    ) {
        Samples {
            SampleRow("role meter, named, with its value") {
                UMeter(
                    42f,
                    min = 0f,
                    max = 100f,
                    accessibleLabel = "Memory",
                    valueText = "42%",
                    modifier = Modifier.testTag("memory"),
                )
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UMeterDefaults(…))") {
                UTheme(config = UThemeConfig(UMeterDefaults(color = UColor.Info, size = USize.Lg))) {
                    UMeter(0.6f, accessibleLabel = "Disk")
                }
            }
        }
    }
}
