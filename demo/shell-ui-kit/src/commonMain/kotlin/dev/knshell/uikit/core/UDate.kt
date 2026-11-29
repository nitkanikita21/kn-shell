// ---------------------------------------------------------------------------
// A day of the Gregorian calendar and the arithmetic a calendar needs: no time of day, no time zone.
// ---------------------------------------------------------------------------

package dev.knshell.uikit.core

/** The day [day] of the month [month] (1 to 12) of [year]. */
data class UDate(val year: Int, val month: Int, val day: Int) : Comparable<UDate> {
    init {
        require(month in 1..12) { "month $month is not 1 to 12" }
        require(day in 1..daysInMonth(year, month)) { "$year-$month has no day $day" }
    }

    /** The day of the week, from 0 for Monday to 6 for Sunday. */
    val dayOfWeek: Int get() = (toEpochDay() + THURSDAY).mod(7L).toInt()

    /** This day moved by [days], which may be negative. */
    fun plusDays(days: Int): UDate = fromEpochDay(toEpochDay() + days)

    /** The same day [months] away; a day the month lacks becomes its last one. */
    fun plusMonths(months: Int): UDate {
        val index = year * 12 + (month - 1) + months
        val newYear = index.floorDiv(12)
        val newMonth = index.mod(12) + 1
        return UDate(newYear, newMonth, minOf(day, daysInMonth(newYear, newMonth)))
    }

    override fun compareTo(other: UDate): Int = toEpochDay().compareTo(other.toEpochDay())

    /** `2026-03-09`. */
    override fun toString(): String =
        "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

    /** Days since 1970-01-01. */
    private fun toEpochDay(): Long {
        // Years that begin in March put the leap day last, which keeps the month lengths regular.
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = y.floorDiv(400L)
        val yearOfEra = y - era * 400
        val monthFromMarch = (month + 9) % 12
        val dayOfYear = (153 * monthFromMarch + 2) / 5 + day - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return era * DAYS_IN_ERA + dayOfEra - EPOCH_OFFSET
    }

    companion object {
        private const val THURSDAY = 3
        private const val DAYS_IN_ERA = 146097L
        private const val EPOCH_OFFSET = 719468L

        /** How many days the month [month] of [year] has. */
        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

        private fun fromEpochDay(epochDay: Long): UDate {
            val shifted = epochDay + EPOCH_OFFSET
            val era = shifted.floorDiv(DAYS_IN_ERA)
            val dayOfEra = shifted - era * DAYS_IN_ERA
            val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val monthFromMarch = (5 * dayOfYear + 2) / 153
            val day = (dayOfYear - (153 * monthFromMarch + 2) / 5 + 1).toInt()
            val month = (if (monthFromMarch < 10) monthFromMarch + 3 else monthFromMarch - 9).toInt()
            val year = (yearOfEra + era * 400 + if (month <= 2) 1 else 0).toInt()
            return UDate(year, month, day)
        }
    }
}
