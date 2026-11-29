package dev.knshell.uikit.components.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.compose.Align
import dev.knshell.compose.Button
import dev.knshell.compose.Column
import dev.knshell.compose.FocusRequester
import dev.knshell.compose.Grid
import dev.knshell.compose.Key
import dev.knshell.compose.KeyEvent
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.Role
import dev.knshell.compose.Row
import dev.knshell.compose.Semantics
import dev.knshell.compose.align
import dev.knshell.compose.focusRequester
import dev.knshell.compose.focusable
import dev.knshell.compose.onFocusChange
import dev.knshell.compose.onKey
import dev.knshell.compose.semantics
import dev.knshell.compose.size
import dev.knshell.compose.testTag
import dev.knshell.compose.weight
import dev.knshell.icons.lucide.Lucide
import dev.knshell.uikit.components.element.UButton
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UDate
import dev.knshell.uikit.core.USize
import dev.knshell.uikit.core.UVariant
import dev.knshell.uikit.core.metrics
import dev.knshell.uikit.core.uFocusRing
import dev.knshell.uikit.core.uFont
import dev.knshell.uikit.core.uTextColor
import dev.knshell.uikit.core.uVariant
import dev.knshell.uikit.core.variantStyle
import dev.knshell.uikit.theme.UComponentDefaults
import dev.knshell.uikit.theme.UTheme

/** Slots of [UCalendar] an application can restyle. */
data class UCalendarUi(
    /** The whole calendar. */
    val base: Modifier = Modifier,
    /** The row with the previous button, the month title and the next button. */
    val header: Modifier = Modifier,
    /** Each day of the month. */
    val day: Modifier = Modifier,
)

data class UCalendarDefaults(
    val color: UColor = UColor.Primary,
    /** Full month names, January first. */
    val monthNames: List<String> = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    ),
    /** Weekday abbreviations, Monday first. */
    val weekdayNames: List<String> = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"),
    val previousMonthLabel: String = "Previous month",
    val nextMonthLabel: String = "Next month",
    val ui: UCalendarUi = UCalendarUi(),
) : UComponentDefaults

/** The calendar defaults of the current theme. */
@Composable
fun uCalendarDefaults(): UCalendarDefaults = UTheme.config.find() ?: UCalendarDefaults()

/** Side of one day cell, in pixels. Cells are square. */
private const val CELL = 34

/** Space between the cells of the grid. */
private const val GRID_SPACING = 2

/**
 * One month as a grid of days, with the previous and next month buttons above it. Week starts on
 * Monday. [selected] and [today] are only marked, never assumed: pass [today] yourself, the calendar
 * never reads the clock.
 *
 * The days are one Tab stop. It is the selected day if it is in this month, else [today], else the
 * first of the month; while the focus is in the grid it is the day the focus was last on. Arrows move
 * a day (Left, Right) or a week (Up, Down); Home and End go to the start and end of the week; Page Up
 * and Page Down move a month. Moving into another month calls [onMonthChange] and moves the focus to
 * the day there. Enter, Space and a click select the day. [month] is any date of the month shown.
 */
@Composable
fun UCalendar(
    selected: UDate?,
    onSelect: (UDate) -> Unit,
    month: UDate,
    onMonthChange: (UDate) -> Unit,
    modifier: Modifier = Modifier,
    today: UDate? = null,
    color: UColor = uCalendarDefaults().color,
    dayTag: ((UDate) -> String)? = null,
    ui: UCalendarUi = UCalendarUi(),
) {
    val tokens = UTheme.tokens
    val defaults = uCalendarDefaults()
    val themed = defaults.ui
    val metrics = USize.Md.metrics
    val first = UDate(month.year, month.month, 1)
    val title = "${defaults.monthNames[month.month - 1]} ${month.year}"
    val shown: (UDate) -> Boolean = { it.year == month.year && it.month == month.month }

    // The day the focus is on, while it is in the grid. It keeps the focus on that day when the
    // arrows move it, because the Tab stop follows it.
    var cursor by remember { mutableStateOf<UDate?>(null) }
    val requesters = remember { mutableMapOf<UDate, FocusRequester>() }
    val stop = listOf(cursor, selected, today).firstOrNull { it != null && shown(it) } ?: first

    fun moveTo(target: UDate) {
        cursor = target
        if (!shown(target)) onMonthChange(UDate(target.year, target.month, 1))
        requesters.getOrPut(target) { FocusRequester() }.requestFocus()
    }

    Column(
        spacing = tokens.spacing.sm,
        modifier = Modifier
            .uFont(metrics.fontSize)
            .then(themed.base)
            .then(ui.base)
            .then(modifier),
    ) {
        Row(
            spacing = tokens.spacing.sm,
            modifier = Modifier.align(h = Align.Start).then(themed.header).then(ui.header),
        ) {
            UButton(
                leadingIcon = Lucide.ChevronLeft,
                onClick = { onMonthChange(first.plusMonths(-1)) },
                variant = UVariant.Ghost,
                accessibleLabel = defaults.previousMonthLabel,
            )
            Label(title, align = 0.5f, modifier = Modifier.weight())
            UButton(
                leadingIcon = Lucide.ChevronRight,
                onClick = { onMonthChange(first.plusMonths(1)) },
                variant = UVariant.Ghost,
                accessibleLabel = defaults.nextMonthLabel,
            )
        }
        Grid(
            columns = 7,
            spacing = GRID_SPACING,
            modifier = Modifier.semantics(Semantics(role = Role.Grid, label = title)),
        ) {
            defaults.weekdayNames.forEach { name ->
                Label(
                    name,
                    align = 0.5f,
                    modifier = Modifier
                        .size(CELL, CELL)
                        .uTextColor(tokens.colors.mutedForeground)
                        .uFont(metrics.fontSize - 2)
                        .semantics(Semantics(role = Role.ColumnHeader, label = name)),
                )
            }
            // Empty cells until the weekday of the first day.
            repeat(first.dayOfWeek) {
                Label("", modifier = Modifier.size(CELL, CELL))
            }
            for (day in 1..UDate.daysInMonth(month.year, month.month)) {
                val date = UDate(month.year, month.month, day)
                val dayLabel = "$day ${defaults.monthNames[month.month - 1]} ${month.year}"
                UCalendarDay(
                    label = dayLabel,
                    text = day.toString(),
                    date = date,
                    selected = date == selected,
                    isToday = date == today,
                    tabStop = date == stop,
                    color = color,
                    requester = requesters.getOrPut(date) { FocusRequester() },
                    modifier = themed.day.then(ui.day),
                    onFocusChange = { hasFocus -> cursor = if (hasFocus) date else cursor.takeIf { it != date } },
                    onKey = { event: KeyEvent ->
                        val target = if (event.ctrl || event.alt || event.meta) null else calendarTarget(event.key, date)
                        if (target == null) {
                            false
                        } else {
                            moveTo(target)
                            true
                        }
                    },
                    onClick = { onSelect(date) },
                    tag = dayTag?.invoke(date),
                )
            }
        }
    }
}

/** A day cell: a button that is a Tab stop only when [tabStop]. Enter, Space and a click select it. */
@Composable
private fun UCalendarDay(
    label: String,
    text: String,
    date: UDate,
    selected: Boolean,
    isToday: Boolean,
    tabStop: Boolean,
    color: UColor,
    requester: FocusRequester,
    modifier: Modifier,
    onFocusChange: (Boolean) -> Unit,
    onKey: (KeyEvent) -> Boolean,
    onClick: () -> Unit,
    tag: String?,
) {
    val tokens = UTheme.tokens
    val style = when {
        selected -> tokens.colors.variantStyle(color, UVariant.Solid)
        isToday -> tokens.colors.variantStyle(color, UVariant.Outline)
        // Ordinary days are text of the theme: the colour marks the selected day and today.
        else -> tokens.colors.variantStyle(UColor.Neutral, UVariant.Ghost)
    }
    Button(
        modifier = Modifier
            .size(CELL, CELL)
            .uVariant(style, radius = tokens.radius.md, interactive = true)
            .uFont(USize.Md.metrics.fontSize)
            .uFocusRing()
            .focusRequester(requester)
            .focusable(tabStop)
            .onFocusChange(onFocusChange)
            // Keys the day does not use (Enter, Space) pass on to the button, which selects.
            .onKey(capture = true, handler = onKey)
            .semantics(Semantics(role = Role.GridCell, label = label, selected = selected))
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
            .then(modifier),
        onClick = onClick,
    ) {
        Label(text, align = 0.5f, modifier = Modifier.align(Align.Center))
    }
}

/** The day [key] leads to from [date], or `null` when the key does not move in a calendar. */
private fun calendarTarget(key: Key, date: UDate): UDate? = when (key) {
    Key.Left -> date.plusDays(-1)
    Key.Right -> date.plusDays(1)
    Key.Up -> date.plusDays(-7)
    Key.Down -> date.plusDays(7)
    Key.Home -> date.plusDays(-date.dayOfWeek)
    Key.End -> date.plusDays(6 - date.dayOfWeek)
    Key.PageUp -> date.plusMonths(-1)
    Key.PageDown -> date.plusMonths(1)
    else -> null
}
