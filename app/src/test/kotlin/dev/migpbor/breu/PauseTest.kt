package dev.migpbor.breu

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pause before an app, in the whole launcher: Feed has one and Agenda has none. AppPauseTest has the wait itself. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PauseTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val looper = shadowOf(Looper.getMainLooper())
    private val agenda = App("com.agenda", "com.agenda.Main", "Agenda")
    private val feed = App("com.feed", "com.feed.Main", "Feed")

    @get:Rule(order = 0)
    val saved = object : ExternalResource() {
        override fun before() {
            listOf(agenda, feed).forEach { installApp(it) }
            fun pin(app: App) = """{"packageName":"${app.packageName}","activityName":"${app.activityName}"}"""
            fun save(name: String, text: String) = File(app.filesDir, name).writeText(text)
            save("focus.json", """{"marks":[{"app":${pin(feed)},"mark":"paused"}]}""")
            save(
                "favorites.json",
                """{"version":2,"entries":[{"type":"folder","id":"f","name":"Pasta",
                    "apps":[${pin(feed)},${pin(agenda)}]}]}"""
            )
            save(
                "shortcut_button.json",
                """{"side":"right","tap":{"type":"app","pin":${pin(feed)},"name":"Feed"},
                    "swipe_up":{"type":"app","pin":${pin(agenda)},"name":"Agenda"}}"""
            )
            val modules = listOf(
                ModuleInstance("favorites_1", "favorites", size = ModuleSize(6)),
                ModuleInstance("list", "app_list", size = ModuleSize(9))
            )
            save("layout.json", Layout(pages = listOf(Page("1", modules = modules), Page("2"))).toJson())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = compose.waitUntil(text, 5_000) {
        compose.waitForIdle()
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun after(seconds: Long) {
        looper.idleFor(Duration.ofSeconds(seconds))
        compose.waitForIdle()
    }

    private fun opened(): String? {
        compose.waitForIdle()
        return shadowOf(app as Application).nextStartedActivity?.component?.packageName
    }

    private val button
        get() = compose.onNode(hasContentDescription("Shortcut button.", substring = true))

    private fun openSearch() {
        compose.onNodeWithContentDescription("Page 1 of 2")
            .performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        compose.onNodeWithContentDescription("Search apps").assertIsDisplayed()
    }

    private fun assertWaits() {
        waitFor("Go back")
        compose.onNodeWithText("Feed").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        assertNull(opened())
    }

    private fun assertOpensOnlyAfterTheWait() {
        assertWaits()
        after(9)
        compose.onNodeWithText("Open").assertIsNotEnabled()
        after(1)
        assertNull("It never opens by itself", opened())
        compose.onNodeWithText("Open").assertIsEnabled().performClick()
        assertEquals(feed.packageName, opened())
        assertIsOver()
    }

    /** Also later, when the wait would have ended. */
    private fun assertIsOver() {
        compose.onNodeWithText("Go back").assertDoesNotExist()
        assertNull(app.appPause.waiting.value)
        after(60)
        assertNull(app.appPause.waiting.value)
        assertNull(opened())
    }

    @Test
    fun theListWaits() {
        waitFor("Feed")
        compose.onNodeWithText("Agenda").performClick()
        assertEquals(agenda.packageName, opened())
        compose.onNodeWithText("Feed").performClick()
        assertOpensOnlyAfterTheWait()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
    }

    @Test
    fun aFolderWaits() {
        waitFor("Pasta")
        for (name in listOf("Agenda", "Feed")) {
            compose.onNodeWithText("Pasta").performClick()
            // The one in the folder is over the one of the list.
            compose.onAllNodes(hasText(name))[1].performClick()
            if (name == "Agenda") {
                assertEquals(agenda.packageName, opened())
                pressBackOnFolder()
            }
        }
        assertOpensOnlyAfterTheWait()
    }

    private fun pressBackOnFolder() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithText("Agenda").fetchSemanticsNodes().size)
    }

    @Test
    fun theSearchWaitsAndIsStillThereAfterGoingBack() {
        waitFor("Feed")
        openSearch()
        compose.onNodeWithContentDescription("Search apps").performTextInput("fee")
        waitFor("Feed")
        compose.onNodeWithContentDescription("Search apps").performImeAction()
        assertWaits()
        compose.onNodeWithText("Go back").performClick()
        compose.onNodeWithText("fee").assertIsDisplayed()
        compose.onNodeWithText("Feed").performClick()
        assertOpensOnlyAfterTheWait()
    }

    @Test
    fun theLettersWaitAndAreStillThereAfterGoingBack() {
        waitFor("Feed")
        compose.onNodeWithContentDescription("Letters on the edge").performTouchInput { longClick() }
        waitFor("F")
        compose.onNodeWithText("Feed").performClick()
        assertWaits()
        pressBack()
        // The heading of the letter, which the list of the page does not have.
        compose.onNodeWithText("F").assertIsDisplayed()
        compose.onNodeWithText("Feed").performClick()
        assertOpensOnlyAfterTheWait()
    }

    @Test
    fun theShortcutButtonWaits() {
        waitFor("Feed")
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertEquals(agenda.packageName, opened())
        button.performClick()
        assertOpensOnlyAfterTheWait()
    }

    private fun startWaiting() {
        waitFor("Feed")
        compose.onNodeWithText("Feed").performClick()
        assertWaits()
        after(5)
    }

    @Test
    fun backCancelsAndTheWaitStartsAgain() {
        startWaiting()
        pressBack()
        assertIsOver()
        compose.onNodeWithText("Feed").performClick()
        assertOpensOnlyAfterTheWait()
    }

    @Test
    fun homeCancels() {
        startWaiting()
        compose.runOnUiThread {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
        }
        assertIsOver()
    }

    /** Nothing goes on while the screen is off, also after the wait was over. */
    @Test
    fun turningTheScreenOffCancels() {
        for (seconds in listOf(0L, 5L)) {
            startWaiting()
            after(seconds)
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            assertNull(app.appPause.waiting.value)
            looper.idleFor(Duration.ofSeconds(60))
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            assertIsOver()
        }
    }

    @Test
    fun turningThePhoneKeepsTheWait() {
        startWaiting()
        compose.activityRule.scenario.recreate()
        waitFor("Go back")
        assertTrue(app.appPause.waiting.value?.isReady == false)
        after(5)
        compose.onNodeWithText("Open").assertIsEnabled()
    }
}
