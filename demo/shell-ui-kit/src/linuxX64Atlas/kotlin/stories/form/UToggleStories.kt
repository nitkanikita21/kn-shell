package stories.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Align
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.testTag
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.form.UToggle
import dev.knshell.uikit.components.form.UToggleDefaults
import dev.knshell.uikit.components.form.UToggleTile
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

/** A toggle that keeps its own state, starting at [initial]; the state is written in a label. */
@Composable
private fun SampleToggle(
    initial: Boolean = false,
    label: String? = "Bold",
    icon: IconRef? = null,
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    disabled: Boolean = false,
    accessibleLabel: String? = null,
    tagged: Boolean = true,
) {
    var pressed by remember { mutableStateOf(initial) }
    // As tall as its content: beside a tile the row must not stretch the toggle.
    Row(spacing = 8, modifier = Modifier.align(v = Align.Center)) {
        UToggle(
            pressed = pressed,
            onPressedChange = { pressed = it },
            label = label,
            icon = icon,
            color = color,
            size = size,
            disabled = disabled,
            accessibleLabel = accessibleLabel,
            modifier = if (tagged) Modifier.testTag("toggle") else Modifier,
        )
        Label(
            if (pressed) "On" else "Off",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("state") else Modifier,
        )
    }
}

/** A tile that keeps its own state, starting at [initial]. */
@Composable
private fun SampleTile(initial: Boolean = false, tagged: Boolean = true) {
    var pressed by remember { mutableStateOf(initial) }
    UToggleTile(
        pressed = pressed,
        onPressedChange = { pressed = it },
        title = "Wi-Fi",
        state = if (pressed) "on" else "off",
        icon = Lucide.Wifi,
        modifier = if (tagged) Modifier.testTag("tile") else Modifier,
    )
}

val uToggleStories = group("UToggle", category = "Form") {
    docs(
        "A button that stays pressed. Enter, Space and a click flip it, and it is announced as pressed or " +
            "not. Pressed it is solid in the colour, released a soft neutral. UToggleTile is a large toggle " +
            "with a title and a state.",
    )

    val label by string("Bold")
    val color by enum(UColor.Primary)
    val size by enum(USize.Md)
    val disabled by boolean(false)
    val pressed by boolean(false)

    render { v ->
        SampleToggle(
            initial = v[pressed],
            label = v[label],
            color = v[color],
            size = v[size],
            disabled = v[disabled],
        )
    }

    story("Playground")

    variants("Colors") { axis(color); axis(pressed) }

    variants("Sizes") { axis(size) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "toggle") {
        Samples {
            SampleRow("released, pressed, disabled") {
                SampleToggle()
                SampleToggle(initial = true, tagged = false)
                SampleToggle(disabled = true, tagged = false, label = "Italic")
            }
            SampleRow("with an icon, pressed colour Success") {
                SampleToggle(label = "Pinned", icon = Lucide.Bookmark, initial = true, color = UColor.Success, tagged = false)
                SampleTile(initial = true, tagged = false)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("toggle")
            expect("toggle").focused().state("pressed", "false")
            press(Key.Enter)
            expect("toggle").state("pressed", "true")
            expect("state").text("On")
            press(Key.Space)
            expect("toggle").state("pressed", "false")
            expect("state").text("Off")
        },
    ) {
        SampleToggle()
    }

    story(
        "Tile",
        play = Play {
            focus("tile")
            expect("tile").focused().name("Wi-Fi: off").state("pressed", "false")
            press(Key.Enter)
            expect("tile").name("Wi-Fi: on").state("pressed", "true")
            press(Key.Space)
            expect("tile").name("Wi-Fi: off").state("pressed", "false")
        },
    ) {
        SampleTile()
    }

    story(
        "Accessibility",
        play = Play {
            expect("toggle").role("button").name("Bold").state("pressed", "false")
            click("toggle")
            expect("toggle").state("pressed", "true")
            expect("state").text("On")
            expect("disabled").role("button").state("disabled", "true").enabled(false)
        },
    ) {
        Samples {
            SampleToggle()
            UToggle(
                pressed = true,
                onPressedChange = {},
                label = null,
                icon = Lucide.Bell,
                disabled = true,
                accessibleLabel = "Mute",
                modifier = Modifier.testTag("disabled"),
            )
        }
    }

    story("Examples") {
        var pinned by remember { mutableStateOf(true) }
        Samples {
            SampleRow("state from outside") {
                UButton("Pin all", onClick = { pinned = true })
                UToggle(pressed = pinned, onPressedChange = { pinned = it }, label = "Pinned")
            }
            SampleRow("icon only: accessibleLabel names it") {
                UToggle(
                    pressed = pinned,
                    onPressedChange = { pinned = it },
                    icon = Lucide.Bell,
                    accessibleLabel = "Notifications",
                )
            }
            SampleRow("defaults from the theme: UThemeConfig(UToggleDefaults(…))") {
                UTheme(config = UThemeConfig(UToggleDefaults(color = UColor.Success))) {
                    UToggle(pressed = pinned, onPressedChange = { pinned = it }, label = "Saved")
                }
            }
        }
    }
}
