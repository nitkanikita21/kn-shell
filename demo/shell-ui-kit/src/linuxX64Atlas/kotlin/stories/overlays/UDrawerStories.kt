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
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.components.overlays.UDrawer
import dev.knshell.uikit.components.overlays.UDrawerSide
import dev.knshell.uikit.components.overlays.UDrawerUi
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.support.OverlayStage
import stories.support.SampleRow
import stories.support.Samples

/** A button that opens a drawer with a field and two footer actions. The last save is shown under it. */
@Composable
private fun SampleDrawer(side: UDrawerSide = UDrawerSide.Right) {
    var open by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf("—") }
    OverlayStage {
        UButton(
            "Open drawer",
            onClick = { open = true },
            modifier = Modifier.testTag("open"),
            color = UColor.Neutral,
            variant = UVariant.Outline,
        )
        Label("Saved: $saved", align = 0f, modifier = Modifier.testTag("result"))
        UDrawer(
            open = open,
            onOpenChange = { open = it },
            title = "Edit profile",
            description = "Changes apply after saving.",
            side = side,
            size = 280,
            modifier = Modifier.testTag("drawer"),
            ui = UDrawerUi(overlay = Modifier.testTag("scrim")),
            footer = {
                UButton(
                    "Cancel",
                    onClick = { open = false },
                    modifier = Modifier.testTag("cancel"),
                    color = UColor.Neutral,
                    variant = UVariant.Outline,
                )
                UButton(
                    "Save",
                    onClick = {
                        saved = name
                        open = false
                    },
                    modifier = Modifier.testTag("save"),
                )
            },
        ) {
            UInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "Name",
                accessibleLabel = "Name",
                modifier = Modifier.testTag("name"),
            )
        }
    }
}

val uDrawerStories = group("UDrawer", category = "Overlays") {
    docs(
        "A panel attached to one edge of the window over a dimmed backdrop. Tab stays inside it, Escape and a click on the" +
            " backdrop close it, and the focus goes back to the button that opened it.",
    )

    val side by enum(UDrawerSide.Right)

    render { v -> SampleDrawer(side = v[side]) }

    story("Playground")

    story(
        "Open right",
        play = Play {
            click("open")
            expect("drawer").role("dialog")
            snapshot("open")
        },
    ) {
        SampleDrawer(side = UDrawerSide.Right)
    }

    story(
        "Open left",
        play = Play {
            click("open")
            expect("drawer").role("dialog")
            snapshot("open")
        },
    ) {
        SampleDrawer(side = UDrawerSide.Left)
    }

    story(
        "Open bottom",
        play = Play {
            click("open")
            expect("drawer").role("dialog")
            snapshot("open")
        },
    ) {
        SampleDrawer(side = UDrawerSide.Bottom)
    }

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "open") {
        Samples {
            SampleRow("closed, focused and hovered") {
                SampleDrawer()
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("open")
            press(Key.Enter)
            expect("drawer").role("dialog")
            // The first control is the close button, which has no tag; Tab goes on through the fields and
            // the footer, and wraps around inside the drawer.
            expect("name").focused(false)
            press(Key.Tab)
            expect("name").focused()
            press(Key.Tab)
            expect("cancel").focused()
            press(Key.Tab)
            expect("save").focused()
            press(Key.Tab)
            expect("name").focused(false)
            expect("cancel").focused(false)
            expect("save").focused(false)
            press(Key.Escape)
            expectAbsent("drawer")
            expect("open").focused()
        },
    ) {
        SampleDrawer()
    }

    story(
        "Dismiss",
        play = Play {
            focus("open")
            press(Key.Enter)
            expect("drawer")
            // A click on the backdrop closes it.
            click("scrim")
            expectAbsent("drawer")
            // The footer's Save stores the name and closes.
            press(Key.Enter)
            expect("drawer")
            focus("name")
            type("Ada")
            expect("name").text("Ada")
            click("save")
            expectAbsent("drawer")
            expect("result").text("Saved: Ada")
        },
    ) {
        SampleDrawer()
    }

    story(
        "Accessibility",
        play = Play {
            focus("open")
            press(Key.Enter)
            expect("drawer").role("dialog").name("Edit profile").description("Changes apply after saving.")
        },
    ) {
        SampleDrawer()
    }
}
