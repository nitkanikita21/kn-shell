package dev.knshell.uikit.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UDateTest {

    @Test
    fun `knows the day of the week`() {
        assertEquals(3, UDate(1970, 1, 1).dayOfWeek) // Thursday
        assertEquals(6, UDate(2026, 11, 29).dayOfWeek) // Sunday
        assertEquals(0, UDate(2000, 1, 3).dayOfWeek) // Monday
        assertEquals(2, UDate(1969, 12, 31).dayOfWeek) // Wednesday
    }

    @Test
    fun `moves by days across months and leap days`() {
        assertEquals(UDate(2024, 2, 29), UDate(2024, 2, 28).plusDays(1))
        assertEquals(UDate(2025, 3, 1), UDate(2025, 2, 28).plusDays(1))
        assertEquals(UDate(2025, 12, 31), UDate(2026, 1, 1).plusDays(-1))
        var day = UDate(1999, 1, 1)
        repeat(1500) { step ->
            assertEquals(day, UDate(1999, 1, 1).plusDays(step))
            day = if (day.day < UDate.daysInMonth(day.year, day.month)) day.copy(day = day.day + 1)
            else if (day.month < 12) UDate(day.year, day.month + 1, 1)
            else UDate(day.year + 1, 1, 1)
        }
    }

    @Test
    fun `moves by months and keeps to the length of the month`() {
        assertEquals(UDate(2026, 2, 28), UDate(2026, 1, 31).plusMonths(1))
        assertEquals(UDate(2025, 11, 30), UDate(2026, 1, 30).plusMonths(-2))
        assertEquals(UDate(2027, 1, 15), UDate(2026, 1, 15).plusMonths(12))
    }

    @Test
    fun `orders days and rejects those that do not exist`() {
        assertEquals(listOf(UDate(2025, 12, 31), UDate(2026, 1, 1)), listOf(UDate(2026, 1, 1), UDate(2025, 12, 31)).sorted())
        assertEquals("2026-03-09", UDate(2026, 3, 9).toString())
        assertFailsWith<IllegalArgumentException> { UDate(2026, 2, 29) }
        assertFailsWith<IllegalArgumentException> { UDate(2026, 13, 1) }
    }
}
