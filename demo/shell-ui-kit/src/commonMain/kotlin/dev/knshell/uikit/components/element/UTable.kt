package dev.knshell.uikit.components.element

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key as composeKey
import dev.knshell.compose.Box
import dev.knshell.compose.BorderSide
import dev.knshell.compose.Column
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.bold
import dev.knshell.compose.border
import dev.knshell.compose.onClick
import dev.knshell.compose.onKey
import dev.knshell.compose.padding
import dev.knshell.compose.radius
import dev.knshell.compose.semantics
import dev.knshell.compose.testTag
import dev.knshell.compose.width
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

/** Where the text of a [UColumn] sits inside its width. */
enum class UCellAlign { Start, End }

/**
 * One column of a [UTable]: its [title] in the header, its fixed [width] in pixels, and [text], which
 * gives the text of a row.
 */
class UColumn<T>(
    val title: String,
    val width: Int,
    val align: UCellAlign = UCellAlign.Start,
    val text: (T) -> String,
)

/** Slots of [UTable] an application can restyle. */
data class UTableUi(
    /** The whole table. */
    val base: Modifier = Modifier,
    /** The header row. */
    val header: Modifier = Modifier,
    /** One data row. */
    val row: Modifier = Modifier,
    /** The row that is selected, after [row]. */
    val selectedRow: Modifier = Modifier,
    /** One cell, header cells included. */
    val cell: Modifier = Modifier,
)

data class UTableDefaults(
    val ui: UTableUi = UTableUi(),
) : UComponentDefaults

/** The table defaults of the current theme. */
@Composable
fun uTableDefaults(): UTableDefaults = UTheme.config.find() ?: UTableDefaults()

private const val FONT_SIZE = 13
private const val HEADER_FONT_SIZE = 12

private val UCellAlign.textAlign: Float
    get() = if (this == UCellAlign.End) 1f else 0f

/**
 * A table of [rows], one line per row under a header of [columns] titles. Each cell has the width of
 * its column, so the columns line up. [key] identifies a row; [rowTag] names a
 * row for the inspector.
 *
 * Without [onSelect] the table takes no focus. With it the table is a grid and its rows are selectable:
 * the list is one Tab stop, Up and Down move between the rows, Home and End go to the first and the
 * last, and Enter, Space or a click select a row. The row whose key is [selected] is shown selected.
 * [accessibleLabel] names the table for a screen reader.
 */
@Composable
fun <T> UTable(
    columns: List<UColumn<T>>,
    rows: List<T>,
    key: (T) -> Any,
    accessibleLabel: String? = null,
    modifier: Modifier = Modifier,
    selected: Any? = null,
    onSelect: ((T) -> Unit)? = null,
    rowTag: ((T) -> String)? = null,
    ui: UTableUi = UTableUi(),
) {
    val tokens = UTheme.tokens
    val themed = uTableDefaults().ui
    val selectable = onSelect != null
    val roving = rememberURoving<Any>()
    val keys = rows.map(key)
    val soft = tokens.colors.variantStyle(UColor.Primary, UVariant.Soft)

    Column(
        modifier = Modifier
            .uFont(FONT_SIZE)
            .uTextColor(tokens.colors.foreground)
            .semantics(Semantics(role = if (selectable) Role.Grid else Role.Table, label = accessibleLabel))
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        Row(
            modifier = Modifier
                .semantics(Semantics(role = Role.Row))
                .border(tokens.colors.border, sides = setOf(BorderSide.Bottom), transitionMs = tokens.motion.themeMs)
                .then(themed.header)
                .then(ui.header),
        ) {
            columns.forEach { column ->
                Box(
                    modifier = Modifier
                        .width(column.width)
                        .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs)
                        .semantics(Semantics(role = Role.ColumnHeader))
                        .then(themed.cell)
                        .then(ui.cell),
                ) {
                    Label(
                        column.title,
                        align = column.align.textAlign,
                        ellipsize = true,
                        modifier = Modifier
                            .uFont(HEADER_FONT_SIZE)
                            .uTextColor(tokens.colors.mutedForeground)
                            .bold(),
                    )
                }
            }
        }

        rows.forEach { row ->
            composeKey(key(row)) {
                val rowKey = key(row)
                val isSelected = selected == rowKey
                val choose: () -> Unit = { onSelect?.invoke(row) }
                // Only a selectable table takes the focus; the others are plain rows.
                val interaction = if (onSelect == null) {
                    Modifier
                } else {
                    Modifier
                        .uRovingItem(
                            state = roving,
                            key = rowKey,
                            keys = keys,
                            selected = selected,
                            orientation = UOrientation.Vertical,
                            loop = false,
                        )
                        .onKey { event ->
                            if (event.key == Key.Enter || event.key == Key.Space) {
                                choose()
                                true
                            } else {
                                false
                            }
                        }
                        .onClick(choose)
                        .radius(tokens.radius.sm)
                        .uFocusRing()
                }
                Row(
                    modifier = Modifier
                        .then(rowTag?.let { Modifier.testTag(it(row)) } ?: Modifier)
                        .semantics(
                            Semantics(role = Role.Row, selected = if (selectable) isSelected else null),
                        )
                        .then(interaction)
                        .then(
                            if (isSelected) {
                                Modifier.uFill(soft.background, radius = tokens.radius.sm).uTextColor(soft.foreground)
                            } else {
                                Modifier
                            },
                        )
                        .then(themed.row)
                        .then(if (isSelected) themed.selectedRow.then(ui.selectedRow) else Modifier)
                        .then(ui.row),
                ) {
                    columns.forEach { column ->
                        Box(
                            modifier = Modifier
                                .width(column.width)
                                .padding(horizontal = tokens.spacing.sm, vertical = tokens.spacing.xs)
                                .semantics(Semantics(role = if (selectable) Role.GridCell else Role.Cell))
                                .then(themed.cell)
                                .then(ui.cell),
                        ) {
                            Label(column.text(row), align = column.align.textAlign, ellipsize = true)
                        }
                    }
                }
            }
        }
    }
}
