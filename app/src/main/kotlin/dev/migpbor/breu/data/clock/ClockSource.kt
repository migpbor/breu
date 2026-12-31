package dev.migpbor.breu.data.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.util.Log
import dev.migpbor.breu.data.DataResult
import java.time.Instant
import java.time.LocalDateTime
import java.util.TimeZone
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate

/** A moment as the phone shows it. */
data class ClockTime(val millis: Long, val timeZone: String, val is24Hour: Boolean) {
    /** The date and the time on the clock of the phone. */
    fun toLocal(): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(TimeZone.getTimeZone(timeZone).toZoneId()).toLocalDateTime()
}

/** The phone's time. Reads nothing in the background, so it needs no scope: the results arrive on the main thread. */
class ClockSource(private val context: Context, private val currentMillis: () -> Long = System::currentTimeMillis) {
    /**
     * The time now, then again on every minute and when the time, the time zone or the 12 or 24 hour format changes. A
     * new language builds the screen again, which collects again. The system is only listened to while someone collects.
     */
    val time: Flow<DataResult<ClockTime>> = callbackFlow<DataResult<ClockTime>> {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // The app may learn its new time zone only after this message, which already has it.
                trySend(DataResult.Ok(read(intent.getStringExtra(TIME_ZONE) ?: TimeZone.getDefault().id)))
            }
        }
        listen(receiver)
        trySend(DataResult.Ok(read(TimeZone.getDefault().id)))
        awaitClose { context.unregisterReceiver(receiver) }
    }
        .conflate()
        .catch {
            Log.w("Breu", "The time could not be read", it)
            emit(DataResult.Invalid)
        }

    /** The time at this moment, for what the user just asked. */
    fun now(): ClockTime = read(TimeZone.getDefault().id)

    private fun listen(receiver: BroadcastReceiver) {
        val changes = IntentFilter()
        changes.addAction(Intent.ACTION_TIME_TICK)
        // The phone's settings also send this one for the 12 or 24 hour format.
        changes.addAction(Intent.ACTION_TIME_CHANGED)
        changes.addAction(Intent.ACTION_TIMEZONE_CHANGED)
        context.registerReceiver(receiver, changes)
    }

    private fun read(timeZone: String) = ClockTime(currentMillis(), timeZone, DateFormat.is24HourFormat(context))

    private companion object {
        /** `Intent.EXTRA_TIMEZONE`, which only has a public name since Android 11. */
        const val TIME_ZONE = "time-zone"
    }
}
