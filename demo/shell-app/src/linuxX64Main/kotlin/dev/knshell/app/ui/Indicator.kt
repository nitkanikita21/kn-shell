package dev.knshell.app.ui

import androidx.compose.runtime.Composable
import dev.knshell.compose.Align
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.semantics
import dev.knshell.icons.IconRef
import dev.knshell.uikit.components.element.UBadge
import dev.knshell.uikit.components.overlays.UTooltip
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USide
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UTheme
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The params every indicator widget takes for its looks, so they are configured alike:
 *
 * - `style`: `badge`, a badge like the kit's, or `text`, the text alone on the island;
 * - `color`: a colour of the theme, `primary`, `secondary`, `success`, `info`, `warning`, `error` or
 *   `neutral`; it paints the badge, or the text and the icon in `text`;
 * - `icon`: whether the icon is shown in front;
 * - `border`: a one pixel border around the badge, in its colour.
 *
 * A widget's params class implements it with these properties, with the defaults it wants.
 */
interface IndicatorLook {
    val style: IndicatorStyle
    val color: IndicatorColor
    val icon: Boolean
    val border: Boolean
}

/** How an indicator is drawn. */
@Serializable
enum class IndicatorStyle {
    @SerialName("badge") Badge,
    @SerialName("text") Text,
}

/** The colours of the theme, as the config names them. */
@Serializable
enum class IndicatorColor(val ui: UColor) {
    @SerialName("primary") Primary(UColor.Primary),
    @SerialName("secondary") Secondary(UColor.Secondary),
    @SerialName("success") Success(UColor.Success),
    @SerialName("info") Info(UColor.Info),
    @SerialName("warning") Warning(UColor.Warning),
    @SerialName("error") Error(UColor.Error),
    @SerialName("neutral") Neutral(UColor.Neutral),
}

/**
 * One indicator of the bar: [icon] and [text] as [look] says, [tooltip] on hover when given. [color]
 * overrides the configured colour, for a state that has its own (no connection, for example). With
 * no text the icon is shown whatever `icon` says, or there would be nothing. [content] goes after the
 * text, in the same style.
 */
@Composable
fun Indicator(
    text: String,
    look: IndicatorLook,
    icon: IconRef?,
    accessibleLabel: String,
    tooltip: String? = null,
    color: UColor = look.color.ui,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null,
) {
    val shownIcon = icon.takeIf { look.icon || text.isEmpty() }
    if (tooltip == null) {
        IndicatorBody(text, look.style, look.border, shownIcon, accessibleLabel, color, modifier, content)
    } else {
        UTooltip(text = tooltip, side = USide.Bottom) { trigger ->
            IndicatorBody(text, look.style, look.border, shownIcon, accessibleLabel, color, trigger.modifier.then(modifier), content)
        }
    }
}

@Composable
private fun IndicatorBody(
    text: String,
    style: IndicatorStyle,
    border: Boolean,
    icon: IconRef?,
    accessibleLabel: String,
    color: UColor,
    modifier: Modifier,
    content: (@Composable () -> Unit)?,
) {
    when (style) {
        IndicatorStyle.Badge -> UBadge(
            label = text,
            leadingIcon = icon,
            color = color,
            // Subtle is Soft with a border.
            variant = if (border) UVariant.Subtle else UVariant.Soft,
            accessibleLabel = accessibleLabel,
            modifier = modifier,
            content = content,
        )
        IndicatorStyle.Text -> {
            val colors = UTheme.tokens.colors
            // Neutral text is the quiet one; a colour takes its shade meant for text.
            val tint = if (color == UColor.Neutral) colors.mutedForeground else colors.colorSet(color).text
            Row(
                spacing = TEXT_GAP,
                modifier = Modifier
                    .align(v = Align.Center)
                    .uTextColor(tint)
                    .semantics(Semantics(label = accessibleLabel))
                    .then(modifier),
            ) {
                icon?.let { Icon(it, modifier = Modifier.align(v = Align.Center), size = TEXT_ICON, color = tint) }
                if (text.isNotEmpty()) Label(text, modifier = Modifier.align(v = Align.Center))
                content?.invoke()
            }
        }
    }
}

private const val TEXT_GAP = 4
private const val TEXT_ICON = 14
