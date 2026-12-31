package dev.migpbor.breu.data.rss

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

private const val MAX_DATE_LENGTH = 100
private const val TIME = "([0-9]{1,2}):([0-9]{2})(?::([0-9]{2})(?:[.,][0-9]+)?)?\\s*(.*)"

/** As in `Tue, 03 Jun 2025 09:39:21 GMT`. The day of the week is not read, because some feeds have it wrong. */
private val RSS_DATE =
    Regex("(?:[^0-9]*\\s)?([0-9]{1,2})[\\s-]+([A-Za-z]{3})[a-z]*[\\s-]+([0-9]{4}|[0-9]{2})(?:\\s+$TIME)?")

/** As in `2025-06-03T09:39:21Z`. */
private val ATOM_DATE = Regex("([0-9]{4})-([0-9]{2})-([0-9]{2})(?:[Tt\\s]\\s*$TIME)?")
private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val OFFSET = Regex("([+-])([0-9]{2}):?([0-9]{2})")

/** The ones that the standard of the dates of RSS names. Any other is read as UTC, as it says. */
private val ZONES = mapOf(
    "EST" to -5,
    "EDT" to -4,
    "CST" to -6,
    "CDT" to -5,
    "MST" to -7,
    "MDT" to -6,
    "PST" to -8,
    "PDT" to -7
)

/** Reads the dates of RSS and of Atom, in any feed. A date without a time or a zone is read as midnight or UTC. */
internal fun feedDate(text: String): Instant? {
    val date = text.trim().takeIf { it.length <= MAX_DATE_LENGTH } ?: return null
    val rss = RSS_DATE.matchEntire(date)
    val parts = (rss ?: ATOM_DATE.matchEntire(date) ?: return null).groupValues
    val time = parts.drop(4)
    return try {
        LocalDateTime.of(
            if (rss != null) fullYear(parts[3]) else parts[1].toInt(),
            if (rss != null) MONTHS.indexOf(parts[2].lowercase()) + 1 else parts[2].toInt(),
            (if (rss != null) parts[1] else parts[3]).toInt(),
            time[0].ifEmpty { "0" }.toInt(),
            time[1].ifEmpty { "0" }.toInt(),
            // A minute can have a second 60, which Java does not know.
            time[2].ifEmpty { "0" }.toInt().let { if (it == 60) 59 else it }
        ).toInstant(offsetIn(time[3]))
    } catch (_: DateTimeException) {
        null
    }
}

private fun fullYear(year: String): Int = year.toInt() + when {
    year.length == 4 -> 0
    year.toInt() < 50 -> 2000
    else -> 1900
}

private fun offsetIn(zone: String): ZoneOffset {
    val (sign, hours, minutes) = OFFSET.find(zone)?.destructured
        ?: return ZoneOffset.ofHours(ZONES[zone.trim().uppercase()] ?: 0)
    val total = hours.toInt() * 60 + minutes.toInt()
    return ZoneOffset.ofTotalSeconds((if (sign == "-") -total else total) * 60)
}
