package dev.migpbor.breu.modules.clock

import android.icu.text.DateFormat
import android.icu.util.TimeZone
import dev.migpbor.breu.data.clock.ClockTime
import java.text.FieldPosition
import java.util.Date
import java.util.Locale

/**
 * @param dayPeriod where [time] has its AM or PM; empty in the 24 hour format.
 * @param shortDate the day of the week, the day and the month, shortened.
 */
internal data class ClockText(val time: String, val dayPeriod: IntRange, val date: String, val shortDate: String)

/** Writes the time and the date the way [locale] does, in the order and with the words it uses. */
internal fun ClockTime.toText(locale: Locale): ClockText {
    val date = Date(millis)

    fun format(skeleton: String) = DateFormat.getInstanceForSkeleton(skeleton, locale).also {
        it.timeZone = TimeZone.getTimeZone(timeZone)
    }

    val dayPeriod = FieldPosition(DateFormat.Field.AM_PM)
    val time = format(if (is24Hour) "Hm" else "hm").format(date, StringBuffer(), dayPeriod).toString()
    return ClockText(
        time = time,
        dayPeriod = dayPeriod.beginIndex until dayPeriod.endIndex,
        date = format("EEEEMMMMd").format(date),
        shortDate = format("EEEMMMd").format(date)
    )
}
