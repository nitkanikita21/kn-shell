package dev.knshell.uikit.components.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.compose.Modifier
import dev.knshell.compose.Orientation
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.icons.IconRef
import dev.knshell.uikit.a11y.rememberURoving
import dev.knshell.uikit.a11y.uRovingItem
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.components.element.UButtonUi
import dev.knshell.uikit.components.element.USeparator
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/**
 * One command of a [UToolbar]. [id] names it and is unique in the toolbar. A command with [pressed]
 * set is a toggle: it is announced as pressed or not. [showLabel] writes [label] beside the icon;
 * otherwise the label is only what assistive technology says.
 */
data class UToolbarItem(
    val id: String,
    val label: String,
    val icon: IconRef? = null,
    val onClick: () -> Unit,
    val pressed: Boolean? = null,
    val disabled: Boolean = false,
    val showLabel: Boolean = false,
    val testTag: String? = null,
)

/** Slots of [UToolbar] an application can restyle. */
data class UToolbarUi(
    /** The toolbar itself. */
    val base: Modifier = Modifier,
    /** One button of the toolbar, after the state of the theme. */
    val item: Modifier = Modifier,
)

data class UToolbarDefaults(
    val size: USize = USize.Md,
    val ui: UToolbarUi = UToolbarUi(),
) : UComponentDefaults

/** The toolbar defaults of the current theme. */
@Composable
fun uToolbarDefaults(): UToolbarDefaults = UTheme.config.find() ?: UToolbarDefaults()

/**
 * A row of commands in groups; a vertical line divides the groups. The toolbar is one Tab stop: Left
 * and Right move the focus to the neighbouring command, around the ends and skipping disabled ones;
 * Home and End go to the first and the last. Enter and Space run the focused command. A toggle
 * command is pressed while its [UToolbarItem.pressed] is `true`. [accessibleLabel] names the toolbar.
 */
@Composable
fun UToolbar(
    items: List<List<UToolbarItem>>,
    accessibleLabel: String? = null,
    modifier: Modifier = Modifier,
    size: USize = uToolbarDefaults().size,
    ui: UToolbarUi = UToolbarUi(),
) {
    val all = items.flatten()
    require(all.map { it.id }.distinct().size == all.size) { "the ids of a UToolbar must be unique" }
    val tokens = UTheme.tokens
    val themed = uToolbarDefaults().ui
    val roving = rememberURoving<String>()
    val keys = all.filterNot { it.disabled }.map { it.id }

    Row(
        spacing = tokens.spacing.xs,
        modifier = Modifier
            .semantics(
                Semantics(
                    role = Role.Toolbar,
                    label = accessibleLabel,
                    orientation = Orientation.Horizontal,
                ),
            )
            .uFont(size.metrics.fontSize)
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        items.forEachIndexed { index, group ->
            if (index > 0) USeparator(orientation = UOrientation.Vertical)
            group.forEach { item ->
                key(item.id) {
                    val pressed = item.pressed
                    UButton(
                        label = if (item.showLabel) item.label else null,
                        onClick = item.onClick,
                        color = if (pressed == true) UColor.Primary else UColor.Neutral,
                        variant = if (pressed == true) UVariant.Soft else UVariant.Ghost,
                        size = size,
                        leadingIcon = item.icon,
                        disabled = item.disabled,
                        accessibleLabel = item.label,
                        ui = UButtonUi(base = themed.item.then(ui.item)),
                        modifier = Modifier
                            .then(item.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                            .semantics(
                                Semantics(pressed = pressed?.let { if (it) Tristate.True else Tristate.False }),
                            )
                            .uRovingItem(
                                state = roving,
                                key = item.id,
                                keys = keys,
                                orientation = UOrientation.Horizontal,
                            ),
                    )
                }
            }
        }
    }
}
