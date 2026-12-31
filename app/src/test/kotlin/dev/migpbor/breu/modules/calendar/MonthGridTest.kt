package dev.migpbor.breu.modules.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthGridTest {
    private fun grid(month: String, firstDay: DayOfWeek) = MonthGrid.of(YearMonth.parse(month), firstDay)

    private fun assertGrid(month: String, firstDay: DayOfWeek, weeks: Int, first: String, last: String) {
        val grid = grid(month, firstDay)
        assertEquals("$month from $firstDay", weeks, grid.weeks)
        assertEquals(LocalDate.parse(first), grid.first)
        assertEquals(LocalDate.parse(last), grid.last)
        // Every day once, in order, and whole weeks.
        val days = (0 until weeks).flatMap { grid.week(it) }
        assertEquals(grid.first.datesUntil(grid.last.plusDays(1)).toList(), days)
        assertEquals((0 until weeks).map { firstDay }, (0 until weeks).map { grid.week(it).first().dayOfWeek })
        assertEquals(YearMonth.parse(month).lengthOfMonth(), days.count { YearMonth.from(it) == grid.month })
    }

    @Test
    fun aMonthHasFourFiveOrSixWeeksThatStartOnSunday() {
        assertGrid("2026-02", DayOfWeek.SUNDAY, weeks = 4, "2026-02-01", "2026-02-28")
        assertGrid("2026-09", DayOfWeek.SUNDAY, weeks = 5, "2026-08-30", "2026-10-03")
        assertGrid("2026-08", DayOfWeek.SUNDAY, weeks = 6, "2026-07-26", "2026-09-05")
    }

    @Test
    fun aMonthHasFourFiveOrSixWeeksThatStartOnMonday() {
        assertGrid("2027-02", DayOfWeek.MONDAY, weeks = 4, "2027-02-01", "2027-02-28")
        assertGrid("2026-09", DayOfWeek.MONDAY, weeks = 5, "2026-08-31", "2026-10-04")
        assertGrid("2026-11", DayOfWeek.MONDAY, weeks = 6, "2026-10-26", "2026-12-06")
        // The same month, one week shorter.
        assertGrid("2026-11", DayOfWeek.SUNDAY, weeks = 5, "2026-11-01", "2026-12-05")
    }

    @Test
    fun theWeeksGoOnIntoAnotherYear() {
        assertGrid("2026-12", DayOfWeek.SUNDAY, weeks = 5, "2026-11-29", "2027-01-02")
        assertGrid("2027-01", DayOfWeek.MONDAY, weeks = 5, "2026-12-28", "2027-01-31")
    }

    /** In some countries the week starts on Saturday. */
    @Test
    fun theWeekCanStartOnSaturday() = assertGrid("2026-08", DayOfWeek.SATURDAY, weeks = 5, "2026-08-01", "2026-09-04")

    @Test
    fun aMonthOpensOnItsFirstDayAndTheOneOfTodayOnToday() {
        val today = LocalDate.of(2026, 12, 28)
        assertEquals(today, dayIn(YearMonth.of(2026, 12), today))
        assertEquals(LocalDate.of(2027, 1, 1), dayIn(YearMonth.of(2027, 1), today))
        assertEquals(LocalDate.of(2025, 12, 1), dayIn(YearMonth.of(2025, 12), today))
    }

    private fun assertWeek(day: String, firstDay: DayOfWeek, first: String, last: String) {
        val week = MonthGrid.weekOf(LocalDate.parse(day), firstDay)
        assertEquals(listOf(LocalDate.parse(first), LocalDate.parse(last)), listOf(week.first, week.last))
        assertEquals(week.first.datesUntil(week.last.plusDays(1)).toList(), week.days)
        assertEquals("The month of the day", YearMonth.from(LocalDate.parse(day)), week.month)
    }

    @Test
    fun aWeekStartsOnTheFirstDayAndGoesOnIntoAnotherMonthAndYear() {
        assertWeek("2026-12-27", DayOfWeek.SUNDAY, "2026-12-27", "2027-01-02")
        assertWeek("2026-12-28", DayOfWeek.SUNDAY, "2026-12-27", "2027-01-02")
        assertWeek("2027-01-02", DayOfWeek.SUNDAY, "2026-12-27", "2027-01-02")
        assertWeek("2027-01-02", DayOfWeek.MONDAY, "2026-12-28", "2027-01-03")
        assertWeek("2026-08-31", DayOfWeek.SATURDAY, "2026-08-29", "2026-09-04")
    }

    @Test
    fun aWeekOpensOnItsFirstDayAndTheOneOfTodayOnToday() {
        val today = LocalDate.of(2026, 12, 28)
        val first = LocalDate.of(2026, 12, 27)
        assertEquals(today, dayInWeek(first, today))
        assertEquals("Its first day", first, dayInWeek(first, first))
        assertEquals("Its last day", first.plusDays(6), dayInWeek(first, first.plusDays(6)))
        assertEquals(first.plusWeeks(1), dayInWeek(first.plusWeeks(1), today))
        assertEquals(first.minusWeeks(1), dayInWeek(first.minusWeeks(1), today))
    }
}
