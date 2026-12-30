package dev.migpbor.breu.data.tasks

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import dev.migpbor.breu.data.SystemScreen
import dev.migpbor.breu.data.permissions.PermissionSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What the user must allow for the reminders, in the order in which Breu asks. */
enum class ReminderPermission {
    /** Without it no reminder is shown. */
    Notify,

    /** Without it a reminder may be late. */
    OnTime
}

/** What the reminders still need from the user. An Android version without one of the two never misses it. */
class ReminderPermissions(private val context: Context, private val permissions: PermissionSource) {
    /** Read again on each call, because the user can change both outside Breu. */
    fun missing(): Set<ReminderPermission> = buildSet {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissions.isGranted(NOTIFICATIONS)) {
            add(ReminderPermission.Notify)
        }
        if (context.getSystemService(AlarmManager::class.java)?.allowsExact() == false) add(ReminderPermission.OnTime)
    }

    /** Read once each time it is collected, as [PermissionSource.granted]. */
    val allMissing: Flow<Set<ReminderPermission>> = flow { emit(missing()) }

    /** The screen of Android with the switch for the exact alarms of Breu. It never says what the user did there. */
    val exactAlarms = SystemScreen { activity, requestCode ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@SystemScreen false
        val page = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.fromParts("package", activity.packageName, null)
        )
        try {
            activity.startActivityForResult(page, requestCode)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no screen for exact alarms", e)
            false
        }
    }

    companion object {
        /** Only Android 13 and later have it. */
        @SuppressLint("InlinedApi")
        const val NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS
    }
}
