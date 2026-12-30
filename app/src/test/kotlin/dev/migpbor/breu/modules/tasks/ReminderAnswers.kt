package dev.migpbor.breu.modules.tasks

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/** What Android allows the reminders. Everything at first, so that a page has no line about them. */
class ReminderAnswers(private val canNotify: Boolean = true, private val isOnTime: Boolean = true) :
    ExternalResource() {
    override fun before() {
        allowNotifications(canNotify)
        allowExactAlarms(isOnTime)
    }

    /** The one of the alarms is not of the application, so the next test would find it. */
    override fun after() = allowExactAlarms(false)

    fun allowNotifications(allowed: Boolean) {
        val app = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (allowed) app.grantPermissions(permission) else app.denyPermissions(permission)
    }

    fun allowExactAlarms(allowed: Boolean) = ShadowAlarmManager.setCanScheduleExactAlarms(allowed)
}
