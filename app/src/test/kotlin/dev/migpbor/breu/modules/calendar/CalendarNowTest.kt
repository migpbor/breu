package dev.migpbor.breu.modules.calendar

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.data.tasks.Task
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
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
    fun theMarkedEventIsTheFirstOneThatIsNotOver() {
        fun markedAt(hour: Int, minute: Int = 0, vararg events: CalendarEvent): String? {
            val call = Task("Call", date = day, time = LocalTime.of(8, 0))
            val tasks = DatedTasks(mapOf(day to listOf(call)), emptyMap(), areReadable = true)
            val items = Today(day, ZoneOffset.UTC, true).itemsOf(day, events.toList(), tasks)
            return currentOrNextEvent(items, millis(day, hour, minute))?.event?.title
        }

        val all = arrayOf(holiday, dentist, dinner)
        assertEquals("Not the whole day, and not a task", "Dentist", markedAt(7, 0, *all))
        assertEquals("It goes on", "Dentist", markedAt(10, 29, *all))
        assertEquals("It ended", "Dinner", markedAt(10, 30, *all))
        assertEquals(null, markedAt(21, 0, *all))
        val lunch = event("Lunch", millis(day, 10), millis(day, 12))
        assertEquals("It stays until it ends", "Dentist", markedAt(10, 15, dentist, lunch))
        assertEquals("The other one still goes on", "Lunch", markedAt(10, 30, dentist, lunch))
        val party = event("Party", millis(day.minusDays(1), 22), millis(day, 3), firstDay = day.minusDays(1))
        assertEquals("Since yesterday", "Party", markedAt(2, 59, party, dentist))
        assertEquals("Dentist", markedAt(3, 0, party, dentist))
        val alarm = event("Alarm", millis(day, 9), millis(day, 9))
        assertEquals("Without a length", "Alarm", markedAt(9, 0, alarm, dentist))
        assertEquals("Dentist", markedAt(9, 1, alarm, dentist))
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

    /** When a new event on [day] starts, asked at [now], both as the clock in [zone] has them. */
    private fun newEvent(now: String, zone: String, day: String = now.substringBefore('T')): String {
        val place = ZoneId.of(zone)
        val clock = ClockTime(OffsetDateTime.parse(now).toInstant().toEpochMilli(), zone, is24Hour = true)
        val begin = Instant.ofEpochMilli(clock.newEventOn(LocalDate.parse(day)))
        return begin.atZone(place).toOffsetDateTime().toString()
    }

    @Test
    fun aNewEventStartsAtTheNextFullHourOfToday() {
        assertEquals("2026-12-28T15:00-03:00", newEvent("2026-12-28T14:01-03:00", SAO_PAULO))
        assertEquals(
            "Not the one that just began",
            "2026-12-28T15:00-03:00",
            newEvent("2026-12-28T14:00-03:00", SAO_PAULO)
        )
        assertEquals("On the next day", "2026-12-29T00:00-03:00", newEvent("2026-12-28T23:00-03:00", SAO_PAULO))
        assertEquals("In the next year", "2027-01-01T00:00-03:00", newEvent("2026-12-31T23:59-03:00", SAO_PAULO))
        assertEquals(
            "Full on the clock there",
            "2026-12-28T15:00+05:30",
            newEvent("2026-12-28T14:10+05:30", "Asia/Kolkata")
        )
    }

    @Test
    fun aNewEventStartsAtNineOfAnyOtherDay() {
        assertEquals("2026-12-31T09:00-03:00", newEvent("2026-12-28T23:30-03:00", SAO_PAULO, day = "2026-12-31"))
        assertEquals("2026-12-29T09:00-03:00", newEvent("2026-12-28T23:30-03:00", SAO_PAULO, day = "2026-12-29"))
        assertEquals(
            "A past one too",
            "2026-12-01T09:00-03:00",
            newEvent("2026-12-28T14:10-03:00", SAO_PAULO, day = "2026-12-01")
        )
        assertEquals(
            "With the hour of that day",
            "2026-07-01T09:00+01:00",
            newEvent("2026-03-01T14:10Z", LONDON, day = "2026-07-01")
        )
    }

    /** On March 29, 2026, the clock goes from 1:00 to 2:00 in London, and on October 25 it has 1:00 twice. */
    @Test
    fun aNewEventIsNeverInAnHourThatTheClockSkips() {
        assertEquals("2026-03-29T02:00+01:00", newEvent("2026-03-29T00:30Z", LONDON))
        assertEquals("2026-10-25T01:00Z", newEvent("2026-10-25T01:30+01:00", LONDON))
    }

    private companion object {
        const val SAO_PAULO = "America/Sao_Paulo"
        const val LONDON = "Europe/London"
    }
}
