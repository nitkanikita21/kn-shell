package stories.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.compose.width
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.navigation.UListItem
import dev.knshell.uikit.components.navigation.UListbox
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import stories.support.SampleRow
import stories.support.Samples

/** Four enabled rows and one disabled, in the order the keys walk them. */
private val devices = listOf(
    UListItem("wifi", "Wi-Fi", subtitle = "Home network", icon = Lucide.Wifi, trailing = "On"),
    UListItem("bluetooth", "Bluetooth", subtitle = "Two devices", icon = Lucide.Bluetooth),
    UListItem("vpn", "VPN", subtitle = "Not configured", icon = Lucide.Lock, disabled = true),
    UListItem("display", "Display", icon = Lucide.Monitor, trailing = "1920 × 1080"),
    UListItem("sound", "Sound", icon = Lucide.Volume2),
    UListItem("night", "Night light", icon = Lucide.Moon),
)

/** A listbox that keeps its own selection, starting at [initial]. */
@Composable
private fun SampleListbox(
    initial: String? = "wifi",
    color: UColor = UColor.Primary,
    size: USize = USize.Md,
    listModifier: Modifier = Modifier,
) {
    var selected by remember { mutableStateOf(initial) }
    UListbox(
        items = devices,
        selected = selected,
        onSelect = { selected = it },
        accessibleLabel = "Device",
        modifier = listModifier.width(320),
        color = color,
        size = size,
    )
}

/** The keyboard sample: a button before the list to focus from, the result after it, and a button after. */
@Composable
private fun KeyboardSample() {
    var selected by remember { mutableStateOf<String?>("wifi") }
    Column(spacing = 8, modifier = Modifier.width(320)) {
        UButton("Before", onClick = {}, modifier = Modifier.testTag("before"))
        UListbox(
            items = devices,
            selected = selected,
            onSelect = { selected = it },
            accessibleLabel = "Device",
            modifier = Modifier.testTag("list"),
        )
        Label(
            "Selected: ${devices.firstOrNull { it.value == selected }?.title ?: "nothing"}",
            align = 0f,
            modifier = Modifier.testTag("result"),
        )
        UButton("After", onClick = {}, modifier = Modifier.testTag("after"))
    }
}

val uListboxStories = group("UListbox", category = "Navigation") {
    docs(
        "A list of rows with one value selected. One Tab stop, on the selected row. Up and Down move the focus " +
            "without selecting, Home and End go to the ends, Enter, Space and a click select, and a letter " +
            "jumps to the next title that starts with it.",
    )

    val color by enum(UColor.Primary)
    val size by enum(USize.Md)

    render { v ->
        SampleListbox(color = v[color], size = v[size])
    }

    story("Playground")

    variants("Colors") { axis(color) }

    variants("Sizes") { axis(size) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "field",
    ) {
        Samples {
            SampleRow("a selected row, the focus on it") {
                SampleListbox(listModifier = Modifier.testTag("field"))
            }
            SampleRow("nothing selected, the focus on the first row") {
                SampleListbox(initial = null)
            }
            SampleRow("Success colour, Sm size") {
                SampleListbox(color = UColor.Success, size = USize.Sm)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("before")
            press(Key.Tab)
            // The one Tab stop is the selected row.
            expect("result").text("Selected: Wi-Fi")
            // Down moves the focus and does not select.
            press(Key.Down)
            expect("result").text("Selected: Wi-Fi")
            press(Key.Enter)
            expect("result").text("Selected: Bluetooth")
            // The disabled row is skipped.
            press(Key.Down)
            press(Key.Space)
            expect("result").text("Selected: Display")
            press(Key.End)
            press(Key.Enter)
            expect("result").text("Selected: Night light")
            // Home goes to the first row; Up does not wrap around to the last.
            press(Key.Home)
            press(Key.Up)
            press(Key.Enter)
            expect("result").text("Selected: Wi-Fi")
            // A letter jumps to the title that starts with it.
            type("s")
            press(Key.Enter)
            expect("result").text("Selected: Sound")
            // The list is one Tab stop: Tab leaves it.
            press(Key.Tab)
            expect("after").focused()
        },
    ) {
        KeyboardSample()
    }

    story(
        "Accessibility",
        play = Play {
            expect("list").role("listbox").name("Device")
        },
    ) {
        SampleListbox(listModifier = Modifier.testTag("list"))
    }

    story("Examples") {
        var selected by remember { mutableStateOf<String?>("sound") }
        Samples {
            SampleRow("chosen from outside") {
                UButton("Pick Display", onClick = { selected = "display" })
            }
            UListbox(
                items = devices,
                selected = selected,
                onSelect = { selected = it },
                accessibleLabel = "Device",
                modifier = Modifier.width(320),
            )
        }
    }
}
