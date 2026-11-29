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
import dev.knshell.uikit.components.overlays.UCommand
import dev.knshell.uikit.components.overlays.UCommandGroup
import dev.knshell.uikit.components.overlays.UCommandPalette
import dev.knshell.uikit.components.overlays.UCommandPaletteDefaults
import dev.knshell.uikit.components.overlays.UCommandPaletteUi
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.OverlayStage

private val commands = listOf(
    UCommandGroup(
        "File",
        listOf(
            UCommand("new", "New window", icon = Lucide.Plus, hint = "Ctrl+N", keywords = listOf("create", "tab")),
            UCommand("open", "Open file", icon = Lucide.Copy, hint = "Ctrl+O", keywords = listOf("load")),
            UCommand("save", "Save", icon = Lucide.Check, hint = "Ctrl+S"),
        ),
    ),
    UCommandGroup(
        "View",
        listOf(
            UCommand("dark", "Use dark theme", icon = Lucide.Moon, keywords = listOf("appearance", "night")),
            UCommand("light", "Use light theme", icon = Lucide.Sun, keywords = listOf("appearance", "day")),
            UCommand("sound", "Open sound settings", icon = Lucide.Volume2, keywords = listOf("audio", "speaker")),
        ),
    ),
    UCommandGroup(
        "Session",
        listOf(
            UCommand("lock", "Lock screen", icon = Lucide.Lock),
            UCommand("logout", "Log out", icon = Lucide.LogOut, keywords = listOf("sign out", "exit")),
        ),
    ),
)

/**
 * A button that opens the palette over [commands]; the last command run is shown under it. Only a
 * [tagged] palette carries test tags, which must be unique within a story.
 */
@Composable
private fun SamplePalette(
    startOpen: Boolean = false,
    placeholder: String = "Type a command...",
    tagged: Boolean = true,
) {
    var open by remember { mutableStateOf(startOpen) }
    var result by remember { mutableStateOf("none") }
    OverlayStage {
        UButton("Open", onClick = { open = true }, modifier = Modifier.testTag("trigger"))
        Label("Ran: $result", align = 0f, modifier = Modifier.testTag("result"))
    }
    UCommandPalette(
        open = open,
        onOpenChange = { open = it },
        groups = commands,
        onRun = { result = it.label },
        placeholder = placeholder,
        ui = if (tagged) {
            UCommandPaletteUi(
                dialog = Modifier.testTag("dialog"),
                search = Modifier.testTag("field"),
                list = Modifier.testTag("list"),
            )
        } else {
            UCommandPaletteUi()
        },
    )
}

val uCommandPaletteStories = group("UCommandPalette", category = "Overlays") {
    docs(
        "A dialog to find a command by typing part of its name, in groups. The field has the focus; " +
            "Up and Down move the highlight through the results, Enter runs it, Escape closes.",
    )

    val placeholder by string("Type a command...")

    render { v -> SamplePalette(placeholder = v[placeholder]) }

    story("Playground")

    story("Open") { SamplePalette(startOpen = true) }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "trigger") {
        SamplePalette()
    }

    story(
        "Keyboard",
        play = Play {
            focus("trigger")
            press(Key.Enter)
            expect("dialog").role("dialog")
            expect("field").focused()
            snapshot("open", "list")
            // The search narrows the list; Enter runs the first result.
            type("dark")
            expect("list").role("listbox")
            press(Key.Enter)
            expectAbsent("dialog")
            expect("result").text("Ran: Use dark theme")
            // The focus goes back to the trigger; a new opening starts with an empty query, so Up
            // wraps from the first command to the last.
            expect("trigger").focused()
            press(Key.Enter)
            expect("field").focused()
            press(Key.Up)
            press(Key.Enter)
            expectAbsent("dialog")
            expect("result").text("Ran: Log out")
            // Escape closes without running anything.
            press(Key.Enter)
            press(Key.Escape)
            expectAbsent("dialog")
            expect("result").text("Ran: Log out")
        },
    ) {
        SamplePalette()
    }

    story(
        "Accessibility",
        play = Play {
            click("trigger")
            expect("dialog").role("dialog").name("Command palette").state("modal", "true")
            expect("field").role("combobox").name("Search commands").expanded(true)
            expect("list").role("listbox").name("Command palette")
        },
    ) {
        SamplePalette()
    }

    story("Examples") {
        UTheme(config = UThemeConfig(UCommandPaletteDefaults(label = "Go to", placeholder = "Jump to a page..."))) {
            SamplePalette(placeholder = "Jump to a page...")
        }
    }
}
