package dev.knshell.app.core.config

import androidx.compose.runtime.Composable
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant

/** The red badge in the bar that shows the config file's problem; the message is in its tooltip. */
@Composable
fun ConfigProblemBadge(message: String) {
    UTooltip(text = message, side = USide.Bottom) { trigger ->
        UBadge(
            label = "⚠ config",
            color = UColor.Error,
            variant = UVariant.Subtle,
            modifier = trigger.modifier,
        )
    }
}
