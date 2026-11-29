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
import dev.knshell.uikit.components.overlays.UContextMenu
import dev.knshell.uikit.components.overlays.UDropdownMenuUi
import dev.knshell.uikit.components.overlays.UMenuItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.support.OverlayStage
import stories.support.SampleRow
import stories.support.Samples

/** A row with a context menu: open it with the Menu key or Shift+F10, the result is shown under it. */
@Composable
private fun SampleContext(label: String = "Row") {
    var result by remember { mutableStateOf("—") }
    val items = listOf(
        listOf(
            UMenuItem("Open", onSelect = { result = "open" }, icon = Lucide.User, testTag = "open"),
            UMenuItem("Rename", onSelect = { result = "rename" }, icon = Lucide.Pencil, testTag = "rename"),
            UMenuItem("Copy", onSelect = {}, icon = Lucide.Copy, disabled = true, testTag = "copy"),
        ),
        listOf(
            UMenuItem("Delete", onSelect = { result = "delete" }, color = UColor.Error, testTag = "delete"),
        ),
    )
    OverlayStage {
        UContextMenu(
            items = items,
            accessibleLabel = "Row actions",
            ui = UDropdownMenuUi(surface = Modifier.testTag("menu")),
            content = { trigger ->
                UButton(
                    label,
                    onClick = trigger.onClick,
                    modifier = Modifier.testTag("area").then(trigger.modifier),
                    color = UColor.Neutral,
                    variant = UVariant.Outline,
                )
            },
        )
        Label("Choice: $result", align = 0f, modifier = Modifier.testTag("result"))
    }
}

val uContextMenuStories = group("UContextMenu", category = "Overlays") {
    docs(
        "A menu of actions at the content it is set on. The Menu key and Shift+F10 open it while the content has the focus," +
            " and a secondary mouse click does too. The keys inside it are those of UDropdownMenu; Escape or Tab closes it.",
    )

    val label by string("Row")

    render { v -> SampleContext(label = v[label]) }

    story("Playground")

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "area") {
        Samples {
            SampleRow("closed, focused and hovered") {
                SampleContext()
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("area")
            press(Key.Menu)
            // The menu opens on its first item.
            expect("open").focused()
            snapshot("open", "menu")
            press(Key.Down)
            expect("rename").focused()
            // The disabled item is skipped.
            press(Key.Down)
            expect("delete").focused()
            press(Key.Home)
            expect("open").focused()
            // Escape closes it and gives the focus back to the content.
            press(Key.Escape)
            expectAbsent("open")
            expect("area").focused()
            // Shift+F10 opens it too; Enter on an item chooses it and closes the menu.
            press(Key.F10, shift = true)
            expect("open").focused()
            press(Key.Enter)
            expectAbsent("open")
            expect("result").text("Choice: open")
            // Tab closes the menu and moves the focus on from the content.
            focus("area")
            press(Key.Menu)
            expect("open").focused()
            press(Key.Tab)
            expectAbsent("open")
        },
    ) {
        SampleContext()
    }

    story(
        "Accessibility",
        play = Play {
            expect("area").expanded(false)
            focus("area")
            press(Key.Menu)
            expect("area").expanded()
            expect("open").role("menuitem").name("Open")
            expect("copy").enabled(false)
            expect("delete").role("menuitem").name("Delete")
        },
    ) {
        SampleContext()
    }
}
