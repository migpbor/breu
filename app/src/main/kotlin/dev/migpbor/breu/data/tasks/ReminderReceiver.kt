package dev.migpbor.breu.data.tasks

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The application, which has what [ReminderReceiver] needs when Android starts only that. */
interface ReminderOwner {
    val reminderSource: ReminderSource
    val sourceScope: CoroutineScope
}

/** The time of a reminder came, or Android dropped the alarm or changed what it depends on. All of them do the same. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in Actions) return
        val owner = context.applicationContext as? ReminderOwner ?: return
        // The app may learn its new time zone only after this message, which already has it.
        val zone = intent.getStringExtra(TIME_ZONE)?.let { TimeZone.getTimeZone(it).toZoneId() }
        val result = goAsync()
        owner.sourceScope.launch {
            try {
                owner.reminderSource.update(zone ?: ZoneId.systemDefault())
            } finally {
                // Null when a test calls the receiver by itself.
                result?.finish()
            }
        }
    }

    internal companion object {
        /** Only the alarm of Breu sends it. */
        const val DUE = "dev.migpbor.breu.REMINDER_DUE"

        /** `Intent.EXTRA_TIMEZONE`, which only has a public name since Android 11. */
        private const val TIME_ZONE = "time-zone"

        /** The same ones as in the manifest, and [DUE]. Before Android 12 nobody sends the last one. */
        @SuppressLint("InlinedApi")
        val Actions = setOf(
            DUE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
