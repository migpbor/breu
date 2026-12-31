package dev.migpbor.breu.data.notifications

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.data.DataResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController

private const val CHAT = "com.example.chat"
private const val MAIL = "com.example.mail"

/** The source of the app with its real service, which the test starts and tells what Android would. */
@RunWith(AndroidJUnit4::class)
class NotificationSourceTest {
    private val app = ApplicationProvider.getApplicationContext<UiTestApplication>()
    private val source = app.notificationSource
    private val component = ComponentName(app, NotificationsService::class.java)
    private val collecting: CoroutineScope = UiTestSources.scope()
    private var controller: ServiceController<NotificationsService>? = null

    @After
    fun stop() = collecting.cancel()

    private fun allow(allowed: Boolean) = shadowOf(app.getSystemService(NotificationManager::class.java))
        .setNotificationListenerAccessGranted(component, allowed)

    /** Android starts the service, with [onScreen] already there. */
    private fun connect(vararg onScreen: StatusBarNotification): NotificationsService {
        val started = Robolectric.buildService(NotificationsService::class.java).create().also { controller = it }.get()
        onScreen.forEach { shadowOf(started).addActiveNotification(it) }
        started.onListenerConnected()
        return started
    }

    private fun listening(vararg onScreen: StatusBarNotification): NotificationsService {
        allow(true)
        source.turnOn()
        return connect(*onScreen)
    }

    private fun now(): DataResult<NotificationsNow> {
        val results = mutableListOf<DataResult<NotificationsNow>>()
        collecting.launch { results += source.now.first() }
        shadowOf(Looper.getMainLooper()).idle()
        return results.single()
    }

    private fun shown(): List<PhoneNotification> =
        ((now() as DataResult.Ok).value as NotificationsNow.Shown).notifications

    private fun titles() = shown().map { it.title }

    private fun state(state: NotificationsNow) = DataResult.Ok(state)

    /** @param change what the app says besides the title and the text. */
    private fun notification(
        id: Int,
        title: String?,
        app: String = CHAT,
        text: String? = null,
        millis: Long = id.toLong(),
        change: Notification.Builder.() -> Unit = {}
    ): StatusBarNotification {
        val content = Notification.Builder(this.app, "channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setWhen(millis)
            .apply(change)
            .build()
        return posted(id, app, content)
    }

    @Suppress("DEPRECATION")
    private fun posted(id: Int, app: String, content: Notification) =
        StatusBarNotification(app, app, id, null, 10_001, 0, 0, content, Process.myUserHandle(), POSTED)

    private fun Notification.Builder.inGroup(name: String, isSummary: Boolean = false) {
        setGroup(name)
        setGroupSummary(isSummary)
    }

    @Test
    fun isOffAtFirst() {
        allow(true)
        assertEquals(state(NotificationsNow.Off), now())
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            app.packageManager.getComponentEnabledSetting(component)
        )
    }

    @Test
    fun saysThatTheAccessIsRefusedUntilItIsGiven() {
        source.turnOn()
        assertEquals(state(NotificationsNow.NotAllowed), now())
        allow(true)
        assertEquals(state(NotificationsNow.Waiting), now())
        connect()
        assertEquals(state(NotificationsNow.Shown(emptyList())), now())
    }

    @Test
    fun forgetsEverythingWhenTheAccessIsTakenAway() {
        listening(notification(1, "Ana"))
        assertEquals(listOf("Ana"), titles())
        allow(false)
        checkNotNull(controller).destroy()
        assertEquals(state(NotificationsNow.NotAllowed), now())
    }

    @Test
    fun turningItOffForgetsEverythingAndIgnoresWhatStillArrives() {
        val service = listening(notification(1, "Ana"))
        source.turnOff()
        assertEquals(state(NotificationsNow.Off), now())
        assertEquals(
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            app.packageManager.getComponentEnabledSetting(component)
        )
        service.onNotificationPosted(notification(2, "Bia"))
        service.onListenerConnected()
        assertEquals(state(NotificationsNow.Off), now())
    }

    /** Android waits a moment before it stops the service, and does not connect again when it is on by then. */
    @Test
    fun turningItOnAgainBeforeAndroidStoppedItReadsAgain() {
        listening(notification(1, "Ana"))
        source.turnOff()
        source.turnOn()
        assertEquals(listOf("Ana"), titles())
    }

    @Test
    fun givesAllThatIsShownOfOne() {
        val tap = PendingIntent.getActivity(app, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        listening(
            notification(7, "Ana", text = "Oi", millis = 1_000) {
                addAction(Notification.Action.Builder(null, "Responder", tap).build())
                addAction(Notification.Action.Builder(null, "Marcar como lida", tap).build())
            }
        )
        val one = shown().single()
        assertEquals(
            PhoneNotification(one.key, CHAT, "Ana", "Oi", 1_000, listOf("Responder", "Marcar como lida")),
            one
        )
    }

    @Test
    fun aNotificationWithoutTextOrTimeIsStillThere() {
        listening(notification(1, title = null, text = " ", millis = 0))
        val one = shown().single()
        assertEquals(PhoneNotification(one.key, CHAT, null, null, POSTED), one)
    }

    @Test
    fun followsWhatIsNewChangedAndRemoved() {
        val seen = mutableListOf<List<String?>>()
        val service = listening(notification(1, "Ana"))
        collecting.launch {
            source.now.collect { now ->
                seen += ((now as DataResult.Ok).value as NotificationsNow.Shown).notifications.map { it.title }
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        listOf(
            { service.onNotificationPosted(notification(2, "Bia")) },
            { service.onNotificationPosted(notification(1, "Ana (2)")) },
            { service.onNotificationRemoved(notification(2, "Bia")) }
        ).forEach { change ->
            change()
            // Two changes that come together are given as one.
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(listOf(listOf("Ana"), listOf("Bia", "Ana"), listOf("Bia", "Ana (2)"), listOf("Ana (2)")), seen)
    }

    @Test
    fun leavesOutThePermanentOnes() {
        val fixed = notification(2, "Sync").apply { notification.flags = Notification.FLAG_NO_CLEAR }
        val service = listening(notification(1, "Music") { setOngoing(true) }, fixed, notification(3, "Ana"))
        service.onNotificationPosted(notification(4, "Call") { setOngoing(true) })
        assertEquals(listOf("Ana"), titles())
        // It becomes a permanent one, and then stops being one.
        service.onNotificationPosted(notification(3, "Ana") { setOngoing(true) })
        assertEquals(emptyList<String>(), titles())
        service.onNotificationPosted(notification(3, "Ana"))
        assertEquals(listOf("Ana"), titles())
    }

    @Test
    fun countsAGroupOnceAndLeavesOutItsSummary() {
        val service = listening(
            notification(1, "Ana") { inGroup("chats") },
            notification(2, "Bia") { inGroup("chats") },
            notification(3, "2 chats") { inGroup("chats", isSummary = true) },
            notification(4, "Update"),
            notification(5, "Letter", app = MAIL) { inGroup("chats") }
        )
        assertEquals(listOf("Letter", "Update", "Bia", "Ana"), titles())
        assertEquals(3, shown().countingGroupsOnce())

        // A summary that is alone is all that the app says.
        service.onNotificationRemoved(notification(1, "Ana"))
        service.onNotificationRemoved(notification(2, "Bia"))
        assertEquals(listOf("Letter", "Update", "2 chats"), titles())
        assertEquals(3, shown().countingGroupsOnce())
    }

    /** Android puts notifications of an app together by itself, which says nothing about what they are. */
    @Test
    fun theGroupsOfAndroidAreNotCounted() {
        val summary = notification(9, null) { inGroup("ranker_group", isSummary = true) }
            .apply { notification.flags = notification.flags or 0x400 }
        listening(notification(1, "Ana"), notification(2, "Bia"), summary)
        shown().let {
            assertEquals(listOf("Bia", "Ana"), it.map { one -> one.title })
            assertEquals(2, it.countingGroupsOnce())
        }
    }

    @Test
    fun whatAndroidCannotGiveIsInvalidUntilTheNextOne() {
        allow(true)
        source.turnOn()
        var isBroken = true
        source.onConnected { if (isBroken) throw SecurityException() else listOf(notification(1, "Ana")) }
        assertEquals(DataResult.Invalid, now())
        isBroken = false
        source.onPosted(notification(1, "Ana"))
        assertEquals(listOf("Ana"), titles())
    }

    @Test
    fun aMessageAboutAnErrorNeverHasWhatItSays() {
        listening(notification(1, "Ana", text = "Oi"))
        val text = now().toString()
        assertTrue(CHAT in text)
        assertFalse("Ana" in text || "Oi" in text)
    }

    @Test
    fun opensTheScreenOfAndroidForThisService() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertTrue(source.accessScreen.open(activity, 1))
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, opened.action)
        assertEquals(
            component.flattenToString(),
            opened.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME)
        )
    }

    private companion object {
        /** When Android got every one of them. */
        const val POSTED = 5_000L
    }
}
