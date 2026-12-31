package dev.migpbor.breu.modules.calendar

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.data.tasks.Task
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarNowTest {
    private val day = LocalDate.of(2026, 12, 28)

    private fun millis(day: LocalDate, hour: Int, minute: Int = 0) =
        LocalDateTime.of(day, LocalTime.of(hour, minute)).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun event(title: String, begin: Long, end: Long, isAllDay: Boolean = false, firstDay: LocalDate = day) =
        CalendarEvent(1, title, isAllDay, begin, end, firstDay, lastDay = day, color = 0)

    private val holiday = event("Holiday", millis(day, 0), millis(day.plusDays(1), 0), isAllDay = true)
    private val dentist = event("Dentist", millis(day, 9, 30), millis(day, 10, 30))
    private val dinner = event("Dinner", millis(day, 19), millis(day, 21))

    private fun nextAt(hour: Int, minute: Int = 0, vararg events: CalendarEvent) =
        nextAt(hour, minute, *events, task = null)

    /** The title of what comes next. */
    private fun nextAt(hour: Int, minute: Int = 0, vararg events: CalendarEvent, task: Task?): String? {
        val tasks = DatedTasks(mapOf(day to listOfNotNull(task)), emptyMap(), areReadable = true)
        val next =
            nextOf(Today(day, ZoneOffset.UTC, true).itemsOf(day, events.toList(), tasks), millis(day, hour, minute))
        return when (next) {
            is DayItem.Event -> next.event.title
            is DayItem.ToDo -> next.task.title
            null -> null
        }
    }

    @Test
    fun theNextEventIsTheFirstOneThatHasNotBegun() {
        val all = arrayOf(holiday, dentist, dinner)
        assertEquals("Dentist", nextAt(8, 0, *all))
        assertEquals("At its very minute", "Dentist", nextAt(9, 30, *all))
        assertEquals("It goes on, but another one comes", "Dinner", nextAt(9, 31, *all))
        assertEquals("Nothing else comes", "Dinner", nextAt(20, 59, *all))
        assertEquals("The whole day is left", "Holiday", nextAt(21, 0, *all))
        assertEquals(null, nextAt(21, 0, dentist, dinner))
        assertEquals(null, nextAt(8))
    }

    @Test
    fun anOpenTaskIsNextToo() {
        val call = Task("Call", date = day, time = LocalTime.of(14, 0))
        assertEquals("Call", nextAt(10, 0, dentist, dinner, task = call))
        assertEquals("Its time has passed, and dinner comes", "Dinner", nextAt(15, 0, dentist, dinner, task = call))
        assertEquals("It is late, and still to do", "Call", nextAt(22, 0, dentist, dinner, task = call))
        assertEquals("Without a time it is for the whole day", "Call", nextAt(22, 0, task = call.copy(time = null)))
        assertEquals("Holiday", nextAt(22, 0, holiday, task = call.copy(time = null)))
        assertEquals(
            "A finished one never is",
            "Dinner",
            nextAt(10, 0, dentist, dinner, task = call.copy(isDone = true))
        )
        assertEquals(null, nextAt(8, 0, task = call.copy(isDone = true)))
    }

    @Test
    fun anEventHasATimeOnlyOnTheDayWhenItBegins() {
        val today = Today(day, ZoneOffset.UTC, is24Hour = true)
        assertEquals(LocalTime.of(9, 30), today.beginOn(day, dentist))
        assertEquals(null, today.beginOn(day, holiday))
        val party = event("Party", millis(day.minusDays(1), 22), millis(day, 3), firstDay = day.minusDays(1))
        assertEquals(LocalTime.of(22, 0), today.beginOn(day.minusDays(1), party))
        assertEquals("It already was there", null, today.beginOn(day, party))
    }

    @Test
    fun theDayIsTheOneOfTheTimeZoneOfTheClock() {
        val time = millis(day, 1)
        fun dateIn(zone: String) = todayOf(DataResult.Ok(ClockTime(time, zone, is24Hour = false))).date
        assertEquals(day, dateIn("UTC"))
        assertEquals(day.minusDays(1), dateIn("America/Sao_Paulo"))
    }
}
