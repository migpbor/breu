package dev.migpbor.breu.data.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** The application, which has the source that [NotificationsService] tells. */
interface NotificationsOwner {
    val notificationSource: NotificationSource
}

/**
 * The only service of Breu, because Android gives the notifications in no other way. Android starts and stops it, only
 * while [NotificationSource] has it on and the user allows it. It only passes on what Android says, on the main thread.
 */
class NotificationsService : NotificationListenerService() {
    private val source: NotificationSource?
        get() = (applicationContext as? NotificationsOwner)?.notificationSource

    override fun onListenerConnected() {
        source?.onConnected { activeNotifications?.toList() }
    }

    override fun onNotificationPosted(notification: StatusBarNotification) {
        source?.onPosted(notification)
    }

    override fun onNotificationRemoved(notification: StatusBarNotification) {
        source?.onRemoved(notification.key)
    }

    /** Android also calls it as the service ends. */
    override fun onListenerDisconnected() {
        source?.onDisconnected()
    }
}
