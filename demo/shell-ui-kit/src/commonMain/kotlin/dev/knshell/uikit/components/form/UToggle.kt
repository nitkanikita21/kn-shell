package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import dev.knshell.compose.Align
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.align
import dev.knshell.compose.extraBold
import dev.knshell.compose.hExpand
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UButtonUi
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UToggle] an application can restyle. */
data class UToggleUi(
    /** The toggle itself. */
    val base: Modifier = Modifier,
    val label: Modifier = Modifier,
    val icon: Modifier = Modifier,
)

data class UToggleDefaults(
    /** The colour of a pressed toggle; a released one is always neutral. */
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    val ui: UToggleUi = UToggleUi(),
) : UComponentDefaults

/** The toggle defaults of the current theme. */
@Composable
fun uToggleDefaults(): UToggleDefaults = UTheme.config.find() ?: UToggleDefaults()

/**
 * A button that stays pressed. [pressed] is what it shows; Enter, Space or a click report the flipped
 * state to [onPressedChange]. Pressed, it is solid in [color]; released, a soft neutral. The pressed
 * state is announced as `pressed`. A toggle without visible text needs [accessibleLabel].
 */
@Composable
fun UToggle(
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    color: UColor = uToggleDefaults().color,
    size: USize = uToggleDefaults().size,
    icon: IconRef? = null,
    disabled: Boolean = false,
    accessibleLabel: String? = null,
    ui: UToggleUi = UToggleUi(),
) {
    require(label != null || accessibleLabel != null) { "a UToggle needs a label or an accessibleLabel" }
    val themed = uToggleDefaults().ui
    UButton(
        label = label,
        onClick = { onPressedChange(!pressed) },
        modifier = Modifier
            .semantics(Semantics(pressed = if (pressed) Tristate.True else Tristate.False))
            .then(modifier),
        color = if (pressed) color else UColor.Neutral,
        variant = if (pressed) UVariant.Solid else UVariant.Soft,
        size = size,
        leadingIcon = icon,
        disabled = disabled,
        accessibleLabel = accessibleLabel,
        ui = UButtonUi(
            base = themed.base.then(ui.base),
            label = themed.label.then(ui.label),
            icon = themed.icon.then(ui.icon),
        ),
    )
}

/** Slots of [UToggleTile] an application can restyle. */
data class UToggleTileUi(
    /** The tile itself. */
    val base: Modifier = Modifier,
    /** The bold title. */
    val title: Modifier = Modifier,
    /** The line under the title, which tells the state. */
    val state: Modifier = Modifier,
)

data class UToggleTileDefaults(
    /** The colour of a pressed tile; a released one is always neutral. */
    val color: UColor = UColor.Primary,
    val ui: UToggleTileUi = UToggleTileUi(),
) : UComponentDefaults

/** The tile defaults of the current theme. */
@Composable
fun uToggleTileDefaults(): UToggleTileDefaults = UTheme.config.find() ?: UToggleTileDefaults()

/** Space between the icon and the text of a tile. */
private const val TILE_GAP = 10

/**
 * A large toggle: [icon] on the left, [title] in bold over [state] in small text. It works like
 * [UToggle] (Enter, Space and a click flip [pressed]) and is announced as "$title: $state". Its text
 * is kept to [width] pixels, cut with an ellipsis when it is longer.
 */
@Composable
fun UToggleTile(
    pressed: Boolean,
    onPressedChange: (Boolean) -> Unit,
    title: String,
    state: String,
    icon: IconRef,
    modifier: Modifier = Modifier,
    color: UColor = uToggleTileDefaults().color,
    width: Int = 150,
    disabled: Boolean = false,
    ui: UToggleTileUi = UToggleTileUi(),
) {
    val themed = uToggleTileDefaults().ui
    val tone = if (pressed) color else UColor.Neutral
    val variant = if (pressed) UVariant.Solid else UVariant.Soft
    val foreground = UTheme.tokens.colors.variantStyle(tone, variant).foreground
    UButton(
        onClick = { onPressedChange(!pressed) },
        color = tone,
        variant = variant,
        disabled = disabled,
        accessibleLabel = "$title: $state",
        modifier = Modifier
            .align(h = Align.Fill)
            .padding(horizontal = 12, vertical = 8)
            .semantics(Semantics(pressed = if (pressed) Tristate.True else Tristate.False))
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        Row(spacing = TILE_GAP, modifier = Modifier.width(width)) {
            Icon(icon, modifier = Modifier.align(v = Align.Center), size = 18, color = foreground)
            Column(spacing = 1, modifier = Modifier.hExpand()) {
                Label(
                    title,
                    align = 0f,
                    ellipsize = true,
                    modifier = Modifier.extraBold().then(themed.title).then(ui.title),
                )
                Label(
                    state,
                    align = 0f,
                    ellipsize = true,
                    modifier = Modifier.uFont(11).then(themed.state).then(ui.state),
                )
            }
        }
    }
}
