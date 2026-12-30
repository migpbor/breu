package dev.migpbor.breu

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.uninstallApp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shortcut button in the whole launcher. Its gestures are in ActionButtonTest. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ShortcutButtonTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val agenda = App("com.agenda", "com.agenda.Main", "Agenda")
    private val maps = App("com.mapas", "com.mapas.Main", "Mapas")

    @get:Rule(order = 0)
    val saved = object : ExternalResource() {
        override fun before() {
            installApp(agenda)
            installApp(maps)
            File(app.filesDir, "layout.json").writeText(Layout(pages = listOf(Page("1"), Page("2"))).toJson())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(description: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodesWithContentDescription(description, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private val button
        get() = compose.onNode(hasContentDescription("Shortcut button.", substring = true))

    private fun swipeUpOnTheButton() = button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }

    private fun openedApp(): String? {
        compose.waitForIdle()
        return shadowOf(app as Application).nextStartedActivity?.component?.packageName
    }

    /** Turns it on from the settings of Breu, with Agenda for the tap and Mapas for the swipe up. */
    private fun turnOn() {
        waitFor("Page 1 of 2")
        button.assertDoesNotExist()
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
        compose.onNodeWithText("Shortcut button").performScrollTo().performClick()
        click("Left side")
        compose.onNodeWithText("Left side").assertIsSelected()
        click("Tap")
        click("Agenda")
        click("Swipe up")
        click("Mapas")
        // Back to the settings of Breu, where they were, and then to the page.
        pressBack()
        compose.onNodeWithText("Tap: Agenda. Up: Mapas").assertIsDisplayed()
        pressBack()
        waitFor("Shortcut button. Tap: Agenda. Swipe up: Mapas.")
    }

    @Test
    fun theButtonOpensTheChosenAppsAlsoAfterARestart() {
        turnOn()
        repeat(2) {
            button.performClick()
            assertEquals("com.agenda", openedApp())
            swipeUpOnTheButton()
            assertEquals("com.mapas", openedApp())
            compose.onNodeWithContentDescription("Search apps").assertDoesNotExist()
            compose.activityRule.scenario.recreate()
            waitFor("Shortcut button. Tap: Agenda. Swipe up: Mapas.")
        }
    }

    /** The letters are over the same side of the screen, and end above the button also when it needs a taller bar. */
    @Test
    fun theLettersDoNotTakeASwipeOnTheButton() {
        turnOn()
        button.performTouchInput { longClick() }
        listOf("Right side", "Near", "Larger").forEach {
            compose.onNodeWithText(it).performScrollTo().performClick()
            compose.onNodeWithText(it).assertIsSelected()
        }
        pressBack()
        waitFor("Shortcut button. Tap: Agenda. Swipe up: Mapas.")
        button.performTouchInput { swipe(topRight + Offset(-2f, 2f), topRight + Offset(-2f, -400f)) }
        assertEquals("com.mapas", openedApp())
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
    }

    @Test
    fun aLongPressOpensItsSettingsAndBackReturnsToThePage() {
        turnOn()
        button.performTouchInput { longClick() }
        compose.onNodeWithText("Left side").assertIsSelected()
        click("Tap")
        click("Breu settings")
        click("Swipe up")
        // Not the field with the same words, which searches the apps to choose from.
        compose.onNode(hasText("Search apps") and isSelectable()).performClick()
        compose.waitForIdle()
        pressBack()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()

        swipeUpOnTheButton()
        waitFor("Search apps")
        pressBack()
        button.performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        assertNull(openedApp())
    }

    @Test
    fun anAppThatWasUninstalledDoesNothingAndTheSettingsSayWhy() {
        turnOn()
        uninstallApp(maps)
        waitFor("Shortcut button. Tap: Agenda. Swipe up: Mapas, not installed.")
        swipeUpOnTheButton()
        assertNull(openedApp())
        compose.onNodeWithContentDescription("Search apps").assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()

        button.performTouchInput { longClick() }
        compose.onNodeWithText("Mapas is not installed or is turned off, so nothing opens.").assertIsDisplayed()
    }
}
