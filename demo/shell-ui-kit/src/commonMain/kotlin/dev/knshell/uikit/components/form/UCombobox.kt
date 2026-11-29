// ---------------------------------------------------------------------------
// A text field with the matching items listed under it: the list autocomplete of WAI-ARIA. The focus
// stays in the field the whole time, and the list is only described to assistive technology through
// the field's active descendant.
// ---------------------------------------------------------------------------

package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Scroll
import dev.knshell.compose.Semantics
import dev.knshell.compose.SemanticsRef
import dev.knshell.compose.height
import dev.knshell.compose.hExpand
import dev.knshell.compose.minWidth
import dev.knshell.compose.onClick
import dev.knshell.compose.onFocusChange
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.semanticsRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.shell.Popup
import dev.knshell.uikit.a11y.LocalUField
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.overlay.UPopupSurface
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UCombobox] an application can restyle. */
data class UComboboxUi(
    /** The text field itself. */
    val field: Modifier = Modifier,
    /** The list that opens under the field. */
    val list: Modifier = Modifier,
    val option: Modifier = Modifier,
    /** The option the arrows point at, after [option]. */
    val activeOption: Modifier = Modifier,
)

data class UComboboxDefaults(
    val color: UColor = UColor.Primary,
    val size: USize = USize.Md,
    /** What the list says when no item matches. Screen readers hear it too. */
    val noMatches: String = "No matches",
    val ui: UComboboxUi = UComboboxUi(),
) : UComponentDefaults

/** The combobox defaults of the current theme. */
@Composable
fun uComboboxDefaults(): UComboboxDefaults = UTheme.config.find() ?: UComboboxDefaults()

private const val MIN_LIST_WIDTH = 180
private const val MAX_LIST_ROWS = 8
private const val LIST_GAP = 2

/**
 * The items the list shows for the text [query] while [value] is chosen: those whose [label] contains
 * the text, ignoring case. The label of the chosen value is not a search: all items are listed then.
 */
internal fun <T> uComboboxMatches(items: List<T>, query: String, value: T?, label: (T) -> String): List<T> {
    if (value != null && query == label(value)) return items
    return items.filter { label(it).contains(query, ignoreCase = true) }
}

/**
 * A choice of one value from [items], picked by typing its name. Typing opens the list with the items
 * whose [label] contains the text, ignoring case. The value is shown as text while nothing is typed.
 *
 * The focus stays in the field. Down opens the list, or moves the highlight down; Up moves it up;
 * Enter picks the highlighted item and closes the list; Escape closes the list, and a second Escape
 * clears the text (the value stays until another item is picked). Tab closes the list and goes on.
 * Clicking an item picks it. Without a visible text, the field needs [accessibleLabel], unless a
 * `UFormField` names it.
 */
@Composable
fun <T : Any> UCombobox(
    items: List<T>,
    value: T?,
    onValueChange: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    color: UColor = uComboboxDefaults().color,
    size: USize = uComboboxDefaults().size,
    disabled: Boolean = false,
    invalid: Boolean = false,
    accessibleLabel: String? = null,
    ui: UComboboxUi = UComboboxUi(),
) {
    require(accessibleLabel != null || LocalUField.current != null) {
        "a UCombobox outside a UFormField needs an accessibleLabel"
    }
    val tokens = UTheme.tokens
    val defaults = uComboboxDefaults()
    val themed = defaults.ui
    val metrics = size.metrics
    val field = LocalUField.current
    // The text follows the value until the user types; a new value replaces what was typed.
    var query by remember(value) { mutableStateOf(value?.let(label) ?: "") }
    var open by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(-1) }
    val listRef = remember { SemanticsRef() }
    val rowRefs = remember { mutableMapOf<Int, SemanticsRef>() }

    val matches = uComboboxMatches(items, query, value, label)
    val active = highlighted.takeIf { open && it in matches.indices }
    val clear = tokens.colors.popover.withAlpha(0f)

    fun rowRef(index: Int): SemanticsRef = rowRefs.getOrPut(index) { SemanticsRef() }

    fun close() {
        open = false
        highlighted = -1
    }

    fun choose(item: T) {
        onValueChange(item)
        query = label(item)
        close()
    }

    // Capture: the keys reach here before the text entry, which would otherwise take Enter and Escape.
    val keys = Modifier
        .onKey(capture = true) { event ->
            when {
                event.ctrl || event.alt || event.meta -> false
                event.key == Key.Down -> {
                    if (open) {
                        highlighted = (highlighted + 1).coerceAtMost(matches.lastIndex)
                    } else {
                        open = true
                        // The chosen item, when it is listed, else the first one.
                        highlighted = if (matches.isEmpty()) -1 else matches.indexOf(value).coerceAtLeast(0)
                    }
                    true
                }
                event.key == Key.Up && open -> {
                    highlighted = (highlighted - 1).coerceAtLeast(0)
                    true
                }
                event.key == Key.Enter && active != null -> {
                    choose(matches[active])
                    true
                }
                event.key == Key.Escape && open -> {
                    close()
                    true
                }
                event.key == Key.Escape && query.isNotEmpty() -> {
                    query = ""
                    true
                }
                // Tab closes the list, and the focus moves on as it would have.
                event.key == Key.Tab -> {
                    close()
                    false
                }
                else -> false
            }
        }
        .onFocusChange { hasFocus -> if (!hasFocus) close() }
        .semantics(
            Semantics(
                role = Role.Combobox,
                expanded = open,
                hasPopup = true,
                controls = listRef,
                activeDescendant = active?.let { rowRef(it) },
            ),
        )

    Popup(
        open = open,
        onDismiss = { close() },
        autoFocus = false,
        dismissible = false,
        content = {
            UPopupSurface(
                modifier = Modifier
                    .semanticsRef(listRef)
                    .semantics(
                        Semantics(
                            role = Role.ListBox,
                            label = accessibleLabel,
                            labelledBy = if (accessibleLabel == null) field?.label else null,
                        ),
                    )
                    .minWidth(MIN_LIST_WIDTH)
                    .then(themed.list)
                    .then(ui.list),
            ) {
                val rows = matches.size.coerceIn(1, MAX_LIST_ROWS)
                Scroll(modifier = Modifier.height(rows * metrics.height)) {
                    Column(spacing = LIST_GAP, modifier = Modifier.hExpand()) {
                        if (matches.isEmpty()) {
                            Label(
                                defaults.noMatches,
                                align = 0f,
                                modifier = Modifier
                                    .uTextColor(tokens.colors.mutedForeground)
                                    .padding(horizontal = metrics.paddingX, vertical = metrics.gap),
                            )
                        }
                        matches.forEachIndexed { index, item ->
                            key(index) {
                                val isActive = index == active
                                val chosen = item == value
                                Row(
                                    spacing = metrics.gap,
                                    modifier = Modifier
                                        .hExpand()
                                        .uFill(if (isActive) tokens.colors.accent else clear, radius = tokens.radius.sm)
                                        .uTextColor(tokens.colors.popoverForeground)
                                        .uFont(metrics.fontSize)
                                        .padding(horizontal = metrics.paddingX, vertical = metrics.gap)
                                        .semanticsRef(rowRef(index))
                                        .semantics(Semantics(role = Role.Option, label = label(item), selected = chosen))
                                        // A click picks; the rows take no focus, the field keeps it.
                                        .onClick { choose(item) }
                                        .then(themed.option)
                                        .then(ui.option)
                                        .then(if (isActive) themed.activeOption.then(ui.activeOption) else Modifier),
                                ) {
                                    Label(label(item), align = 0f, modifier = Modifier.hExpand())
                                    if (chosen) {
                                        Icon(Lucide.Check, size = metrics.icon, color = tokens.colors.popoverForeground)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        anchor = {
            UInput(
                value = query,
                onValueChange = { text ->
                    query = text
                    open = true
                    highlighted = -1
                },
                modifier = keys.then(themed.field).then(ui.field).then(modifier),
                placeholder = placeholder,
                color = color,
                size = size,
                trailingIcon = Lucide.ChevronDown,
                disabled = disabled,
                invalid = invalid,
                accessibleLabel = accessibleLabel,
            )
        },
    )
}
