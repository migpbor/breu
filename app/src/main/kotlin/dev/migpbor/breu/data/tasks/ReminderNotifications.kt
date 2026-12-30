package dev.migpbor.breu.data.tasks

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import dev.migpbor.breu.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Formatter

/**
 * One notification for each task, with the id of the task as its tag. All of them are in one group of Breu: Android
 * groups them by itself otherwise, and a tap on that group opens the start page and not the tasks.
 */
internal class ReminderNotifications(private val context: Context, private val openTasks: () -> Intent) {
    private val manager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    /** Shows nothing while Android does not allow the notifications of Breu. */
    fun show(task: Task, at: LocalDateTime, today: LocalDate) {
        val manager = manager ?: return
        // Again each time, because its name follows the language of the phone.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.task_reminders),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            openTasks(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val reminder = builder(task.title, open).setContentText(textOf(at, today))
        manager.notify(task.id.toString(), ID, reminder.build())
        val group = builder(context.getString(R.string.task_reminders), open).setGroupSummary(true)
        manager.notify(GROUP_ID, group.build())
    }

    private fun builder(title: String, open: PendingIntent) = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_reminder)
        .setContentTitle(title)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setContentIntent(open)
        .setAutoCancel(true)
        .setGroup(CHANNEL)
        // The group itself makes no sound.
        .setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)

    /** Also the group, when none is left in it. */
    fun remove(taskIds: Set<Long>) {
        if (taskIds.isEmpty()) return
        val manager = manager ?: return
        val tags = taskIds.map { it.toString() }
        tags.forEach { manager.cancel(it, ID) }
        // Android may still have the ones that were just removed.
        if (manager.activeNotifications.none { it.id == ID && it.tag !in tags }) manager.cancel(GROUP_ID)
    }

    /** What the user wrote, whatever the time zone is now. The date is there only when it is not today. */
    private fun textOf(at: LocalDateTime, today: LocalDate): String {
        val millis = at.toInstant(ZoneOffset.UTC).toEpochMilli()
        val date = if (at.toLocalDate() == today) 0 else DateUtils.FORMAT_SHOW_DATE
        val flags = DateUtils.FORMAT_SHOW_TIME or date
        return DateUtils.formatDateRange(context, Formatter(), millis, millis, flags, "UTC").toString()
    }

    private companion object {
        /** Android keeps what the user chose for it, so it must never change once released. */
        const val CHANNEL = "task_reminders"
        const val ID = 1
        const val GROUP_ID = 2
    }
}
