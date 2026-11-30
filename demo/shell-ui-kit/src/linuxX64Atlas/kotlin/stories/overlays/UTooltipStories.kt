package stories.overlays

import androidx.compose.runtime.Composable
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.components.overlays.UTooltipUi
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import dev.knshell.uikit.components.overlays.UTooltipDefaults
import stories.support.OverlayStage
import stories.support.SampleRow
import stories.support.Samples

/** A copy button with a tooltip, followed by a second button to move the focus past it. */
@Composable
private fun SampleTooltip(
    text: String,
    kbds: List<String> = emptyList(),
    delayMs: Int = 500,
    side: USide = USide.Top,
) {
    OverlayStage {
        Row(spacing = 8) {
            UTooltip(
                text,
                kbds = kbds,
                delayMs = delayMs,
                side = side,
                ui = UTooltipUi(bubble = Modifier.testTag("tip")),
                trigger = { trigger ->
                    UButton(
                        onClick = trigger.onClick,
                        modifier = Modifier.testTag("trigger").then(trigger.modifier),
                        color = UColor.Neutral,
                        variant = UVariant.Outline,
                        leadingIcon = Lucide.Copy,
                        accessibleLabel = "Copy",
                    )
                },
            )
            UButton(
                "Next",
                onClick = {},
                modifier = Modifier.testTag("next"),
                color = UColor.Neutral,
                variant = UVariant.Outline,
            )
        }
    }
}

val uTooltipStories = group("UTooltip", category = "Overlays") {
    docs(
        "A hint about an element. It opens at once when the element takes focus, and after a delay when" +
            "the pointer rests on it. Escape, a click, or focus or pointer leaving hide it. The text becomes the element's description.",
    )

    val text by string("Copy")
    val withKeys by boolean(true)
    val side by enum(USide.Top)
    val delay by int(500, 0..2000)

    render { v ->
        SampleTooltip(
            text = v[text],
            kbds = if (v[withKeys]) listOf("Ctrl", "C") else emptyList(),
            delayMs = v[delay],
            side = v[side],
        )
    }

    story("Playground")

    story("States", states = listOf(InteractionState.Hover, InteractionState.Focus), stateTarget = "trigger") {
        Samples {
            SampleRow("a button with a hint, focused and hovered") {
                SampleTooltip("Copy", kbds = listOf("Ctrl", "C"), delayMs = 0)
            }
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("trigger")
            expect("tip").role("tooltip")
            snapshot("open", "tip")
            // Escape hides it and keeps the focus.
            press(Key.Escape)
            expectAbsent("tip")
            expect("trigger").focused()
            press(Key.Tab)
            expect("next").focused()
            expectAbsent("tip")
            press(Key.Tab, shift = true)
            expect("trigger").focused()
            expect("tip").role("tooltip")
            // A click hides it too.
            click("trigger")
            expectAbsent("tip")
        },
    ) {
        SampleTooltip("Copy", kbds = listOf("Ctrl", "C"))
    }

    story(
        "Accessibility",
        play = Play {
            focus("trigger")
            expect("trigger").role("button").name("Copy").description("Copy")
            expect("tip").role("tooltip")
        },
    ) {
        SampleTooltip("Copy")
    }

    story(
        "Names an icon button",
        play = Play {
            // Without a label of its own the button takes the text of the tooltip as its name,
            expect("icon").role("button").name("Paste").description(null)
            // and a button that has a name keeps it, with the tooltip as its description.
            expect("named").name("Copy the link").description("Copy")
        },
    ) {
        SampleRow("an icon button needs no accessibleLabel inside a tooltip") {
            UTooltip("Paste") { trigger ->
                UButton(
                    onClick = trigger.onClick,
                    modifier = Modifier.testTag("icon").then(trigger.modifier),
                    leadingIcon = Lucide.Clipboard,
                )
            }
            UTooltip("Copy") { trigger ->
                UButton(
                    onClick = trigger.onClick,
                    modifier = Modifier.testTag("named").then(trigger.modifier),
                    leadingIcon = Lucide.Copy,
                    accessibleLabel = "Copy the link",
                )
            }
        }
    }

    story("Examples") {
        Samples {
            SampleRow("below, no delay, with keys") {
                SampleTooltip("Save the file", kbds = listOf("Ctrl", "S"), delayMs = 0, side = USide.Bottom)
            }
            SampleRow("defaults from the theme: UThemeConfig(UTooltipDefaults(…))") {
                UTheme(config = UThemeConfig(UTooltipDefaults(side = USide.Bottom, delayMs = 200))) {
                    UTooltip(
                        "The theme sets the side and the delay",
                        trigger = { trigger ->
                            UButton(
                                onClick = trigger.onClick,
                                modifier = trigger.modifier,
                                color = UColor.Neutral,
                                variant = UVariant.Outline,
                                leadingIcon = Lucide.Info,
                                accessibleLabel = "Hint",
                            )
                        },
                    )
                }
            }
        }
    }
}
