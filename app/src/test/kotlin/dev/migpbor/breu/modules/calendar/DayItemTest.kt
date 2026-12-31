package dev.migpbor.breu.modules.calendar

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayItemTest {
    private val day = LocalDate.of(2026, 12, 28)
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val today = Today(day, zone, is24Hour = true)

    private fun event(title: String, hour: Int, isAllDay: Boolean = false, firstDay: LocalDate = day): CalendarEvent {
        val begin = firstDay.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return CalendarEvent(1, title, isAllDay, begin, begin + 3_600_000, firstDay, day, color = 0)
    }

    private fun titles(items: List<DayItem>) = items.map {
        when (it) {
            is DayItem.Event -> it.event.title
            is DayItem.ToDo -> it.task.title
        }
    }

    @Test
    fun aTaskWithoutADateIsInNoDay() {
        val tasks = DatedTasks.of(
            DataResult.Ok(
                listOf(Task("Some day", id = 1), Task("Today", date = day, id = 2), Task("Done", true, day, id = 3))
            ),
            DataResult.Missing
        )
        assertEquals(listOf("Today", "Done"), tasks.byDay.values.flatten().map { it.title })
        assertEquals(setOf(day), tasks.byDay.keys)
        assertEquals(emptyList<DayItem>(), today.itemsOf(day.plusDays(1), emptyList(), tasks))
    }

    /** The all-day events, the tasks without a time, and then the rest by time. */
    @Test
    fun everythingIsInTheOrderOfTheDay() {
        val events = listOf(
            event("Holiday", 0, isAllDay = true),
            event("Since yesterday", 22, firstDay = day.minusDays(1)),
            event("Dentist", 9),
            event("Dinner", 19)
        )
        val tasks = listOf(
            Task("Pay", date = day, time = LocalTime.of(14, 0)),
            Task("Bread", isDone = true, date = day),
            Task("At nine", date = day, time = LocalTime.of(9, 0)),
            Task("Early", date = day, time = LocalTime.of(7, 30)),
            Task("Call", date = day)
        )
        val items = today.itemsOf(day, events, DatedTasks.of(DataResult.Ok(tasks), DataResult.Missing))
        assertEquals(
            listOf("Holiday", "Since yesterday", "Bread", "Call", "Early", "Dentist", "At nine", "Pay", "Dinner"),
            titles(items)
        )
        assertEquals(listOf(null, null, null, null, 7, 9, 9, 14, 19), items.map { it.time?.hour })
    }

    @Test
    fun aTaskHasTheColorOfItsList() {
        val tasks = DataResult.Ok(listOf(Task("A", date = day, listId = 7), Task("B", date = day)))
        val lists = DataResult.Ok(listOf(TaskList("Home", ListColor.Yellow, id = 7)))
        fun colors(tasks: DatedTasks) = today.itemsOf(day, emptyList(), tasks).map { (it as DayItem.ToDo).color }
        assertEquals(listOf(ListColor.Yellow, null), colors(DatedTasks.of(tasks, lists)))
        assertEquals("The lists are not known", listOf(null, null), colors(DatedTasks.of(tasks, DataResult.Invalid)))
    }

    @Test
    fun onlyTasksThatCannotBeReadAreUnreadable() {
        assertTrue(DatedTasks.of(DataResult.Missing, DataResult.Missing).areReadable)
        assertFalse(DatedTasks.of(DataResult.Invalid, DataResult.Invalid).areReadable)
    }
}
