package dev.migpbor.breu.data.tasks

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

/** Before Android 12 every app may set exact alarms. */
internal fun AlarmManager.allowsExact(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarms()

/** The only alarm of Breu. Setting it again replaces the one before. */
internal class ReminderAlarm(private val context: Context) {
    /** Exact when Android allows it. Otherwise it may be late. Null leaves no alarm. */
    fun set(millis: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java)
                .setAction(ReminderReceiver.DUE)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (millis == null) {
            alarms.cancel(intent)
            return
        }
        if (alarms.allowsExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
                return
            } catch (e: SecurityException) {
                Log.w("Breu", "Exact alarms were just taken away", e)
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
    }
}
