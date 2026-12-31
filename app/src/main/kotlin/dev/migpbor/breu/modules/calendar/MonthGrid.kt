package dev.migpbor.breu.modules.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** The whole weeks that have the days of a month, from [first] on. Its first and last days can be of other months. */
internal data class MonthGrid(val month: YearMonth, val first: LocalDate, val weeks: Int) {
    val last: LocalDate
        get() = first.plusDays(weeks * DAYS_OF_WEEK - 1L)

    val days: List<LocalDate>
        get() = List(weeks * DAYS_OF_WEEK) { first.plusDays(it.toLong()) }

    fun week(index: Int): List<LocalDate> = List(DAYS_OF_WEEK) { first.plusDays((index * DAYS_OF_WEEK + it).toLong()) }

    companion object {
        /** @param firstDay the one that every week starts with. */
        fun of(month: YearMonth, firstDay: DayOfWeek): MonthGrid {
            val before = (month.atDay(1).dayOfWeek.value - firstDay.value + DAYS_OF_WEEK) % DAYS_OF_WEEK
            val weeks = (before + month.lengthOfMonth() + DAYS_OF_WEEK - 1) / DAYS_OF_WEEK
            return MonthGrid(month, month.atDay(1).minusDays(before.toLong()), weeks)
        }
    }
}

/**
 * The day to select in [month], so that the selected one is always on screen: [today] in its own month, or else the
 * first one.
 */
internal fun dayIn(month: YearMonth, today: LocalDate): LocalDate =
    if (month == YearMonth.from(today)) today else month.atDay(1)

internal const val DAYS_OF_WEEK = 7
