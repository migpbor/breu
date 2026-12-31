package dev.migpbor.breu.data.calendar

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ContentProviderClient
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.os.RemoteException
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import android.util.Log
import dev.migpbor.breu.data.DataResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** The events of the calendars that Android syncs. Only reads them, in [dispatcher]. The calendar app does the rest. */
class CalendarSource(private val context: Context, private val dispatcher: CoroutineDispatcher) {
    /**
     * The events from [first] to [last], both included, in the time zone of the phone, and again when a calendar or the
     * time zone changes. All the days are one query. Android is only read and listened to while someone collects.
     *
     * Missing when the phone has no visible calendar, and Invalid when the calendars cannot be read. Android does not
     * tell when the permission is given, so [CalendarDays.NotAllowed] stays until someone collects again.
     */
    fun events(first: LocalDate, last: LocalDate): Flow<DataResult<CalendarDays>> = flow {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
            emitAll(changes().map { zone -> read(first, last, zone) })
        } else {
            emit(DataResult.Ok(CalendarDays.NotAllowed))
        }
    }
        .catch {
            warn(it)
            emit(DataResult.Invalid)
        }
        .distinctUntilChanged()
        .flowOn(dispatcher)

    /** Shows [event] in the calendar app. Missing when no app can do it. */
    fun open(event: CalendarEvent): DataResult<Unit> = start(
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId))
            // Which one, of an event that repeats.
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
    )

    /**
     * Opens the calendar app on a new event that starts at [begin], in milliseconds. That app chooses how long it is, and
     * saves it. Missing when no app can do it.
     */
    fun create(begin: Long): DataResult<Unit> = start(
        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            // Android does not compare the time, so without this it goes back to a new event that was left open, on its day.
            .addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
    )

    private fun start(request: Intent): DataResult<Unit> = try {
        context.startActivity(request.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DataResult.Ok(Unit)
    } catch (_: ActivityNotFoundException) {
        Log.w("Breu", "No calendar app answers ${request.action}")
        DataResult.Missing
    } catch (e: RuntimeException) {
        Log.w("Breu", "The calendar app could not be opened: ${e.javaClass.simpleName}")
        DataResult.Invalid
    }

    /** The time zone at the start, then on every change. Changes that come during a read count as one. */
    private fun changes(): Flow<ZoneId> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(ZoneId.systemDefault())
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // The app may learn its new time zone only after this message, which already has it.
                val id = intent.getStringExtra(TIME_ZONE)
                trySend(if (id == null) ZoneId.systemDefault() else TimeZone.getTimeZone(id).toZoneId())
            }
        }
        try {
            context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        } catch (e: SecurityException) {
            // What Android says when the phone has nothing that keeps calendars. The read then finds none.
            warn(e)
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_TIMEZONE_CHANGED))
        trySend(ZoneId.systemDefault())
        awaitClose {
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
        }
    }.conflate()

    /** A failure is an answer like any other, so the next change reads again. */
    private fun read(first: LocalDate, last: LocalDate, zone: ZoneId): DataResult<CalendarDays> = try {
        context.contentResolver.acquireUnstableContentProviderClient(CalendarContract.AUTHORITY)
            ?.use { it.read(first, last, zone) }
            ?: DataResult.Missing
    } catch (e: RuntimeException) {
        warn(e)
        DataResult.Invalid
    } catch (e: RemoteException) {
        warn(e)
        DataResult.Invalid
    }

    private fun ContentProviderClient.read(first: LocalDate, last: LocalDate, zone: ZoneId): DataResult<CalendarDays> {
        // A day starts later than midnight where the clock skips that hour.
        val begin = first.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, begin)
        ContentUris.appendId(uri, end)
        val events = query(uri.build(), EventColumns, null, null, null)?.use { it.events(zone) }
            ?: return DataResult.Invalid
        // The answer also has the events that only touch the range.
        val byDay = events
            .sortedWith(compareBy({ !it.isAllDay }, { it.begin }, { it.eventId }))
            .flatMap { event ->
                generateSequence(maxOf(event.firstDay, first)) { it.plusDays(1) }
                    .takeWhile { it <= minOf(event.lastDay, last) }
                    .map { it to event }
            }
            .groupBy({ it.first }, { it.second })
        // Only without events is it worth asking whether there is a calendar at all.
        if (byDay.isNotEmpty()) return DataResult.Ok(CalendarDays.Events(byDay))
        return when (hasVisibleCalendar()) {
            true -> DataResult.Ok(CalendarDays.Events(emptyMap()))
            false -> DataResult.Missing
            null -> DataResult.Invalid
        }
    }

    /** Null when it could not be read. */
    private fun ContentProviderClient.hasVisibleCalendar(): Boolean? =
        query(Calendars.CONTENT_URI, arrayOf(Calendars.VISIBLE), null, null, null)?.use { calendars ->
            generateSequence { if (calendars.moveToNext()) calendars.getInt(0) else null }.any { it == 1 }
        }

    private fun Cursor.events(zone: ZoneId): List<CalendarEvent> = buildList {
        while (moveToNext()) if (isShown()) add(event(zone))
    }

    /** An event without a status or an answer has null there, which reads as 0 and is neither of the two. */
    private fun Cursor.isShown() = getInt(VISIBLE) == 1 &&
        getInt(STATUS) != Instances.STATUS_CANCELED &&
        getInt(OWN_ANSWER) != CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED

    private fun Cursor.event(zone: ZoneId): CalendarEvent {
        val isAllDay = getInt(ALL_DAY) == 1
        val begin = getLong(BEGIN)
        val end = getLong(END)
        // Android saves an all-day event from midnight to midnight in UTC, wherever the phone is.
        val ownZone = if (isAllDay) ZoneOffset.UTC else zone
        return CalendarEvent(
            eventId = getLong(EVENT_ID),
            title = getString(TITLE).orEmpty(),
            isAllDay = isAllDay,
            begin = begin,
            end = end,
            firstDay = dayOf(begin, ownZone),
            // An event that ends at midnight is not in the day that starts then.
            lastDay = dayOf(maxOf(begin, end - 1), ownZone),
            color = getInt(if (isNull(EVENT_COLOR)) CALENDAR_COLOR else EVENT_COLOR) or OPAQUE
        )
    }

    private fun dayOf(millis: Long, zone: ZoneId) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** Without the text of the failure, which can have the title of an event. */
    private fun warn(failure: Throwable) {
        Log.w("Breu", "The calendars could not be read: ${failure.javaClass.simpleName}")
    }

    private companion object {
        /** `Intent.EXTRA_TIMEZONE`, which only has a public name since Android 11. */
        const val TIME_ZONE = "time-zone"
        const val OPAQUE = 0xFF shl 24

        val EventColumns = arrayOf(
            Instances.EVENT_ID,
            Instances.TITLE,
            Instances.ALL_DAY,
            Instances.BEGIN,
            Instances.END,
            Instances.EVENT_COLOR,
            Instances.CALENDAR_COLOR,
            Instances.VISIBLE,
            Instances.STATUS,
            Instances.SELF_ATTENDEE_STATUS
        )

        // The places in [EventColumns].
        const val EVENT_ID = 0
        const val TITLE = 1
        const val ALL_DAY = 2
        const val BEGIN = 3
        const val END = 4
        const val EVENT_COLOR = 5
        const val CALENDAR_COLOR = 6
        const val VISIBLE = 7
        const val STATUS = 8
        const val OWN_ANSWER = 9
    }
}
