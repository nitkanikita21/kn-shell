package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.uikit.components.element.USparkline
import dev.knshell.uikit.components.element.USparklineDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

private val series = listOf(0.2f, 0.5f, 0.4f, 0.8f, 0.6f, 0.9f, 0.7f)

val uSparklineStories = group("USparkline", category = "Element") {
    docs(
        "A small line without axes: a line over a faint fill with a dot on the last value. " +
            "Role img, named by the label. Fewer than two values draw nothing.",
    )

    val width by int(120, 40..320)
    val color by enum(UColor.Primary)

    render { v ->
        USparkline(
            values = series,
            width = v[width],
            color = v[color],
            accessibleLabel = "Load over the last seven samples",
            modifier = Modifier.testTag("target"),
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story("States") {
        Samples {
            SampleRow("rising, falling, flat") {
                USparkline(listOf(0.1f, 0.3f, 0.5f, 0.7f, 0.9f), accessibleLabel = "Rising")
                USparkline(listOf(0.9f, 0.7f, 0.5f, 0.3f, 0.1f), accessibleLabel = "Falling")
                USparkline(listOf(0.5f, 0.5f, 0.5f, 0.5f), accessibleLabel = "Flat")
            }
            SampleRow("fewer than two values draw nothing") {
                USparkline(listOf(0.5f), accessibleLabel = "One value")
                USparkline(emptyList(), accessibleLabel = "No values")
            }
            SampleRow("min and max set the scale") {
                USparkline(listOf(20f, 40f, 35f, 60f), min = 0f, max = 100f, accessibleLabel = "Temperature")
            }
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("line").role("img").name("Load over the last seven samples")
        },
    ) {
        Samples {
            SampleRow("role img with its label") {
                USparkline(series, accessibleLabel = "Load over the last seven samples", modifier = Modifier.testTag("line"))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(USparklineDefaults(…))") {
                UTheme(config = UThemeConfig(USparklineDefaults(color = UColor.Success))) {
                    USparkline(series, accessibleLabel = "Throughput", width = 160, height = 40)
                }
            }
        }
    }
}
