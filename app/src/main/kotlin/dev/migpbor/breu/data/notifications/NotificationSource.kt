package dev.migpbor.breu.data.notifications

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SystemScreen
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * The notifications on screen. They are only in memory, and only while [NotificationsService] is connected. Off until
 * [turnOn], which Android remembers. Create only one, and call its functions on the main thread, as Android does.
 */
class NotificationSource(private val context: Context, dispatcher: CoroutineDispatcher) {
    private val service = ComponentName(context, NotificationsService::class.java)

    /** Reads all of them from Android. Null while the service is not connected. */
    private var readAll: (() -> List<StatusBarNotification>?)? = null

    /** By key. Missing while Android gives none, because the service is off or not connected. */
    private val known = MutableStateFlow<DataResult<Map<String, Arrived>>>(DataResult.Missing)

    /** How many times it was turned on or off, so that [now] looks again. */
    private val turns = MutableStateFlow(0)

    /**
     * What there is now, and again on every change. Invalid when Android could not give them. Android does not tell
     * when the access was refused, so whoever shows this collects again when it comes back on screen.
     */
    val now: Flow<DataResult<NotificationsNow>> =
        combine(known, turns) { known, _ -> stateOf(known) }.distinctUntilChanged().flowOn(dispatcher)

    /**
     * The screen of Android where the user allows it. It never says what the user did there. Android only offers a
     * service that is on, so call [turnOn] before.
     */
    val accessScreen = SystemScreen { activity, requestCode ->
        val all = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        val own = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, service.flattenToString())
        } else {
            null
        }
        (own != null && activity.opens(own, requestCode)) || activity.opens(all, requestCode)
    }

    /** Lets Android start the service, once the user allows it. */
    fun turnOn() {
        set(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        // Android may still be connected when it was off for only a moment, and then does not connect again.
        readAgain()
    }

    /** Android stops the service, and also forgets that the user allowed it. */
    fun turnOff() {
        // As in the manifest, where it is off.
        set(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        known.value = DataResult.Missing
    }

    private fun set(state: Int) {
        context.packageManager.setComponentEnabledSetting(service, state, PackageManager.DONT_KILL_APP)
        turns.value++
    }

    internal fun onConnected(readAll: () -> List<StatusBarNotification>?) {
        this.readAll = readAll
        readAgain()
    }

    internal fun onDisconnected() {
        readAll = null
        known.value = DataResult.Missing
    }

    internal fun onPosted(notification: StatusBarNotification) {
        when (val before = known.value) {
            is DataResult.Ok -> {
                val key = notification.key
                val arrived = notification.toArrived()
                // Null too when the app made it a permanent one.
                known.value =
                    DataResult.Ok(if (arrived == null) before.value - key else before.value + (key to arrived))
            }

            DataResult.Invalid -> readAgain()

            // Turned off, and Android did not stop the service yet.
            DataResult.Missing -> Unit
        }
    }

    internal fun onRemoved(key: String) {
        val before = known.value
        if (before is DataResult.Ok) known.value = DataResult.Ok(before.value - key)
    }

    private fun readAgain() {
        val readAll = readAll ?: return
        known.value = if (isOn()) {
            try {
                val all = readAll()
                if (all == null) {
                    DataResult.Missing
                } else {
                    DataResult.Ok(all.mapNotNull { one -> one.toArrived()?.let { one.key to it } }.toMap())
                }
            } catch (_: RuntimeException) {
                // Such as a SecurityException, when the access was just taken away.
                DataResult.Invalid
            }
        } else {
            DataResult.Missing
        }
    }

    private fun stateOf(known: DataResult<Map<String, Arrived>>): DataResult<NotificationsNow> = when (known) {
        is DataResult.Ok -> DataResult.Ok(NotificationsNow.Shown(known.value.values.withoutSummaries()))

        DataResult.Invalid -> DataResult.Invalid

        DataResult.Missing -> DataResult.Ok(
            when {
                !isOn() -> NotificationsNow.Off
                !isAllowed() -> NotificationsNow.NotAllowed
                else -> NotificationsNow.Waiting
            }
        )
    }

    private fun isOn(): Boolean =
        context.packageManager.getComponentEnabledSetting(service) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    private fun isAllowed(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(service) == true
    } else {
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
}

/** @param isSummary whether it is the one that stands for its whole group. */
private data class Arrived(val notification: PhoneNotification, val isSummary: Boolean)

/** The one that stands for a group says again what the others say, so it only counts when it is alone. */
private fun Collection<Arrived>.withoutSummaries(): List<PhoneNotification> {
    val groups = mapNotNullTo(mutableSetOf()) { one -> one.notification.group.takeUnless { one.isSummary } }
    return filterNot { it.isSummary && it.notification.group in groups }
        .map { it.notification }
        .sortedWith(compareByDescending<PhoneNotification> { it.millis }.thenBy { it.key })
}

/** Only what Breu shows, without the pictures. Null for a permanent one, and for the summary that Android adds itself. */
private fun StatusBarNotification.toArrived(): Arrived? {
    val flags = notification.flags
    if (!isClearable || flags and FLAG_AUTOGROUP_SUMMARY != 0) return null
    return Arrived(
        PhoneNotification(
            key = key,
            packageName = packageName,
            title = notification.text(Notification.EXTRA_TITLE),
            text = notification.text(Notification.EXTRA_TEXT),
            // What Android shows. Some apps leave it out.
            millis = notification.`when`.takeIf { it > 0 } ?: postTime,
            buttons = notification.actions.orEmpty().mapNotNull { it.title?.toString() },
            // The one of the app. `groupKey` changes when Android puts notifications of an app together by itself.
            group = notification.group?.let { "$user|$packageName|$it" }
        ),
        isSummary = flags and Notification.FLAG_GROUP_SUMMARY != 0
    )
}

/** Another app wrote it, so it may have anything. */
private fun Notification.text(key: String): String? = try {
    extras?.getCharSequence(key)?.toString()?.takeIf { it.isNotBlank() }
} catch (_: RuntimeException) {
    null
}

private fun Activity.opens(screen: Intent, requestCode: Int): Boolean = try {
    startActivityForResult(screen, requestCode)
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** `Notification.FLAG_AUTOGROUP_SUMMARY`, which has no public name. */
private const val FLAG_AUTOGROUP_SUMMARY = 0x400
