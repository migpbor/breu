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

    /** In milliseconds, as an event has it. Later than [time] where the clock skips that hour. */
    fun millisOf(day: LocalDate, time: LocalTime): Long = day.atTime(time).atZone(zone).toInstant().toEpochMilli()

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
