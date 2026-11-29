package stories.element

import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UAvatar
import dev.knshell.uikit.components.element.UAvatarDefaults
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

val uAvatarStories = group("UAvatar", category = "Element") {
    docs("A picture of a person or an app. Without a picture it shows an icon or initials. Not interactive; its name is the person's name.")

    val name by string("Anna Bilyk")
    val size by enum(USize.Md)

    render { v ->
        UAvatar(v[name], modifier = Modifier.testTag("target"), size = v[size])
    }

    story("Playground")

    variants("Sizes") { axis(size) }

    story(
        "Accessibility",
        play = Play {
            expect("initials").role("img").name("Anna Bilyk")
            expect("icon").role("img").name("Guest")
        },
    ) {
        SampleRow("role img, name = the person's name") {
            UAvatar("Anna Bilyk", modifier = Modifier.testTag("initials"))
            UAvatar("Guest", modifier = Modifier.testTag("icon"), icon = Lucide.User)
        }
    }

    story("Examples") {
        Samples {
            SampleRow("initials: two letters at most") {
                UAvatar("Anna Bilyk")
                UAvatar("Alexander Peter Kovalenko")
            }
            SampleRow("an icon instead of initials") {
                UAvatar("Guest", icon = Lucide.User, size = USize.Lg)
            }
            SampleRow("defaults from the theme: UThemeConfig(UAvatarDefaults(…))") {
                UTheme(config = UThemeConfig(UAvatarDefaults(size = USize.Lg))) {
                    UAvatar("Anna Bilyk")
                }
            }
        }
    }
}
