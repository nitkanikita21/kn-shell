package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Modifier
import dev.knshell.compose.hExpand
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UStat
import dev.knshell.uikit.components.element.UStatDefaults
import dev.knshell.uikit.components.feedback.UMeter
import dev.knshell.uikit.components.element.USparkline
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

private val series = listOf(0.3f, 0.4f, 0.35f, 0.6f, 0.55f, 0.7f, 0.65f)

val uStatStories = group("UStat", category = "Element") {
    docs(
        "A card with one figure: a muted label with an icon, an optional badge, the large value, " +
            "a content slot for a meter or a sparkline, and a muted description. A named group.",
    )

    val label by string("Memory")
    val value by string("12.4 GB")
    val description by string("Of 32 GB, last hour")
    val badge by string("Busy")
    val withIcon by boolean(true)
    val color by enum(UColor.Primary)

    render { v ->
        UStat(
            label = v[label],
            value = v[value],
            description = v[description].ifEmpty { null },
            badge = v[badge].ifEmpty { null },
            icon = if (v[withIcon]) Lucide.MemoryStick else null,
            color = v[color],
            modifier = Modifier.testTag("target"),
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story("States") {
        Samples {
            SampleRow("plain, with a badge, without an icon") {
                UStat("Uptime", "14 days", icon = Lucide.Activity)
                UStat("Errors", "3", badge = "New", color = UColor.Error)
                UStat("Temperature", "71 °C", badge = "High", color = UColor.Warning, icon = Lucide.Thermometer)
            }
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("uptime").role("group").name("Uptime: 14 days")
            expect("errors").role("group").name("Errors: 3 (New)")
        },
    ) {
        Samples {
            SampleRow("named group: label, value and badge") {
                UStat("Uptime", "14 days", modifier = Modifier.testTag("uptime"))
                UStat("Errors", "3", badge = "New", color = UColor.Error, modifier = Modifier.testTag("errors"))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("with a meter in the content slot") {
                UStat(
                    label = "Memory",
                    value = "12.4 GB",
                    icon = Lucide.MemoryStick,
                    description = "Of 32 GB, last hour",
                    badge = "Normal",
                    color = UColor.Success,
                    content = { UMeter(0.39f, accessibleLabel = "Memory use", modifier = Modifier.hExpand()) },
                )
            }
            SampleRow("with a sparkline in the content slot") {
                UStat(
                    label = "Network",
                    value = "1.4 MB/s",
                    icon = Lucide.ArrowDown,
                    description = "Last minute",
                    content = {
                        USparkline(series, accessibleLabel = "Download over the last minute", width = 200, height = 36)
                    },
                )
            }
            SampleRow("defaults from the theme: UThemeConfig(UStatDefaults(…))") {
                UTheme(config = UThemeConfig(UStatDefaults(color = UColor.Info))) {
                    UStat("Users", "1 204", badge = "Live")
                }
            }
        }
    }
}
