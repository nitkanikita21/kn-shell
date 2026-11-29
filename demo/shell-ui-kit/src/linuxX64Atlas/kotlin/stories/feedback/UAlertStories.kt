package stories.feedback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.core.entry.MatrixView
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.width
import dev.knshell.compose.testTag
import dev.knshell.icons.lucide.Lucide
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.feedback.UAlert
import dev.knshell.uikit.core.UAction
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UVariant
import stories.support.OverlayStage
import stories.support.Samples

private val noop: () -> Unit = {}

val uAlertStories = group("UAlert", category = "Feedback") {
    docs(
        "A message in place. Error and Warning are announced at once, the others as a status." +
            "Tab walks the actions, then the close button; Enter or Space run them.",
    )

    val title by string("Update available")
    val description by string("Version 0.4 is ready to install.")
    val color by enum(UColor.Info)
    val variant by enum(UVariant.Soft)
    val closable by boolean(true)

    render { v ->
        UAlert(
            title = v[title],
            description = v[description].ifEmpty { null },
            modifier = Modifier.testTag("target"),
            color = v[color],
            variant = v[variant],
            onClose = if (v[closable]) noop else null,
        )
    }

    story("Playground")

    variants("Variants", view = MatrixView.Table) { axis(color); axis(variant) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "action",
    ) {
        Samples {
            UAlert(
                "No network",
                description = "Check the cable or Wi-Fi.",
                color = UColor.Error,
                variant = UVariant.Solid,
                actions = listOf(UAction("Retry", icon = Lucide.RefreshCw, testTag = "action", onClick = noop)),
                onClose = noop,
            )
        }
    }

    story(
        "Keyboard",
        play = Play {
            focus("first")
            press(Key.Enter)
            expect("count").text("Actions: 1")
            press(Key.Tab)
            expect("second").focused()
            // After the actions comes the close button.
            press(Key.Tab)
            press(Key.Enter)
            expectAbsent("alert")
            expect("result").text("Closed")
        },
    ) {
        var count by remember { mutableStateOf(0) }
        var shown by remember { mutableStateOf(true) }
        OverlayStage {
            Column(spacing = 8) {
                if (shown) {
                    UAlert(
                        "Update available",
                        description = "Version 0.4 is ready to install.",
                        modifier = Modifier.testTag("alert"),
                        actions = listOf(
                            UAction("Install", testTag = "first", onClick = { count++ }),
                            UAction("Later", testTag = "second", onClick = noop),
                        ),
                        onClose = { shown = false },
                    )
                }
                Label("Actions: $count", align = 0f, modifier = Modifier.testTag("count"))
                Label(if (shown) "Open" else "Closed", align = 0f, modifier = Modifier.testTag("result"))
            }
        }
    }

    story(
        "Accessibility",
        play = Play {
            expect("info").role("status").name("Update available")
                .description("Version 0.4 is ready to install.")
            expect("error").role("alert").name("No network")
        },
    ) {
        Samples {
            UAlert(
                "Update available",
                description = "Version 0.4 is ready to install.",
                modifier = Modifier.testTag("info"),
            )
            UAlert(
                "No network",
                color = UColor.Error,
                modifier = Modifier.testTag("error"),
            )
        }
    }

    story("Examples") {
        Samples {
            UAlert("Low on space", description = "2 GB left.", color = UColor.Warning, variant = UVariant.Outline)
            UAlert("Saved", description = "The settings are applied.", color = UColor.Success, variant = UVariant.Subtle)
        }
    }

    // Text longer than one line, so that a picture shows it wraps.
    story("Long text") {
        Column(modifier = Modifier.width(420)) {
            UAlert(
                "Low disk space, and this is a title that is longer than usual",
                description = "2 GB left. Free some space, or the update will not install and the system" +
                    "will remind you every day until there is enough room again.",
                color = UColor.Warning,
            )
        }
    }
}
