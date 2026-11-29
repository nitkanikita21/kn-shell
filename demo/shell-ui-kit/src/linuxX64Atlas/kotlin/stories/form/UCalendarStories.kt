package stories.form

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.knshell.atlas.dsl.group
import dev.knshell.atlas.play.Play
import dev.knshell.compose.Key
import dev.knshell.compose.Label
import dev.knshell.compose.Modifier
import dev.knshell.compose.testTag
import dev.knshell.inspect.InteractionState
import dev.knshell.uikit.components.form.UCalendar
import dev.knshell.uikit.components.form.UCalendarDefaults
import dev.knshell.uikit.core.UColor
import dev.knshell.uikit.core.UDate
import dev.knshell.uikit.theme.UTheme
import dev.knshell.uikit.theme.UThemeConfig
import stories.support.SampleRow
import stories.support.Samples

/** The month every sample shows. */
private val SHOWN = UDate(2026, 3, 1)

/** A fixed day for "today": stories never read the clock. */
private val TODAY = UDate(2026, 3, 18)

/**
 * A calendar that keeps its own selection and month, with the selected day written under it. Only a
 * [tagged] sample carries the test tags `calendar` and `readout`.
 */
@Composable
private fun SampleCalendar(
    color: UColor = UColor.Primary,
    today: UDate? = TODAY,
    initialSelected: UDate? = UDate(2026, 3, 9),
    tagged: Boolean = true,
) {
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var month by remember { mutableStateOf(SHOWN) }
    Samples {
        UCalendar(
            selected = selected,
            onSelect = { selected = it },
            month = month,
            onMonthChange = { month = it },
            today = today,
            color = color,
            dayTag = { day: UDate -> "day-$day" }.takeIf { tagged },
            modifier = if (tagged) Modifier.testTag("calendar") else Modifier,
        )
        Label(
            "Selected: ${selected ?: "none"}",
            align = 0f,
            modifier = if (tagged) Modifier.testTag("readout") else Modifier,
        )
    }
}

val uCalendarStories = group("UCalendar", category = "Form") {
    docs(
        "One month as a grid, Monday first, with the month buttons above it. One Tab stop among the days: " +
            "arrows move a day or a week, Home and End the week, Page Up and Page Down a month.",
    )

    val color by enum(UColor.Primary)

    render { v ->
        SampleCalendar(color = v[color])
    }

    story("Playground")

    variants("Colors") { axis(color) }

    story(
        "States",
        states = listOf(InteractionState.Hover, InteractionState.Focus),
        stateTarget = "day-2026-03-09",
    ) {
        SampleCalendar()
    }

    story(
        "Keyboard",
        play = Play {
            focus("day-2026-03-09")
            expect("day-2026-03-09").focused().selected()
            press(Key.Right)
            expect("day-2026-03-10").focused()
            press(Key.Down)
            expect("day-2026-03-17").focused()
            // The week ends on the Sunday, 17 March is a Tuesday.
            press(Key.End)
            expect("day-2026-03-22").focused()
            press(Key.Up)
            expect("day-2026-03-15").focused()
            press(Key.Home)
            expect("day-2026-03-09").focused()
            // Page Down moves to April and keeps the day; the focus follows it there.
            press(Key.PageDown)
            expect("day-2026-04-09").focused()
            press(Key.PageUp)
            expect("day-2026-03-09").focused()
            press(Key.Up)
            expect("day-2026-03-02").focused()
            // A week back from 2 March is 23 February: the calendar shows February.
            press(Key.Up)
            expect("day-2026-02-23").focused()
            press(Key.Enter)
            expect("readout").text("Selected: 2026-02-23")
            expect("day-2026-02-23").selected()
            snapshot("keyboard")
        },
    ) {
        SampleCalendar()
    }

    story(
        "Accessibility",
        play = Play {
            expect("day-2026-03-09").role("gridcell").name("9 March 2026").selected()
            expect("day-2026-03-18").role("gridcell").name("18 March 2026").selected(false)
        },
    ) {
        SampleCalendar()
    }

    story("Examples") {
        Samples {
            SampleRow("defaults from the theme: UThemeConfig(UCalendarDefaults(…))") {
                UTheme(
                    config = UThemeConfig(
                        UCalendarDefaults(
                            color = UColor.Success,
                            previousMonthLabel = "Earlier month",
                            nextMonthLabel = "Later month",
                        ),
                    ),
                ) {
                    SampleCalendar(color = UColor.Success, tagged = false)
                }
            }
        }
    }
}
