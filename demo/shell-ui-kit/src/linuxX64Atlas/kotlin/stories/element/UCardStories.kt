package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.semiBold
import dev.knshell.compose.testTag
import dev.knshell.compose.width
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UCard
import dev.knshell.uikit.components.element.UCardDefaults
import dev.knshell.uikit.components.element.UCardVariant
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uCardStories = group("UCard", category = "Element") {
    docs(
        "A raised surface for related content, with an optional header and footer." +
            "Not interactive; with a name it becomes a named group.",
    )

    val text by string("Connected to “home-5G”.")
    val variant by enum(UCardVariant.Outline)
    val named by boolean(false)

    render { v ->
        UCard(
            modifier = Modifier.width(260).testTag("target"),
            variant = v[variant],
            accessibleLabel = if (v[named]) "Network" else null,
        ) {
            Label(v[text], wrap = true, align = 0f)
        }
    }

    story("Playground")

    variants("Variants") { axis(variant) }

    story(
        "Accessibility",
        play = Play {
            expect("named").role("group").name("Network")
        },
    ) {
        SampleRow("with a name: a named group") {
            UCard(modifier = Modifier.width(260).testTag("named"), accessibleLabel = "Network") {
                Label("Connected to “home-5G”.", wrap = true, align = 0f)
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("header, content and footer") {
                UCard(
                    modifier = Modifier.width(260),
                    header = { Label("Network", align = 0f, modifier = Modifier.semiBold()) },
                    footer = { UButton("Configure", onClick = {}, color = UColor.Neutral, variant = UVariant.Soft, size = USize.Sm) },
                ) {
                    Label("Connected to “home-5G”.", wrap = true, align = 0f)
                }
            }
            SampleRow("variants: outline, soft, subtle") {
                UCard(modifier = Modifier.width(160), variant = UCardVariant.Outline) { Label("Outline", wrap = true, align = 0f) }
                UCard(modifier = Modifier.width(160), variant = UCardVariant.Soft) { Label("Soft", wrap = true, align = 0f) }
                UCard(modifier = Modifier.width(160), variant = UCardVariant.Subtle) { Label("Subtle", wrap = true, align = 0f) }
            }
            SampleRow("defaults from the theme: UThemeConfig(UCardDefaults(…))") {
                UTheme(config = UThemeConfig(UCardDefaults(variant = UCardVariant.Subtle))) {
                    UCard(modifier = Modifier.width(160)) { Label("By default", wrap = true, align = 0f) }
                }
            }
        }
    }
}
