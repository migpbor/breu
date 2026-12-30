package dev.migpbor.breu.modules.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** What is late, the order of the tasks and how their dates are written. */
@RunWith(AndroidJUnit4::class)
class TasksNowTest {
    private val now = LocalDateTime.of(2026, 12, 28, 14, 0)
    private val today = now.toLocalDate()

    private fun shown(tasks: DataResult<List<Task>>) = TasksNow(tasks, emptyList(), now, is24Hour = true)

    @Test
    fun lateOnesComeFirstThenTheOthersByDateAndTimeAndThenTheOnesWithoutADate() {
        val inOrder = listOf(
            Task("Last year", date = LocalDate.of(2025, 12, 30), time = LocalTime.of(23, 0)),
            Task("Saturday", date = today.minusDays(2)),
            Task("This morning", date = today, time = LocalTime.of(9, 0)),
            Task("All day", date = today),
            Task("Now", date = today, time = LocalTime.of(14, 0)),
            Task("Tonight", date = today, time = LocalTime.of(20, 0)),
            Task("Tomorrow", date = today.plusDays(1)),
            Task("Next year", date = LocalDate.of(2027, 1, 2), time = LocalTime.of(8, 0)),
            Task("First without a date"),
            Task("Second without a date")
        )
        val (withDate, without) = inOrder.partition { it.date != null }
        val shown = shown(DataResult.Ok(without + withDate.reversed())).inOrder
        assertEquals(inOrder, shown)
        assertEquals(listOf("Last year", "Saturday", "This morning"), shown.filter { it.isLate(now) }.map { it.title })
    }

    /** So that a tap does not move the task away from the finger. */
    @Test
    fun aFinishedTaskKeepsItsPlace() {
        val tasks = listOf(Task("One", date = today.minusDays(1)), Task("Two", date = today), Task("Three"))
        tasks.indices.forEach { index ->
            val changed = tasks.mapIndexed { i, task -> if (i == index) task.copy(isDone = true) else task }
            assertEquals(changed, shown(DataResult.Ok(changed)).inOrder)
            assertEquals(tasks - tasks[index], shown(DataResult.Ok(changed)).open)
        }
    }

    @Test
    fun nothingToReadIsNoTask() {
        assertEquals(emptyList<Task>(), shown(DataResult.Missing).inOrder)
        assertEquals(emptyList<Task>(), shown(DataResult.Invalid).inOrder)
    }

    @Test
    fun todayIsTheOneOfThePhone() {
        val millis = Instant.parse("2026-12-29T01:30:40Z").toEpochMilli()
        val lists = DataResult.Ok(listOf(TaskList("Home", ListColor.Red, id = 3)))
        fun at(zone: String) =
            TasksNow(DataResult.Missing, lists, DataResult.Ok(ClockTime(millis, zone, is24Hour = false)))
        val brazil = at("America/Sao_Paulo")
        assertEquals(LocalDateTime.of(2026, 12, 28, 22, 30), brazil.now)
        assertEquals(mapOf(3L to ListColor.Red), brazil.colors)
        assertEquals(false, brazil.is24Hour)
        assertEquals(LocalDateTime.of(2026, 12, 29, 14, 30), at("Pacific/Auckland").now)
    }

    @Test
    fun datesAreShortAndInTheOrderOfTheLanguage() {
        val date = LocalDate.of(2026, 12, 31)
        val later = LocalDate.of(2027, 1, 2)
        fun dates(language: String) = TaskDates(Locale.forLanguageTag(language), is24Hour = true)
        with(dates("pt-BR")) {
            assertEquals("31 dez", short(date, today))
            assertEquals("2 jan 2027", short(later, today))
            assertEquals("31 de dezembro", full(date, today))
            assertEquals("2 de janeiro de 2027", full(later, today))
        }
        with(dates("en-US")) {
            assertEquals("Dec 31", short(date, today))
            assertEquals("Jan 2, 2027", short(later, today))
            assertEquals("December 31", full(date, today))
        }
        assertEquals("31 Dec", dates("en-GB").short(date, today))
    }

    @Test
    fun timesFollowTheFormatOfThePhone() {
        fun of(is24Hour: Boolean) = TaskDates(Locale.US, is24Hour).of(LocalTime.of(15, 5)).replace('\u202f', ' ')
        assertEquals("15:05", of(is24Hour = true))
        assertEquals("3:05 PM", of(is24Hour = false))
    }
}
