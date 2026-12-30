package dev.migpbor.breu.data.calendar

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import org.robolectric.shadows.ShadowContentResolver

/** A row of an event as Android's calendar provider gives it, with the names of its columns. */
typealias EventRow = Map<String, Any?>

/** An event with a time, from [begin] to [end], both with their offset, such as `2026-12-28T09:30-03:00`. */
fun timed(id: Long, title: String?, begin: String, end: String, vararg other: Pair<String, Any?>): EventRow =
    row(id, title, isAllDay = false, millis(begin), millis(end), *other)

/** An all-day event, which Android saves in UTC, on every day from [first] to [last]. */
fun allDay(id: Long, title: String, first: String, last: String = first, vararg other: Pair<String, Any?>): EventRow =
    row(
        id,
        title,
        isAllDay = true,
        utcMidnight(LocalDate.parse(first)),
        utcMidnight(LocalDate.parse(last).plusDays(1)),
        *other
    )

fun millis(time: String): Long = OffsetDateTime.parse(time).toInstant().toEpochMilli()

private fun utcMidnight(day: LocalDate) = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun row(id: Long, title: String?, isAllDay: Boolean, begin: Long, end: Long, vararg other: Pair<String, Any?>) =
    mapOf(
        Instances.EVENT_ID to id,
        Instances.TITLE to title,
        Instances.ALL_DAY to if (isAllDay) 1 else 0,
        Instances.BEGIN to begin,
        Instances.END to end,
        Instances.EVENT_COLOR to null,
        Instances.CALENDAR_COLOR to CALENDAR_BLUE,
        Instances.VISIBLE to 1,
        Instances.STATUS to Instances.STATUS_CONFIRMED,
        Instances.SELF_ATTENDEE_STATUS to CalendarContract.Attendees.ATTENDEE_STATUS_NONE
    ) + other

const val CALENDAR_BLUE = 0xFF3F51B5.toInt()

/**
 * Android's calendar provider, with made up events. As the real one, it gives every event that touches the range, also
 * at its very ends, in no order, and the hidden, cancelled and declined ones too.
 */
class FakeCalendars : ContentProvider() {
    /** Can be read by several threads at once. */
    @Volatile
    var events: List<EventRow> = emptyList()

    /** Whether each calendar is visible. */
    @Volatile
    var calendars: List<Boolean> = listOf(true)

    /** What happens on each query, such as a failure. */
    @Volatile
    var onQuery: (Uri) -> Unit = {}

    /** Gives no answer at all, as a provider that ended. */
    @Volatile
    var isSilent = false

    val queries = CopyOnWriteArrayList<Uri>()

    /** The ranges that were asked for, one for each query of events. */
    val ranges: List<Pair<Instant, Instant>>
        get() = queries.filter(::isInstances).map { uri ->
            val (begin, end) = uri.pathSegments.takeLast(2).map { Instant.ofEpochMilli(it.toLong()) }
            begin to end
        }

    fun install() {
        val info = ProviderInfo()
        info.authority = CalendarContract.AUTHORITY
        attachInfo(ApplicationProvider.getApplicationContext(), info)
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, this)
    }

    private fun isInstances(uri: Uri) = uri.toString().startsWith(Instances.CONTENT_URI.toString())

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        queries += uri
        onQuery(uri)
        if (isSilent) return null
        val columns = requireNotNull(projection)
        val rows = if (isInstances(uri)) {
            val end = ContentUris.parseId(uri)
            val begin = uri.pathSegments.let { it[it.size - 2] }.toLong()
            events.filter { it.getValue(Instances.BEGIN) as Long <= end && it.getValue(Instances.END) as Long >= begin }
        } else {
            check(uri == Calendars.CONTENT_URI) { "Nothing else is read" }
            calendars.map { mapOf(Calendars.VISIBLE to if (it) 1 else 0) }
        }
        return MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map(row::getValue)) } }
    }

    override fun onCreate() = true

    override fun getType(uri: Uri) = null

    override fun insert(uri: Uri, values: ContentValues?) = error("Breu only reads")

    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?) =
        error("Breu only reads")

    override fun delete(uri: Uri, where: String?, args: Array<out String>?) = error("Breu only reads")
}
