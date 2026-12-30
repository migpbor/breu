package dev.migpbor.breu

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.data.tasks.ReminderReceiver
import dev.migpbor.breu.data.tasks.Task
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** The reminders of the tasks in the whole app, with the default layout. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class TaskRemindersTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val alarms
        get() = shadowOf(alarmManager).scheduledAlarms
    private val notifications
        get() = app.getSystemService(NotificationManager::class.java).activeNotifications

    private val tomorrow = LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.MINUTES)
    private val task = Task("Pay", date = tomorrow.toLocalDate(), time = tomorrow.toLocalTime())

    @Before
    fun allowExactAlarms() = ShadowAlarmManager.setCanScheduleExactAlarms(true)

    @After
    fun forgetThePermission() = ShadowAlarmManager.setCanScheduleExactAlarms(false)

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun waitForPage(position: String) = waitFor(position) {
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription(position).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForAlarm() = waitFor("The alarm") {
        alarms.map { it.triggerAtMs } == listOf(tomorrow.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }

    @Test
    fun whileBreuIsOpenTheAlarmFollowsTheTasksAndTheModule() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForPage("Page 2 of 3")
            assertEquals(0, alarms.size)
            val id = checkNotNull(runWithMainThread { app.tasksSource.add(task) })
            waitForAlarm()

            runWithMainThread { app.tasksSource.changeTask(id) { it.copy(isDone = true) } }
            waitFor("No alarm") { alarms.isEmpty() }
            runWithMainThread { app.tasksSource.changeTask(id) { it.copy(isDone = false) } }
            waitForAlarm()

            runWithMainThread {
                app.layoutStore.update { layout -> layout.copy(pages = layout.pages.filter { it.id != "everyday" }) }
            }
            waitFor("No alarm without the module") { alarms.isEmpty() }
        }
    }

    /** Only the receiver runs, as after a restart of the phone. */
    @Test
    fun eachMessageOfAndroidSetsTheAlarmWithoutOpeningBreu() {
        runWithMainThread { app.tasksSource.add(task) }
        val receiver = ComponentName(app, ReminderReceiver::class.java)
        for (action in ReminderReceiver.Actions - ReminderReceiver.DUE) {
            val declared = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertEquals(action, listOf(receiver.className), declared.map { it.activityInfo.name })

            alarms.toList().forEach { alarmManager.cancel(it.operation!!) }
            assertEquals(0, alarms.size)
            app.sendBroadcast(Intent(action).setComponent(receiver))
            waitForAlarm()
        }
    }

    @Test
    fun theAlarmStartsTheReceiver() {
        runWithMainThread { app.tasksSource.add(task) }
        app.sendBroadcast(Intent(app, ReminderReceiver::class.java).setAction(Intent.ACTION_BOOT_COMPLETED))
        waitForAlarm()

        val intent = shadowOf(alarms.single().operation).savedIntent
        assertEquals(ComponentName(app, ReminderReceiver::class.java), intent.component)
        assertTrue(intent.action in ReminderReceiver.Actions)
    }

    private fun tap(): Intent {
        // It was waited for, and its time has passed.
        val past = LocalDateTime.now().minusDays(1).truncatedTo(ChronoUnit.MINUTES)
        File(app.filesDir, "reminders.json").writeText("""{"byTask":{"1":{"at":"$past"}}}""")
        runWithMainThread {
            assertEquals(1L, app.tasksSource.add(task.copy(date = past.toLocalDate(), time = past.toLocalTime())))
            app.reminderSource.update()
        }
        // Android shows only the group when there is more than one, so a tap on it must do the same.
        assertEquals(2, notifications.size)
        val intents = notifications.map { shadowOf(it.notification.contentIntent).savedIntent }
        assertTrue(intents[0].filterEquals(intents[1]))
        return intents[0]
    }

    @Test
    fun aTapOnTheNotificationStartsBreuOnThePageWithTheTasks() {
        val intent = tap()
        assertEquals(MainActivity::class.java.name, intent.resolveActivity(app.packageManager)?.className)
        ActivityScenario.launch<MainActivity>(intent).use { breu ->
            waitForPage("Page 3 of 3")
            // Only once: what the user opened after it stays when the phone is turned.
            breu.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForPage("Page 2 of 3")
            breu.recreate()
            waitForPage("Page 2 of 3")
        }
    }

    @Test
    fun aTapOnTheNotificationLeadsThereFromAnyScreenOfBreu() {
        val intent = tap()
        ActivityScenario.launch(MainActivity::class.java).use { breu ->
            waitForPage("Page 2 of 3")
            breu.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, intent) }
            waitForPage("Page 3 of 3")
            compose.onNodeWithContentDescription("Page 3 of 3").assertExists()
        }
    }

    @Test
    fun withoutAPageForTheTasksATapOpensTheStartPage() {
        val intent = tap()
        val layout = DefaultLayout.copy(pages = DefaultLayout.pages.filter { it.id != "everyday" })
        File(app.filesDir, "layout.json").delete()
        runWithMainThread { app.layoutStore.update { layout } }
        ActivityScenario.launch<MainActivity>(intent).use { waitForPage("Page 2 of 2") }
    }
}
