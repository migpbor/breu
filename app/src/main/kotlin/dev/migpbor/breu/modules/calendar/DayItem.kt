package dev.migpbor.breu.modules.calendar

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import java.time.LocalDate
import java.time.LocalTime

/**
 * The tasks that have a date, by that date. The others are in no day, so the calendar never has them.
 *
 * @param colors of the lists, by their id. Empty also while the lists cannot be read.
 * @param areReadable false when the tasks cannot be read, and then there is none here.
 */
internal data class DatedTasks(
    val byDay: Map<LocalDate, List<Task>>,
    val colors: Map<Long, ListColor>,
    val areReadable: Boolean
) {
    companion object {
        fun of(tasks: DataResult<List<Task>>, lists: DataResult<List<TaskList>>) = DatedTasks(
            byDay = buildMap<LocalDate, MutableList<Task>> {
                (tasks as? DataResult.Ok)?.value?.forEach { task ->
                    task.date?.let { getOrPut(it, ::mutableListOf) += task }
                }
            },
            colors = (lists as? DataResult.Ok)?.value.orEmpty().associate { it.id to it.color },
            areReadable = tasks != DataResult.Invalid
        )
    }
}

/** One thing on a day of the calendar. */
internal sealed interface DayItem {
    /** When it begins on that day, or null when it has no time there. */
    val time: LocalTime?

    data class Event(val event: CalendarEvent, override val time: LocalTime?) : DayItem

    /** @param color of its list, or null without one. @param begin its [time] in milliseconds, as an event has it. */
    data class ToDo(val task: Task, val color: ListColor?, val begin: Long?) : DayItem {
        override val time get() = task.time
    }
}

/**
 * What [day] has, in the order of the calendar: the [events] that are there all day, the tasks without a time, and then
 * the rest by time.
 *
 * @param events of that day, in their order.
 */
internal fun Today.itemsOf(day: LocalDate, events: List<CalendarEvent>, tasks: DatedTasks): List<DayItem> {
    val dated = tasks.byDay[day].orEmpty()
    val items = events.map { DayItem.Event(it, beginOn(day, it)) } + dated.map { task ->
        DayItem.ToDo(task, tasks.colors[task.listId], task.time?.let { millisOf(day, it) })
    }
    // What is equal here stays as it was, so an event comes before a task of the same time.
    return items.sortedWith(compareBy({ it.group }, { if (it.time == null) null else it.begin }))
}

private val DayItem.group: Int
    get() = when {
        time != null -> 2
        this is DayItem.ToDo -> 1
        else -> 0
    }

private val DayItem.begin: Long?
    get() = when (this) {
        is DayItem.Event -> event.begin.takeUnless { event.isAllDay }
        is DayItem.ToDo -> begin
    }

/**
 * What to say of a day in one line, from its [items] in order: the next one to begin, or else an event that goes on, or
 * else one of the whole day or a task that is still open. Null when nothing is left at [now].
 */
internal fun nextOf(items: List<DayItem>, now: Long): DayItem? {
    val left = items.filterNot { it is DayItem.ToDo && it.task.isDone }
    return left.find { item -> item.begin.let { it != null && it >= now } }
        ?: left.find { it is DayItem.Event && !it.event.isAllDay && it.event.end > now }
        ?: left.find { it is DayItem.ToDo || (it is DayItem.Event && it.event.isAllDay) }
}

/**
 * The event that matters now, from the [items] of today in order: the first one that is not over, so it stays until it
 * ends, also while another one begins. One of the whole day never is, and a task is no event.
 */
internal fun currentOrNextEvent(items: List<DayItem>, now: Long): DayItem.Event? =
    items.filterIsInstance<DayItem.Event>().find { (event) ->
        // One without a length still comes until its minute.
        !event.isAllDay && (event.end > now || event.begin >= now)
    }
