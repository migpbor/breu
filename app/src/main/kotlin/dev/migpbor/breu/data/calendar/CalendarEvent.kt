package dev.migpbor.breu.data.calendar

import java.time.LocalDate

/**
 * One time that an event of the phone's calendars happens. A repeated event has one for each time, all with the same
 * [eventId]. [begin] and [end] are what Android has, in milliseconds: of an all-day event they are midnights in UTC, so
 * only [firstDay] and [lastDay] say when it is. [title] is empty when the event has none.
 */
data class CalendarEvent(
    val eventId: Long,
    val title: String,
    val isAllDay: Boolean,
    val begin: Long,
    val end: Long,
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    /** Its own color, or else the one of its calendar. Always opaque. */
    val color: Int
)

/** What the calendars of the phone answer about some days. */
sealed interface CalendarDays {
    /** The user did not let Breu read the calendars. */
    data object NotAllowed : CalendarDays

    /** [byDay] has only the days with events. An event of several days is in each of them. */
    data class Events(val byDay: Map<LocalDate, List<CalendarEvent>>) : CalendarDays {
        /** The events of [day]: the all-day ones and then the others by time. */
        fun on(day: LocalDate): List<CalendarEvent> = byDay[day].orEmpty()
    }
}
