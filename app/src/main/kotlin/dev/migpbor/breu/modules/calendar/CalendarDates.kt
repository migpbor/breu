package dev.migpbor.breu.modules.calendar

import android.icu.text.DateFormatSymbols
import android.icu.text.DateTimePatternGenerator
import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

/** Writes the dates of the calendar in the order and with the words of [locale]. */
internal class CalendarDates(private val locale: Locale, is24Hour: Boolean) {
    private val patterns = DateTimePatternGenerator.getInstance(locale)
    private val time = format(patterns.getBestPattern(if (is24Hour) "Hm" else "hm"))
    private val month = format("LLLL")
    private val monthAndYear = format(patterns.getBestPattern("yMMMM"))
    private val weekday = format("cccc")
    private val whole = format(patterns.getBestPattern("yMMMMEEEEd"))

    /** Only another year than the one of [today] is written. */
    fun month(month: YearMonth, today: LocalDate): String =
        (if (month.year == today.year) this.month else monthAndYear).of(month.atDay(1)).asTitle()

    /** As in docs/design/calendar, which has the short name of a Portuguese one, such as "Quinta". */
    fun weekday(day: LocalDate): String = weekday.of(day).substringBefore('-').asTitle()

    /** For screen readers. */
    fun whole(day: LocalDate): String = whole.of(day)

    fun of(time: LocalTime): String =
        this.time.format(Date(LocalDate.ofEpochDay(0).atTime(time).toInstant(ZoneOffset.UTC).toEpochMilli()))

    /** One letter for each day of a week that starts with [first]. */
    fun weekLetters(first: DayOfWeek): List<String> {
        val names = DateFormatSymbols(locale).getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.NARROW)
        // Sunday is the first one there.
        return List(DAYS_OF_WEEK) { names[first.plus(it.toLong()).value % DAYS_OF_WEEK + 1] }
    }

    private fun String.asTitle() = replaceFirstChar { it.titlecase(locale) }

    private fun SimpleDateFormat.of(day: LocalDate) =
        format(Date(day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()))

    /** The date has no time zone, so it is written in the one that it is read in here. */
    private fun format(pattern: String) =
        SimpleDateFormat(pattern, locale).also { it.timeZone = TimeZone.getTimeZone("GMT") }
}
