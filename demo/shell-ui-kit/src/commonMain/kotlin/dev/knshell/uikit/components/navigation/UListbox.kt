package dev.knshell.uikit.components.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.compose.Align
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.enabled
import dev.knshell.compose.hExpand
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.icons.IconRef
import dev.knshell.uikit.a11y.URovingState
import dev.knshell.uikit.a11y.rememberURoving
import dev.knshell.uikit.a11y.rememberUTypeahead
import dev.knshell.uikit.a11y.uRovingItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.USizeMetrics
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.UVariantStyle
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uDimmed
import dev.knshell.uikit.core.uFocusFill
import dev.knshell.uikit.core.uFocusRing
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.uVariant
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** One row of a [UListbox]. [value] is what it reports when chosen. */
data class UListItem<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
    val icon: IconRef? = null,
    /** Something short at the end of the row, such as a state or a size. */
    val trailing: String? = null,
    val disabled: Boolean = false,
    val testTag: String? = null,
)

/** Slots of [UListbox] an application can restyle. */
data class UListboxUi(
    /** The list as a whole. */
    val base: Modifier = Modifier,
    /** Each row. */
    val option: Modifier = Modifier,
    /** The selected row, after [option]. */
    val selectedOption: Modifier = Modifier,
)

data class UListboxDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    val ui: UListboxUi = UListboxUi(),
) : UComponentDefaults

/** The listbox defaults of the current theme. */
@Composable
fun uListboxDefaults(): UListboxDefaults = UTheme.config.find() ?: UListboxDefaults()

/** Space between two rows. */
private const val ROW_GAP = 2

/**
 * A list of [items] in which one value is [selected], shown as rows with an optional icon, a second
 * line and a trailing text. The list is one Tab stop, on the selected row, else on the first enabled.
 *
 * Up and Down move the focus to the neighbouring enabled row without selecting it; Home and End go to
 * the first and last. They do not wrap. Enter, Space and a click select the focused row. A letter
 * moves the focus to the next row whose title starts with it, as in [dev.knshell.uikit.components.form.USelect].
 * [accessibleLabel] names the list for a screen reader.
 */
@Composable
fun <T : Any> UListbox(
    items: List<UListItem<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    accessibleLabel: String? = null,
    modifier: Modifier = Modifier,
    color: UColor = uListboxDefaults().color,
    size: USize = uListboxDefaults().size,
    ui: UListboxUi = UListboxUi(),
) {
    val themed = uListboxDefaults().ui
    val metrics = size.metrics
    val roving = rememberURoving<T>()
    val typeahead = rememberUTypeahead()
    val enabled = items.filterNot { it.disabled }
    val keys = enabled.map { it.value }
    val titles = enabled.map { it.title }

    Column(
        spacing = ROW_GAP,
        modifier = Modifier
            .semantics(Semantics(role = Role.ListBox, label = accessibleLabel))
            .hExpand()
            .onKey { event ->
                when {
                    event.ctrl || event.alt || event.meta -> false
                    event.key == Key.Character -> {
                        val char = event.character ?: return@onKey false
                        val current = (roving.focused ?: selected)?.let { keys.indexOf(it) } ?: -1
                        val found = typeahead.type(char, titles, current) ?: return@onKey false
                        roving.focus(keys[found])
                        true
                    }
                    else -> false
                }
            }
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        items.forEach { item ->
            key(item.value) {
                UListboxRow(
                    item = item,
                    selected = item.value == selected,
                    selectedValue = selected,
                    keys = keys,
                    roving = roving,
                    color = color,
                    metrics = metrics,
                    option = themed.option.then(ui.option),
                    selectedOption = themed.selectedOption.then(ui.selectedOption),
                    onChoose = onSelect,
                )
            }
        }
    }
}

/**
 * One row of a [UListbox]: a roving item that is a Button with the role Option. The selected row has a
 * soft fill in [color].
 */
@Composable
private fun <T : Any> UListboxRow(
    item: UListItem<T>,
    selected: Boolean,
    selectedValue: T?,
    keys: List<T>,
    roving: URovingState<T>,
    color: UColor,
    metrics: USizeMetrics,
    option: Modifier,
    selectedOption: Modifier,
    onChoose: (T) -> Unit,
) {
    val tokens = UTheme.tokens
    val clear = tokens.colors.background.withAlpha(0f)
    val style = if (selected) {
        tokens.colors.variantStyle(color, UVariant.Soft)
    } else {
        UVariantStyle(
            background = clear,
            foreground = tokens.colors.foreground,
            border = clear,
            hoverBackground = tokens.colors.accent,
            pressedBackground = tokens.colors.accent,
        )
    }
    val muted = tokens.colors.mutedForeground
    val name = listOfNotNull(item.title, item.subtitle, item.trailing).joinToString(", ")

    Button(
        modifier = Modifier
            .uVariant(style, radius = tokens.radius.sm, interactive = !item.disabled)
            .uFont(metrics.fontSize)
            .hExpand()
            .padding(horizontal = metrics.paddingX, vertical = metrics.gap)
            .uFocusRing()
            .uFocusFill(tokens.colors.accent)
            .uDimmed(item.disabled)
            .enabled(!item.disabled)
            .semantics(
                Semantics(
                    role = Role.Option,
                    label = name,
                    selected = selected,
                    disabled = true.takeIf { item.disabled },
                ),
            )
            .uRovingItem(
                state = roving,
                key = item.value,
                keys = keys,
                selected = selectedValue,
                orientation = UOrientation.Vertical,
                loop = false,
            )
            .then(item.testTag?.let { Modifier.testTag(it) } ?: Modifier)
            .then(option)
            .then(if (selected) selectedOption else Modifier),
        onClick = { if (!item.disabled) onChoose(item.value) },
    ) {
        Row(spacing = metrics.gap, modifier = Modifier.hExpand().align(v = Align.Center)) {
            item.icon?.let {
                Icon(it, modifier = Modifier.align(v = Align.Center), size = metrics.icon, color = style.foreground)
            }
            Column(spacing = 1, modifier = Modifier.hExpand().align(v = Align.Center)) {
                Label(item.title, align = 0f, ellipsize = true)
                item.subtitle?.let {
                    Label(it, align = 0f, ellipsize = true, modifier = Modifier.uFont(11).uTextColor(muted))
                }
            }
            item.trailing?.let {
                Label(it, modifier = Modifier.uFont(11).uTextColor(muted).align(v = Align.Center))
            }
        }
    }
}
