package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.compose.Align
import dev.knshell.compose.Button
import dev.knshell.compose.Icon
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Orientation
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.Tristate
import dev.knshell.compose.align
import dev.knshell.compose.enabled
import dev.knshell.compose.medium
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.icons.IconRef
import dev.knshell.uikit.a11y.rememberURoving
import dev.knshell.uikit.a11y.uRovingItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariantStyle
import dev.knshell.uikit.core.brightness
import dev.knshell.uikit.core.colorSet
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uDimmed
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFocusRing
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uVariant
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** One segment of a [UToggleGroup]. [value] is what the group reports as chosen. */
data class UToggleItem<T>(
    val value: T,
    val label: String,
    val icon: IconRef? = null,
    val disabled: Boolean = false,
    val testTag: String? = null,
)

/** Slots of [UToggleGroup] an application can restyle. */
data class UToggleGroupUi(
    /** The whole group. */
    val base: Modifier = Modifier,
    /** One segment, after the state of the theme. */
    val item: Modifier = Modifier,
    /** The segment that is chosen, after [item]. */
    val selectedItem: Modifier = Modifier,
)

data class UToggleGroupDefaults(
    /** The colour of the chosen segment. */
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    val ui: UToggleGroupUi = UToggleGroupUi(),
) : UComponentDefaults

/** The toggle group defaults of the current theme. */
@Composable
fun uToggleGroupDefaults(): UToggleGroupDefaults = UTheme.config.find() ?: UToggleGroupDefaults()

/** Space between the segments, and between the frame and them. */
private const val SEGMENT_GAP = 2

/** Space between the frame of the group and its segments. */
private const val FRAME_PADDING = 3

/**
 * A segmented choice of exactly one of [items]. The group is one Tab stop: the chosen segment takes
 * the focus, else the first enabled one. Left and Right, and Up and Down, move to the neighbour and
 * select it, around the ends and skipping disabled segments; Home and End go to the first and the
 * last. Enter, Space and a click select the focused segment. [accessibleLabel] names the group for
 * assistive technology.
 */
@Composable
fun <T : Any> UToggleGroup(
    items: List<UToggleItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    accessibleLabel: String? = null,
    modifier: Modifier = Modifier,
    color: UColor = uToggleGroupDefaults().color,
    size: USize = uToggleGroupDefaults().size,
    disabled: Boolean = false,
    ui: UToggleGroupUi = UToggleGroupUi(),
) {
    val tokens = UTheme.tokens
    val themed = uToggleGroupDefaults().ui
    val roving = rememberURoving<T>()
    val metrics = size.metrics
    val set = tokens.colors.colorSet(color)
    val clear = set.fill.withAlpha(0f)
    val keys = items.filterNot { disabled || it.disabled }.map { it.value }

    Row(
        spacing = SEGMENT_GAP,
        modifier = Modifier
            .uFill(tokens.colors.secondary, radius = tokens.radius.md)
            .padding(all = FRAME_PADDING)
            .uFont(metrics.fontSize)
            .semantics(
                Semantics(
                    role = Role.RadioGroup,
                    label = accessibleLabel,
                    orientation = Orientation.Horizontal,
                    disabled = true.takeIf { disabled },
                ),
            )
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        items.forEach { item ->
            key(item.value) {
                val checked = item.value == selected
                val off = disabled || item.disabled
                // The chosen segment is filled; the others are clear and lift a little on hover.
                val style = if (checked) {
                    UVariantStyle(set.fill, set.onFill, clear, set.fill, set.fill.brightness(0.88f))
                } else {
                    UVariantStyle(clear, tokens.colors.mutedForeground, clear, tokens.colors.accent, tokens.colors.accent)
                }
                Button(
                    modifier = Modifier
                        .uVariant(style, radius = tokens.radius.md - 2, interactive = !off)
                        .medium()
                        .padding(horizontal = metrics.paddingX, vertical = metrics.gap - 1)
                        .uFocusRing()
                        .uDimmed(off)
                        .enabled(!off)
                        .then(item.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                        .semantics(
                            Semantics(
                                role = Role.Radio,
                                label = item.label,
                                checked = if (checked) Tristate.True else Tristate.False,
                                disabled = true.takeIf { off },
                            ),
                        )
                        .uRovingItem(
                            state = roving,
                            key = item.value,
                            keys = keys,
                            selected = selected,
                            orientation = null,
                            onMove = { onSelect(it) },
                        )
                        .then(themed.item)
                        .then(if (checked) themed.selectedItem.then(ui.selectedItem) else Modifier)
                        .then(ui.item),
                    onClick = { if (!off) onSelect(item.value) },
                ) {
                    Row(spacing = metrics.gap, modifier = Modifier.align(Align.Center)) {
                        item.icon?.let {
                            Icon(it, modifier = Modifier.align(v = Align.Center), size = metrics.icon, color = style.foreground)
                        }
                        Label(item.label)
                    }
                }
            }
        }
    }
}
