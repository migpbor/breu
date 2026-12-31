package dev.migpbor.breu.data.tasks

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** A phone in São Paulo, at 8:00 of [DAY] at first. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-rUS")
class ReminderSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val notificationManager = app.getSystemService(NotificationManager::class.java)
    private val home = TimeZone.getDefault()
    private val isOn = MutableStateFlow(true)
    private var now = 0L
    private var isExactAllowed = true
    private lateinit var breu: Breu

    private val alarms
        get() = shadowOf(alarmManager).scheduledAlarms

    /** What one process of Breu has. */
    private inner class Breu {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val tasks = TasksSource(app, File(folder.root, "tasks.db"), scope)
        val reminders = ReminderSource(
            app,
            File(folder.root, "reminders.json"),
            tasks,
            isOn,
            scope,
            settleImport = {},
            openTasks = { Intent("open the tasks") },
            currentMillis = { now }
        )

        fun end() = runBlocking {
            scope.coroutineContext.job.cancelAndJoin()
            tasks.close()
        }
    }

    @Before
    fun start() {
        moveTo("America/Sao_Paulo")
        allowExact(true)
        goTo(DAY.atTime(8, 0))
        breu = Breu()
    }

    @After
    fun end() {
        breu.end()
        TimeZone.setDefault(home)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    private fun moveTo(zone: String) = TimeZone.setDefault(TimeZone.getTimeZone(zone))

    private fun allowExact(isAllowed: Boolean) {
        isExactAllowed = isAllowed
        ShadowAlarmManager.setCanScheduleExactAlarms(isAllowed)
    }

    private fun goTo(time: LocalDateTime) {
        now = millis(time)
    }

    private fun millis(time: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()) =
        time.atZone(zone).toInstant().toEpochMilli()

    /** Every update of these tests goes through here, so the number of alarms is checked after each one. */
    private fun update() {
        runBlocking { breu.reminders.update() }
        assertTrue("One alarm at most", alarms.size <= 1)
    }

    private fun add(title: String, at: LocalTime? = NINE, date: LocalDate? = DAY): Long {
        val id = runBlocking { breu.tasks.add(Task(title, date = date, time = at)) }
        update()
        return checkNotNull(id)
    }

    private fun change(id: Long, change: (Task) -> Task) {
        assertTrue(runBlocking { breu.tasks.changeTask(id, change) })
        update()
    }

    /** Android forgets the alarms, and shows no notification from before. */
    private fun restart(at: LocalDateTime) {
        breu.end()
        alarms.toList().forEach { alarmManager.cancel(it.operation!!) }
        assertEquals("Alarms after the restart", 0, alarms.size)
        notificationManager.cancelAll()
        goTo(at)
        breu = Breu()
        update()
    }

    /** The ones of the tasks, in the order in which they were added. Their group is there only with them. */
    private fun notifications(): List<Notification> {
        val (groups, ofTasks) = notificationManager.activeNotifications.partition {
            it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        }
        assertEquals("Groups", if (ofTasks.isEmpty()) 0 else 1, groups.size)
        return ofTasks.sortedBy { it.tag }.map { it.notification }
    }

    private fun shown(): List<String> = notifications().map { it.extras.getString(Notification.EXTRA_TITLE).orEmpty() }

    private fun assertAlarmAt(time: LocalDateTime?) {
        assertEquals(listOfNotNull(time?.let(::millis)), alarms.map { it.triggerAtMs })
        for (alarm in alarms) {
            assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
            assertTrue("Also while the phone sleeps", alarm.isAllowWhileIdle)
            assertEquals("Exact", isExactAllowed, alarm.windowLengthMs == 0L)
        }
    }

    @Test
    fun aTaskRemindsOnceAtItsTimeAndThenTheNextOneIsSet() {
        add("Later", LocalTime.of(10, 0))
        add("Pay")
        assertAlarmAt(DAY.atTime(NINE))

        goTo(DAY.atTime(8, 59))
        update()
        assertEquals(emptyList<String>(), shown())

        goTo(DAY.atTime(NINE))
        update()
        assertEquals(listOf("Pay"), shown())
        assertAlarmAt(DAY.atTime(10, 0))

        notificationManager.cancelAll()
        update()
        assertEquals("Only once", emptyList<String>(), shown())

        goTo(DAY.atTime(10, 0))
        update()
        assertEquals(listOf("Later"), shown())
        assertAlarmAt(null)
    }

    @Test
    fun twoTasksInTheSameMinuteGiveTwoNotifications() {
        add("Pay")
        add("Call")
        assertAlarmAt(DAY.atTime(NINE))
        goTo(DAY.atTime(NINE))
        update()
        assertEquals(listOf("Pay", "Call"), shown())
        assertAlarmAt(null)
    }

    @Test
    fun withoutAFutureReminderThereIsNoAlarm() {
        add("No date", at = null, date = null)
        add("No time", at = null)
        add("Already passed", LocalTime.of(7, 0))
        assertAlarmAt(null)

        goTo(DAY.plusDays(1).atTime(12, 0))
        update()
        assertEquals("None of them reminds", emptyList<String>(), shown())
        assertAlarmAt(null)
    }

    @Test
    fun aRestartSetsAFutureReminderAgain() {
        add("Pay")
        restart(at = DAY.atTime(8, 30))
        assertEquals(emptyList<String>(), shown())
        assertAlarmAt(DAY.atTime(NINE))
    }

    @Test
    fun aReminderMissedWhileThePhoneWasOffIsShownOnceAfterTheRestart() {
        add("Pay")
        add("Tomorrow", date = DAY.plusDays(1))
        restart(at = DAY.atTime(12, 0))
        assertEquals(listOf("Pay"), shown())
        assertAlarmAt(DAY.plusDays(1).atTime(NINE))

        restart(at = DAY.atTime(13, 0))
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun withoutThePermissionTheAlarmIsInexactUntilItIsGranted() {
        allowExact(false)
        add("Pay")
        assertAlarmAt(DAY.atTime(NINE))

        allowExact(true)
        update()
        assertAlarmAt(DAY.atTime(NINE))

        // Android also ends the app and drops its exact alarm.
        allowExact(false)
        restart(at = DAY.atTime(8, 30))
        assertAlarmAt(DAY.atTime(NINE))

        // It came late.
        goTo(DAY.atTime(9, 7))
        update()
        assertEquals(listOf("Pay"), shown())
    }

    @Test
    fun inAnotherTimeZoneItRemindsAtTheSameHourThere() {
        add("Pay")
        val before = alarms.single().triggerAtMs

        moveTo("America/Manaus")
        update()
        assertAlarmAt(DAY.atTime(NINE))
        assertEquals("One hour later", before + 3_600_000, alarms.single().triggerAtMs)

        goTo(DAY.atTime(NINE))
        update()
        assertEquals(listOf("Pay"), shown())

        // 9:00 is ahead again, but it was shown.
        moveTo("America/Los_Angeles")
        update()
        assertAlarmAt(null)
    }

    /** The receiver knows the new time zone before the process does. */
    @Test
    fun theTimeZoneOfTheMessageCounts() {
        add("Pay")
        runBlocking { breu.reminders.update(ZoneId.of("America/Manaus")) }
        assertEquals(millis(DAY.atTime(NINE), ZoneId.of("America/Manaus")), alarms.single().triggerAtMs)
    }

    @Test
    fun aFlightOverTheTimeOfAReminderShowsItAtOnce() {
        add("Pay")
        moveTo("Europe/Lisbon")
        update()
        assertEquals(listOf("Pay"), shown())
        assertAlarmAt(null)
    }

    @Test
    fun aFinishedTaskDoesNotRemindUnlessItIsReopenedInTime() {
        val id = add("Pay")
        change(id) { it.copy(isDone = true) }
        assertAlarmAt(null)

        change(id) { it.copy(isDone = false) }
        assertAlarmAt(DAY.atTime(NINE))

        change(id) { it.copy(isDone = true) }
        goTo(DAY.atTime(NINE))
        update()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun aTaskMovedToAnotherTimeRemindsOnlyThen() {
        val id = add("Pay")
        change(id) { it.copy(time = LocalTime.of(10, 0)) }
        assertAlarmAt(DAY.atTime(10, 0))
        goTo(DAY.atTime(NINE))
        update()
        assertEquals(emptyList<String>(), shown())

        goTo(DAY.atTime(10, 0))
        update()
        assertEquals(listOf("Pay"), shown())

        // After it reminded, a new time reminds again.
        change(id) { it.copy(time = LocalTime.of(11, 0)) }
        assertEquals("The old time is gone", emptyList<String>(), shown())
        assertAlarmAt(DAY.atTime(11, 0))
    }

    @Test
    fun aDeletedTaskDoesNotRemind() {
        val id = add("Pay")
        assertTrue(runBlocking { breu.tasks.deleteTask(id) })
        // The alarm may come before anyone knows of the change.
        goTo(DAY.atTime(NINE))
        update()
        assertEquals(emptyList<String>(), shown())
        assertAlarmAt(null)
    }

    @Test
    fun finishingATaskTakesItsNotificationAway() {
        val id = add("Pay")
        add("Call")
        goTo(DAY.atTime(NINE))
        update()
        change(id) { it.copy(isDone = true) }
        assertEquals(listOf("Call"), shown())
        change(id + 1) { it.copy(isDone = true) }
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun withoutTheModuleNothingReminds() {
        add("Pay")
        isOn.value = false
        update()
        assertAlarmAt(null)
        goTo(DAY.atTime(NINE))
        update()
        assertEquals(emptyList<String>(), shown())

        // What passed meanwhile does not come all at once.
        isOn.value = true
        goTo(DAY.atTime(9, 30))
        update()
        assertEquals(emptyList<String>(), shown())
    }

    @Test
    fun tasksThatCannotBeReadChangeNothing() {
        add("Pay")
        SQLiteDatabase.openDatabase(File(folder.root, "tasks.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE tasks SET date = 'not a date'")
        }
        update()
        assertAlarmAt(DAY.atTime(NINE))
    }

    @Test
    fun aDamagedFileIsCopiedAndTheFutureRemindersStay() {
        add("Pay")
        val file = File(folder.root, "reminders.json")
        file.writeText("[")
        restart(at = DAY.atTime(8, 30))
        assertAlarmAt(DAY.atTime(NINE))
        assertEquals("[", File(file.path + ".corrupt").readText())

        restart(at = DAY.atTime(9, 30))
        assertEquals("It was saved again", listOf("Pay"), shown())
    }

    @Test
    fun theNotificationSaysTheTimeAndTheDateOnlyWhenItIsNotToday() {
        add("Pay")
        goTo(DAY.atTime(NINE))
        update()
        assertEquals("9:00 AM", textOfTheNotification())

        add("Call", LocalTime.of(10, 0))
        restart(at = DAY.plusDays(1).atTime(8, 0))
        assertTrue(textOfTheNotification(), "January 3" in textOfTheNotification())
        assertTrue(textOfTheNotification(), "10:00 AM" in textOfTheNotification())
    }

    /** With the kind of space that every version of Java writes. */
    private fun textOfTheNotification(): String = notifications().single()
        .extras.getCharSequence(Notification.EXTRA_TEXT).toString().replace('\u202f', ' ')

    private companion object {
        val DAY: LocalDate = LocalDate.of(2027, 1, 3)
        val NINE: LocalTime = LocalTime.of(9, 0)
    }
}
