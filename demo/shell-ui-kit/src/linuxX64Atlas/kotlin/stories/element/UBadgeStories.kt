package stories.element

import dev.knshell.atlas.core.entry.MatrixView
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.element.UBadgeDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uBadgeStories = group("UBadge", category = "Element") {
    docs("A short status mark or counter. Not interactive; a screen reader hears its text.")

    val label by string("New")
    val color by enum(UColor.Primary)
    val variant by enum(UVariant.Soft)
    val size by enum(USize.Md)

    render { v ->
        UBadge(
            v[label],
            modifier = Modifier.testTag("target"),
            color = v[color],
            variant = v[variant],
            size = v[size],
        )
    }

    story("Playground")

    variants("Variants", view = MatrixView.Table) { axis(color); axis(variant) }

    variants("Sizes") { axis(size) }

    story(
        "Accessibility",
        play = Play {
            expect("new").name("New")
            expect("count").name("12")
        },
    ) {
        SampleRow("name = the text of the badge") {
            UBadge("New", modifier = Modifier.testTag("new"))
            UBadge("12", modifier = Modifier.testTag("count"), color = UColor.Error, variant = UVariant.Solid)
        }
    }

    story(
        "More content",
        play = Play {
            // What the slot shows is not read; the accessible label says it all.
            expect("gpus").name("GPU 42%, second GPU 3%")
        },
    ) {
        SampleRow("a second, quieter value after the label") {
            val muted = UTheme.tokens.colors.mutedForeground
            UBadge(
                "42%",
                modifier = Modifier.testTag("gpus"),
                variant = UVariant.Subtle,
                leadingIcon = Lucide.Gpu,
                accessibleLabel = "GPU 42%, second GPU 3%",
            ) {
                Label("·", modifier = Modifier.uTextColor(muted))
                Label("3%", modifier = Modifier.uFont(11).uTextColor(muted))
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("with an icon") {
                UBadge("Online", color = UColor.Success, leadingIcon = Lucide.Check)
                UBadge("Attention", color = UColor.Warning, variant = UVariant.Outline, leadingIcon = Lucide.Info)
            }
            SampleRow("defaults from the theme: UThemeConfig(UBadgeDefaults(…))") {
                UTheme(config = UThemeConfig(UBadgeDefaults(variant = UVariant.Solid))) {
                    UBadge("New")
                    UBadge("Important", color = UColor.Warning)
                }
            }
        }
    }
}
