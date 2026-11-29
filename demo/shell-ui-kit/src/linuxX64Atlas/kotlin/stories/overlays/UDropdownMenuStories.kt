package stories.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.overlays.UDropdownMenu
import dev.knshell.uikit.components.overlays.UDropdownMenuDefaults
import dev.knshell.uikit.components.overlays.UDropdownMenuUi
import dev.knshell.uikit.components.overlays.uDropdownMenuDefaults
import dev.knshell.uikit.components.overlays.UMenuItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.OverlayStage
import stories.support.SampleRow
import stories.support.Samples

/** A menu whose "Share" item opens a submenu, and whose "More" item opens one more level. */
@Composable
private fun SubmenuMenu() {
    var result by remember { mutableStateOf("—") }
    val items = listOf(
        listOf(
            UMenuItem(
                "Share",
                onSelect = {},
                testTag = "share",
                submenu = listOf(
                    listOf(
                        UMenuItem("Email", onSelect = { result = "email" }, testTag = "email"),
                        UMenuItem("Link", onSelect = { result = "link" }, testTag = "link"),
                        UMenuItem(
                            "More",
                            onSelect = {},
                            testTag = "more",
                            submenu = listOf(
                                listOf(UMenuItem("Slack", onSelect = { result = "slack" }, testTag = "slack")),
                            ),
                        ),
                    ),
                ),
            ),
            UMenuItem("Edit", onSelect = { result = "editing" }, icon = Lucide.Pencil, testTag = "edit"),
        ),
        listOf(
            UMenuItem("Log out", onSelect = { result = "logout" }, icon = Lucide.LogOut, color = UColor.Error, testTag = "logout"),
        ),
    )
    OverlayStage {
        UDropdownMenu(
            items = items,
            trigger = { trigger ->
                UButton(
                    "Actions",
                    onClick = trigger.onClick,
                    modifier = Modifier.testTag("trigger").then(trigger.modifier),
                    color = UColor.Neutral,
                    variant = UVariant.Outline,
                    trailingIcon = Lucide.ChevronDown,
                )
            },
        )
        Label("Choice: $result", align = 0f, modifier = Modifier.testTag("result"))
    }
}

/** A menu of a profile: actions, a checkbox item and a destructive one. The last choice is shown under it. */
@Composable
private fun SampleMenu(
    label: String = "Profile",
    size: USize = USize.Md,
    side: USide? = null,
) {
    var result by remember { mutableStateOf("—") }
    var quiet by remember { mutableStateOf(false) }
    val items = listOf(
        listOf(
            UMenuItem("My profile", onSelect = { result = "profile" }, icon = Lucide.User, testTag = "profile"),
            UMenuItem(
                "Edit",
                onSelect = { result = "editing" },
                icon = Lucide.Pencil,
                kbds = listOf("Ctrl", "E"),
                testTag = "edit",
            ),
            UMenuItem("Copy ID", onSelect = {}, icon = Lucide.Copy, disabled = true, testTag = "copy"),
        ),
        listOf(
            UMenuItem(
                "Do not disturb",
                onSelect = { quiet = !quiet },
                checked = quiet,
                testTag = "quiet",
            ),
        ),
        listOf(
            UMenuItem(
                "Log out",
                onSelect = { result = "logout" },
                icon = Lucide.LogOut,
                color = UColor.Error,
                testTag = "logout",
            ),
        ),
    )
    OverlayStage {
        UDropdownMenu(
            items = items,
            // Without an explicit side the theme's defaults decide.
            side = side ?: uDropdownMenuDefaults().side,
            size = size,
            ui = UDropdownMenuUi(surface = Modifier.testTag("menu")),
            trigger = { trigger ->
                UButton(
                    label,
                    onClick = trigger.onClick,
                    modifier = Modifier.testTag("trigger").then(trigger.modifier),
                    color = UColor.Neutral,
                    variant = UVariant.Outline,
                    trailingIcon = Lucide.ChevronDown,
                )
            },
        )
        Label("Choice: $result", align = 0f, modifier = Modifier.testTag("result"))
    }
}

val uDropdownMenuStories = group("UDropdownMenu", category = "Overlays") {
    docs(
        "A list of actions by a button. The arrows move through the items in a circle, Home and End go to the first and last," +
            "letters jump to an item by name. Enter or Space run an item and close the menu; Escape closes it," +
            "Tab closes it and moves on from the button.",
    )

    val label by string("Profile")
    val side by enum(USide.Bottom)
    val size by enum(USize.Md)

    render { v -> SampleMenu(label = v[label], size = v[size], side = v[side]) }

    story("Playground")

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "trigger") {
        Samples {
            SampleRow("a menu button, focused and hovered") {
                SampleMenu()
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("trigger")
            press(Key.Down)
            expect("profile").focused()
            snapshot("open", "menu")
            press(Key.Down)
            expect("edit").focused()
            // The disabled item is skipped.
            press(Key.Down)
            expect("quiet").focused()
            press(Key.End)
            expect("logout").focused()
            // Around the end.
            press(Key.Down)
            expect("profile").focused()
            press(Key.Up)
            expect("logout").focused()
            press(Key.Home)
            expect("profile").focused()
            // Escape closes and gives the focus back to the trigger.
            press(Key.Escape)
            expectAbsent("menu")
            expect("trigger").focused()
            // Up on the trigger opens on the last item; Tab closes and moves on.
            press(Key.Up)
            expect("logout").focused()
            press(Key.Tab)
            expectAbsent("menu")
            // Enter on the trigger opens on the first item; Enter on it chooses and closes.
            focus("trigger")
            press(Key.Enter)
            expect("profile").focused()
            press(Key.Enter)
            expectAbsent("menu")
            expect("result").text("Choice: profile")
        },
    ) {
        SampleMenu()
    }

    story(
        "Accessibility",
        play = Play {
            expect("trigger").expanded(false)
            click("trigger")
            expect("trigger").expanded()
            expect("menu")
            expect("profile").role("menuitem").name("My profile")
            expect("copy").enabled(false)
            expect("quiet").role("menuitemcheckbox").checked("false")
            expect("logout").role("menuitem").name("Log out")
        },
    ) {
        SampleMenu()
    }

    story(
        "Submenu",
        play = Play {
            focus("trigger")
            press(Key.Down)
            expect("share").focused().expanded(false)
            // Right opens the submenu and focuses its first item; the parent says it is expanded.
            press(Key.Right)
            expect("email").focused()
            expect("share").expanded()
            press(Key.End)
            expect("more").focused()
            // A submenu of a submenu.
            press(Key.Right)
            expect("slack").focused()
            // Left closes only the innermost submenu and gives the focus back to its item.
            press(Key.Left)
            expectAbsent("slack")
            expect("more").focused()
            press(Key.Left)
            expectAbsent("email")
            expect("share").focused()
            // Escape closes a submenu and keeps the menu open.
            press(Key.Right)
            expect("email").focused()
            press(Key.Escape)
            expectAbsent("email")
            expect("share").focused().expanded(false)
            // Enter opens the submenu; Enter on an item chooses it and closes the whole menu.
            press(Key.Enter)
            expect("email").focused()
            press(Key.Enter)
            expectAbsent("share")
            expect("result").text("Choice: email")
        },
    ) {
        SubmenuMenu()
    }

    variants("Sides") { axis(side) }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UDropdownMenuDefaults(…))") {
                UTheme(config = UThemeConfig(UDropdownMenuDefaults(side = USide.Top))) {
                    SampleMenu(label = "From the top")
                }
            }
        }
    }
}
