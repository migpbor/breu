package dev.migpbor.breu.modules.calendar

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.clock.ClockTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone

/** The day of the phone, and how it writes a time. It changes at midnight, and not with each minute. */
internal data class Today(val date: LocalDate, val zone: ZoneId, val is24Hour: Boolean) {
    /** When [event] begins on [day], or null when it is there all day or already was the day before. */
    fun beginOn(day: LocalDate, event: CalendarEvent): LocalTime? =
        if (event.isAllDay || event.firstDay < day) null else timeOf(event.begin)

    private fun timeOf(millis: Long): LocalTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
}

/** Without the time, the date is the one that the app has. */
internal fun todayOf(time: DataResult<ClockTime>): Today {
    val clock = (time as? DataResult.Ok)?.value
    return Today(
        date = clock?.toLocal()?.toLocalDate() ?: LocalDate.now(),
        zone = clock?.let { TimeZone.getTimeZone(it.timeZone).toZoneId() } ?: ZoneId.systemDefault(),
        is24Hour = clock?.is24Hour ?: true
    )
}

/** In milliseconds, as an event has them. */
internal fun millisOf(time: DataResult<ClockTime>): Long =
    (time as? DataResult.Ok)?.value?.millis ?: System.currentTimeMillis()

/**
 * What to say of a day in one line, from its [events] in order: the next one to begin, or else one that goes on, or else
 * one of the whole day. Null when nothing is left at [now].
 */
internal fun nextOf(events: List<CalendarEvent>, now: Long): CalendarEvent? {
    val (allDay, timed) = events.partition { it.isAllDay }
    return timed.find { it.begin >= now } ?: timed.find { it.end > now } ?: allDay.firstOrNull()
}
