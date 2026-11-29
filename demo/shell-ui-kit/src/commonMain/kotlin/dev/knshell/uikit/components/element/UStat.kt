package dev.knshell.uikit.components.element

import androidx.compose.runtime.Composable
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.icons.IconRef
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UStat] an application can restyle. */
data class UStatUi(
    /** The card itself. */
    val base: Modifier = Modifier,
    /** The muted label above the figure. */
    val label: Modifier = Modifier,
    /** The large figure. */
    val value: Modifier = Modifier,
    /** The muted line under the figure. */
    val description: Modifier = Modifier,
)

data class UStatDefaults(
    /** Colour of the badge. */
    val color: UColor = UColor.Primary,
    val ui: UStatUi = UStatUi(),
) : UComponentDefaults

/** The stat defaults of the current theme. */
@Composable
fun uStatDefaults(): UStatDefaults = UTheme.config.find() ?: UStatDefaults()

/** Size of the icon beside the label, in pixels. */
private const val ICON_SIZE = 14

/**
 * A card that shows one figure: a muted [label] with an optional [icon], an optional [badge] in
 * [color], the large [value], the [content] slot (a [UMeter] or a [USparkline], say) and an optional
 * muted [description].
 *
 * The card is a named group, "$label: $value", with the badge text in brackets when there is one.
 */
@Composable
fun UStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: IconRef? = null,
    description: String? = null,
    badge: String? = null,
    color: UColor = uStatDefaults().color,
    ui: UStatUi = UStatUi(),
    content: @Composable () -> Unit = {},
) {
    val tokens = UTheme.tokens
    val themed = uStatDefaults().ui
    val muted = tokens.colors.mutedForeground
    val name = if (badge == null) "$label: $value" else "$label: $value ($badge)"

    UCard(
        modifier = modifier,
        accessibleLabel = name,
        ui = UCardUi(base = themed.base.then(ui.base)),
    ) {
        Column(spacing = 8, modifier = Modifier.hExpand()) {
            Row(spacing = 8, modifier = Modifier.hExpand()) {
                icon?.let { Icon(it, modifier = Modifier.align(v = Align.Center), size = ICON_SIZE, color = muted) }
                Label(
                    label,
                    align = 0f,
                    ellipsize = true,
                    modifier = Modifier.uFont(12).uTextColor(muted).hExpand()
                        .align(v = Align.Center).then(themed.label).then(ui.label),
                )
                badge?.let { UBadge(it, color = color, size = USize.Xs) }
            }
            Label(
                value,
                align = 0f,
                modifier = Modifier.uFont(28).extraBold().then(themed.value).then(ui.value),
            )
            content()
            description?.let {
                Label(
                    it,
                    align = 0f,
                    wrap = true,
                    modifier = Modifier.uFont(11).uTextColor(muted).then(themed.description).then(ui.description),
                )
            }
        }
    }
}
