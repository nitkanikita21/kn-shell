// ---------------------------------------------------------------------------
// A dialog to find a command by typing its name: a search field over the commands, in groups. The
// focus stays in the field, and the arrows move a highlight through the results.
// ---------------------------------------------------------------------------

package dev.knshell.uikit.components.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Column
import dev.knshell.compose.FocusRequester
import dev.knshell.compose.Icon
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Scroll
import dev.knshell.compose.Semantics
import dev.knshell.compose.SemanticsRef
import dev.knshell.compose.focusRequester
import dev.knshell.compose.height
import dev.knshell.compose.hExpand
import dev.knshell.compose.onClick
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.semantics
import dev.knshell.compose.semanticsRef
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.form.UInput
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.withAlpha
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** One command the user can run. [keywords] are other names it is found by. */
data class UCommand(
    val id: String,
    val label: String,
    val icon: IconRef? = null,
    /** A shortcut or other short note, shown at the end of the row. */
    val hint: String? = null,
    val keywords: List<String> = emptyList(),
)

/** Commands under one heading. */
data class UCommandGroup(val title: String, val commands: List<UCommand>)

/** Slots of [UCommandPalette] an application can restyle. */
data class UCommandPaletteUi(
    /** The dialog around the palette. */
    val dialog: Modifier = Modifier,
    /** The search field. */
    val search: Modifier = Modifier,
    /** The list of results, which is the listbox. */
    val list: Modifier = Modifier,
    /** The heading of each group. */
    val group: Modifier = Modifier,
    val option: Modifier = Modifier,
    /** The command the arrows point at, after [option]. */
    val activeOption: Modifier = Modifier,
)

data class UCommandPaletteDefaults(
    val placeholder: String = "Type a command...",
    /** The name of the dialog, which is also its title. */
    val label: String = "Command palette",
    /** The accessible name of the search field. */
    val searchLabel: String = "Search commands",
    /** What the list says when no command matches. */
    val noCommands: String = "No commands",
    val ui: UCommandPaletteUi = UCommandPaletteUi(),
) : UComponentDefaults

/** The command palette defaults of the current theme. */
@Composable
fun uCommandPaletteDefaults(): UCommandPaletteDefaults = UTheme.config.find() ?: UCommandPaletteDefaults()

private const val PALETTE_WIDTH = 520
private const val LIST_HEIGHT = 300
private const val LIST_GAP = 2

/**
 * Keeps the commands whose label or keywords contain every word of [query], ignoring case. Groups
 * without a command left are dropped; the order is kept.
 */
internal fun uCommandFilter(groups: List<UCommandGroup>, query: String): List<UCommandGroup> {
    val words = query.trim().split(' ').filter { it.isNotEmpty() }
    return groups.mapNotNull { group ->
        val commands = group.commands.filter { command -> words.all { command.matches(it) } }
        if (commands.isEmpty()) null else group.copy(commands = commands)
    }
}

private fun UCommand.matches(word: String): Boolean =
    label.contains(word, ignoreCase = true) || keywords.any { it.contains(word, ignoreCase = true) }

/**
 * A dialog over the window in which the commands are searched. The search field has the focus when
 * the palette opens, and the query starts empty each time. Up and Down move the highlight through
 * all the results, wrapping at the ends; Enter runs the highlighted command with [onRun] and closes;
 * Escape closes. A click runs a command too.
 */
@Composable
fun UCommandPalette(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    groups: List<UCommandGroup>,
    onRun: (UCommand) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = uCommandPaletteDefaults().placeholder,
    accessibleLabel: String = uCommandPaletteDefaults().label,
    ui: UCommandPaletteUi = UCommandPaletteUi(),
) {
    val themed = uCommandPaletteDefaults().ui
    val fieldFocus = remember { FocusRequester() }
    UModal(
        open = open,
        onOpenChange = onOpenChange,
        title = accessibleLabel,
        modifier = modifier,
        initialFocus = fieldFocus,
        ui = UModalUi(content = Modifier.width(PALETTE_WIDTH).then(themed.dialog).then(ui.dialog)),
    ) {
        // Composed only while open: its state starts again each time the palette opens.
        PaletteBody(
            groups = groups,
            placeholder = placeholder,
            accessibleLabel = accessibleLabel,
            searchLabel = uCommandPaletteDefaults().searchLabel,
            noCommands = uCommandPaletteDefaults().noCommands,
            fieldFocus = fieldFocus,
            ui = themed.merge(ui),
            onRun = onRun,
            onClose = { onOpenChange(false) },
        )
    }
}

/** [themed] and [own] together: the defaults first, then the application's slots. */
private fun UCommandPaletteUi.merge(own: UCommandPaletteUi): UCommandPaletteUi = UCommandPaletteUi(
    dialog = dialog.then(own.dialog),
    search = search.then(own.search),
    list = list.then(own.list),
    group = group.then(own.group),
    option = option.then(own.option),
    activeOption = activeOption.then(own.activeOption),
)

@Composable
private fun PaletteBody(
    groups: List<UCommandGroup>,
    placeholder: String,
    accessibleLabel: String,
    searchLabel: String,
    noCommands: String,
    fieldFocus: FocusRequester,
    ui: UCommandPaletteUi,
    onRun: (UCommand) -> Unit,
    onClose: () -> Unit,
) {
    val tokens = UTheme.tokens
    val metrics = USize.Md.metrics
    var query by remember { mutableStateOf("") }
    var highlighted by remember { mutableStateOf(0) }
    val listRef = remember { SemanticsRef() }
    val rowRefs = remember { mutableMapOf<Int, SemanticsRef>() }
    val clear = tokens.colors.popover.withAlpha(0f)

    val visible = uCommandFilter(groups, query)
    val flat = visible.flatMap { it.commands }
    val active = highlighted.takeIf { it in flat.indices }
    // Where the commands of each group start, counting over all groups.
    val starts = visible.runningFold(0) { sum, group -> sum + group.commands.size }

    fun rowRef(index: Int): SemanticsRef = rowRefs.getOrPut(index) { SemanticsRef() }

    Column(spacing = tokens.spacing.sm, modifier = Modifier.hExpand()) {
        UInput(
            value = query,
            onValueChange = { text ->
                query = text
                highlighted = 0
            },
            placeholder = placeholder,
            leadingIcon = Lucide.Search,
            accessibleLabel = searchLabel,
            modifier = Modifier
                .focusRequester(fieldFocus)
                // Capture: the arrows and Enter are the list's, not the text's.
                .onKey(capture = true) { event ->
                    val count = flat.size
                    val current = active ?: 0
                    when {
                        event.ctrl || event.alt || event.meta -> false
                        event.key == Key.Escape -> {
                            onClose()
                            true
                        }
                        event.key == Key.Down && count > 0 -> {
                            highlighted = (current + 1) % count
                            true
                        }
                        event.key == Key.Up && count > 0 -> {
                            highlighted = (current - 1 + count) % count
                            true
                        }
                        event.key == Key.Enter && active != null -> {
                            onRun(flat[active])
                            onClose()
                            true
                        }
                        else -> false
                    }
                }
                .semantics(
                    Semantics(
                        role = Role.Combobox,
                        expanded = true,
                        controls = listRef,
                        activeDescendant = active?.let { rowRef(it) },
                    ),
                )
                .then(ui.search),
        )
        Scroll(modifier = Modifier.height(LIST_HEIGHT).hExpand()) {
            Column(
                spacing = LIST_GAP,
                modifier = Modifier
                    .hExpand()
                    .semanticsRef(listRef)
                    .semantics(Semantics(role = Role.ListBox, label = accessibleLabel))
                    .then(ui.list),
            ) {
                if (flat.isEmpty()) {
                    Label(
                        noCommands,
                        align = 0f,
                        modifier = Modifier
                            .uTextColor(tokens.colors.mutedForeground)
                            .padding(horizontal = metrics.paddingX, vertical = metrics.gap),
                    )
                }
                visible.forEachIndexed { groupIndex, group ->
                    Column(
                        spacing = LIST_GAP,
                        modifier = Modifier
                            .hExpand()
                            .semantics(Semantics(role = Role.Group, label = group.title))
                            .then(ui.group),
                    ) {
                        Label(
                            group.title,
                            align = 0f,
                            modifier = Modifier
                                .uFont(11)
                                .uTextColor(tokens.colors.mutedForeground)
                                .padding(horizontal = metrics.paddingX, vertical = metrics.gap),
                        )
                        group.commands.forEachIndexed { i, command ->
                            val index = starts[groupIndex] + i
                            key(index) {
                                val isActive = index == active
                                Row(
                                    spacing = metrics.gap,
                                    modifier = Modifier
                                        .hExpand()
                                        .uFill(if (isActive) tokens.colors.accent else clear, radius = tokens.radius.sm)
                                        .uTextColor(tokens.colors.popoverForeground)
                                        .uFont(13)
                                        .padding(horizontal = metrics.paddingX, vertical = metrics.gap)
                                        .semanticsRef(rowRef(index))
                                        .semantics(
                                            Semantics(
                                                role = Role.Option,
                                                label = command.label,
                                                description = command.hint,
                                                selected = isActive,
                                            ),
                                        )
                                        .onClick {
                                            onRun(command)
                                            onClose()
                                        }
                                        .then(ui.option)
                                        .then(if (isActive) ui.activeOption else Modifier),
                                ) {
                                    command.icon?.let {
                                        Icon(it, size = metrics.icon, color = tokens.colors.popoverForeground)
                                    }
                                    Label(command.label, align = 0f, modifier = Modifier.hExpand())
                                    command.hint?.let {
                                        Label(
                                            it,
                                            align = 1f,
                                            modifier = Modifier.uFont(11).uTextColor(tokens.colors.mutedForeground),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
