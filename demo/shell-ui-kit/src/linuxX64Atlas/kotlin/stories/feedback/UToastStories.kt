package stories.feedback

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
import dev.knshell.compose.Row
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.feedback.UPosition
import dev.knshell.uikit.components.feedback.UToast
import dev.knshell.uikit.components.feedback.UToastCard
import dev.knshell.uikit.components.feedback.UToastReply
import dev.knshell.uikit.components.feedback.UToasterHost
import dev.knshell.uikit.components.feedback.rememberUToaster
import dev.knshell.uikit.components.feedback.uToastShortcut
import dev.knshell.uikit.core.UAction
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.support.OverlayStage
import stories.support.SampleRow
import stories.support.Samples

private val noop: () -> Unit = {}

/** A window with buttons that add toasts, and the stack of [UToasterHost] in its corner. */
@Composable
private fun ToastStage(position: UPosition = UPosition.BottomEnd) {
    val toaster = rememberUToaster()
    Column(modifier = Modifier.uToastShortcut(toaster)) {
        OverlayStage {
            Row(spacing = 8) {
                UButton(
                    "Screenshot",
                    onClick = {
                        toaster.add(
                            UToast(
                                title = "Screenshot saved",
                                description = "~/Pictures/shot.png",
                                color = UColor.Success,
                                actions = listOf(UAction("Open", onClick = noop)),
                            ),
                        )
                    },
                    modifier = Modifier.testTag("add"),
                    color = UColor.Neutral,
                    variant = UVariant.Outline,
                )
                UButton(
                    "Error",
                    onClick = {
                        toaster.add(
                            UToast(
                                title = "Could not connect",
                                description = "Try again.",
                                color = UColor.Error,
                            ),
                        )
                    },
                    modifier = Modifier.testTag("add-error"),
                    color = UColor.Error,
                    variant = UVariant.Outline,
                )
                UButton("Clear", onClick = { toaster.clear() }, modifier = Modifier.testTag("clear"), variant = UVariant.Ghost)
            }
        }
        UToasterHost(toaster, position = position)
    }
}

val uToastStories = group("UToast", category = "Feedback") {
    docs(
        "A message that goes away. UToastCard is the card itself. UToasterHost stacks cards in a corner of the window." +
            "The timer stops under the pointer, with focus and while the reply field has text. Errors do not go away by themselves." +
            "F8 moves focus to the newest one; Escape on a card closes it.",
    )

    val title by string("Screenshot saved")
    val description by string("~/Pictures/shot.png")
    val color by enum(UColor.Success)
    val withIcon by boolean(true)
    val showBar by boolean(true)
    val closable by boolean(true)

    render { v ->
        UToastCard(
            title = v[title],
            description = v[description].ifEmpty { null },
            color = v[color],
            icon = if (v[withIcon]) Lucide.Info else null,
            progress = if (v[showBar]) 0.6f else null,
            onClose = if (v[closable]) noop else null,
            modifier = Modifier.testTag("target"),
        )
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "card",
    ) {
        Samples {
            SampleRow("a card counting down") {
                UToastCard(
                    title = "Chat · Design",
                    description = "Have a look at the new background",
                    icon = Lucide.Bell,
                    progress = 0.6f,
                    onClose = noop,
                    modifier = Modifier.testTag("card"),
                )
            }
        }
    }

    story("Reply") {
        Samples {
            SampleRow("reply: Enter sends, Escape returns focus to the card") {
                UToastCard(
                    title = "Chat · Design",
                    description = "Have a look at the new background",
                    icon = Lucide.Bell,
                    meta = { Label("14:02") },
                    reply = UToastReply(onSend = {}),
                    progress = 0.6f,
                    onClose = noop,
                )
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("card")
            press(Key.Escape)
            expectAbsent("card")
        },
    ) {
        var shown by remember { mutableStateOf(true) }
        OverlayStage {
            if (shown) {
                UToastCard(
                    title = "Screenshot saved",
                    description = "~/Pictures/shot.png",
                    color = UColor.Success,
                    icon = Lucide.CircleCheck,
                    onClose = { shown = false },
                    modifier = Modifier.testTag("card"),
                )
            }
        }
    }

    story(
        "Stack keyboard",
        play = Play {
            click("add")
            click("add-error")
            focus("add-error")
            press(Key.F8)
            expect("uToast-2").focused()
            press(Key.Escape)
            expectAbsent("uToast-2")
            focus("add")
            press(Key.F8)
            expect("uToast-1").focused()
            press(Key.Escape)
            expectAbsent("uToast-1")
        },
    ) {
        ToastStage()
    }

    story(
        "Stack",
        play = Play {
            click("add")
            click("add-error")
            snapshot("stack")
        },
    ) {
        ToastStage(position = UPosition.TopCenter)
    }

    story(
        "Accessibility",
        play = Play {
            click("add")
            expect("uToast-1").role("status").name("Screenshot saved").description("~/Pictures/shot.png")
            click("add-error")
            expect("uToast-2").role("alert").name("Could not connect")
        },
    ) {
        ToastStage()
    }

    story("Examples") {
        Samples {
            SampleRow("a message with an avatar, an action and a countdown") {
                UToastCard(
                    title = "Mail",
                    description = "3 new messages",
                    leading = { Label("M") },
                    meta = { Label("13:48") },
                    actions = listOf(
                        UAction("Open", onClick = noop),
                        UAction("Mark as read", onClick = noop),
                    ),
                    progress = 0.4f,
                    onClose = noop,
                )
            }
        }
    }
}
