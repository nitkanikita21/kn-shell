package dev.knshell.uikit.components.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import dev.knshell.compose.Box
import dev.knshell.compose.Column
import dev.knshell.compose.Icon
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.hExpand
import dev.knshell.compose.onClick
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.radius
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.compose.width
import dev.knshell.icons.IconRef
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.a11y.rememberURoving
import dev.knshell.uikit.a11y.uRovingItem
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UOrientation
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.uFill
import dev.knshell.uikit.core.uFocusRing
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** A node of a [UTree]. [value] is what the tree reports and what `expanded` holds. */
data class UTreeNode<T>(
    val value: T,
    val label: String,
    val icon: IconRef? = null,
    val children: List<UTreeNode<T>> = emptyList(),
    val testTag: String? = null,
)

/** One visible row of a tree: a node whose ancestors are all expanded. */
internal data class UTreeRow<T>(
    val value: T,
    val label: String,
    val icon: IconRef?,
    /** The depth of the node, from 1 for the top level. */
    val level: Int,
    /** The value of the parent node, `null` on the top level. */
    val parent: T?,
    val hasChildren: Boolean,
    val expanded: Boolean,
    val testTag: String? = null,
)

/** The rows a tree shows, top to bottom: the children of a node follow it only while it is in [expanded]. */
internal fun <T> flattenUTree(nodes: List<UTreeNode<T>>, expanded: Set<T>): List<UTreeRow<T>> {
    val rows = mutableListOf<UTreeRow<T>>()
    fun visit(siblings: List<UTreeNode<T>>, level: Int, parent: T?) {
        siblings.forEach { node ->
            val hasChildren = node.children.isNotEmpty()
            val open = hasChildren && node.value in expanded
            rows += UTreeRow(
                value = node.value,
                label = node.label,
                icon = node.icon,
                level = level,
                parent = parent,
                hasChildren = hasChildren,
                expanded = open,
                testTag = node.testTag,
            )
            if (open) visit(node.children, level + 1, node.value)
        }
    }
    visit(nodes, 1, null)
    return rows
}

/** Slots of [UTree] an application can restyle. */
data class UTreeUi(
    /** The whole tree. */
    val base: Modifier = Modifier,
    /** One row, after the state of the theme. */
    val item: Modifier = Modifier,
    /** The label of a row. */
    val label: Modifier = Modifier,
)

data class UTreeDefaults(
    /** The colour of the selected row. */
    val color: UColor = UColor.Primary,
    val ui: UTreeUi = UTreeUi(),
) : UComponentDefaults

/** The tree defaults of the current theme. */
@Composable
fun uTreeDefaults(): UTreeDefaults = UTheme.config.find() ?: UTreeDefaults()

private const val FONT_SIZE = 13
private const val ICON_SIZE = 16
private const val INDENT = 16

/**
 * A tree of [nodes] whose parents open and close. [expanded] holds the values of the open parents and
 * [onExpandedChange] hears every change; [selected] is the row that is selected, reported by [onSelect].
 *
 * The tree is one Tab stop. Up and Down move over the visible rows, Home and End go to the first and
 * the last. Right opens a closed parent, or on an open one moves to its first child. Left closes an
 * open parent, or else moves to the parent. Enter and Space select. A click selects a row, and toggles
 * it when it is a parent. [accessibleLabel] names the tree for a screen reader.
 */
@Composable
fun <T : Any> UTree(
    nodes: List<UTreeNode<T>>,
    expanded: Set<T>,
    onExpandedChange: (Set<T>) -> Unit,
    selected: T?,
    onSelect: (T) -> Unit,
    accessibleLabel: String? = null,
    modifier: Modifier = Modifier,
    color: UColor = uTreeDefaults().color,
    ui: UTreeUi = UTreeUi(),
) {
    val tokens = UTheme.tokens
    val themed = uTreeDefaults().ui
    val roving = rememberURoving<T>()
    val visible = flattenUTree(nodes, expanded)
    val keys = visible.map { it.value }
    val soft = tokens.colors.variantStyle(color, UVariant.Soft)

    Column(
        modifier = Modifier
            .uFont(FONT_SIZE)
            .uTextColor(tokens.colors.foreground)
            .semantics(Semantics(role = Role.Tree, label = accessibleLabel))
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        visible.forEachIndexed { index, row ->
            key(row.value) {
                val isSelected = row.value == selected
                val toggle = {
                    onExpandedChange(if (row.expanded) expanded - row.value else expanded + row.value)
                }
                Row(
                    spacing = tokens.spacing.xs,
                    modifier = Modifier
                        .then(row.testTag?.let { Modifier.testTag(it) } ?: Modifier)
                        .semantics(
                            Semantics(
                                role = Role.TreeItem,
                                label = row.label,
                                level = row.level,
                                selected = isSelected,
                                expanded = if (row.hasChildren) row.expanded else null,
                            ),
                        )
                        .uRovingItem(
                            state = roving,
                            key = row.value,
                            keys = keys,
                            selected = selected,
                            orientation = UOrientation.Vertical,
                            loop = false,
                        )
                        .onKey { event ->
                            if (event.ctrl || event.alt || event.meta) return@onKey false
                            when (event.key) {
                                Key.Right -> when {
                                    !row.hasChildren -> false
                                    !row.expanded -> {
                                        toggle()
                                        true
                                    }
                                    // The first child is the row right after an open parent.
                                    else -> {
                                        visible.getOrNull(index + 1)?.let { roving.focus(it.value) }
                                        true
                                    }
                                }
                                Key.Left -> when {
                                    row.hasChildren && row.expanded -> {
                                        toggle()
                                        true
                                    }
                                    else -> row.parent?.let {
                                        roving.focus(it)
                                        true
                                    } ?: false
                                }
                                Key.Enter, Key.Space -> {
                                    onSelect(row.value)
                                    true
                                }
                                else -> false
                            }
                        }
                        .onClick {
                            onSelect(row.value)
                            if (row.hasChildren) toggle()
                        }
                        .radius(tokens.radius.sm)
                        .uFocusRing()
                        .hExpand()
                        .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs)
                        .then(
                            if (isSelected) {
                                Modifier.uFill(soft.background, radius = tokens.radius.sm).uTextColor(soft.foreground)
                            } else {
                                Modifier
                            },
                        )
                        .then(themed.item)
                        .then(ui.item),
                ) {
                    if (row.level > 1) {
                        Box(modifier = Modifier.width((row.level - 1) * INDENT))
                    }
                    if (row.hasChildren) {
                        Icon(
                            if (row.expanded) Lucide.ChevronDown else Lucide.ChevronRight,
                            size = ICON_SIZE,
                            color = tokens.colors.mutedForeground,
                        )
                    } else {
                        Box(modifier = Modifier.width(ICON_SIZE))
                    }
                    row.icon?.let { Icon(it, size = ICON_SIZE, color = tokens.colors.foreground) }
                    Label(
                        row.label,
                        align = 0f,
                        ellipsize = true,
                        modifier = Modifier.hExpand().then(themed.label).then(ui.label),
                    )
                }
            }
        }
    }
}
