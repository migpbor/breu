package dev.migpbor.breu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.isDefault
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installNewApp
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class NewInstallTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()

    private fun savedLayout() = runBlocking { app.layoutStore.layout.first() }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun waitForText(text: String) =
        waitFor(text) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForPage(position: String) =
        waitFor(position) { compose.onAllNodesWithContentDescription(position).fetchSemanticsNodes().isNotEmpty() }

    private fun openEveryday() {
        waitForPage("Page 1 of 2")
        compose.onRoot().performTouchInput { swipeLeft() }
        waitForPage("Page 2 of 2")
    }

    /** After what was just opened is on screen, because only then does it get Back. */
    private fun pressBack() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun theDefaultLayoutIsSavedBeforeTheUserChangesAnything() {
        waitForPage("Page 1 of 2")
        assertEquals(DefaultLayout, Layout.fromJson(File(app.filesDir, "layout.json").readText()))
        compose.activityRule.scenario.recreate()
        waitForPage("Page 1 of 2")
        assertEquals(DefaultLayout, savedLayout())
    }

    @Test
    fun eachGestureLeadsToTheTipOfTheNextOne() {
        installNewApp(App("com.mapas", "com.mapas.Main", "Mapas"))
        openEveryday()
        waitForText(SEARCH_TIP)
        compose.onRoot().performTouchInput { swipeUp() }
        pressBack()
        waitForText(INDEX_TIP)
        compose.onNodeWithText(SEARCH_TIP).assertDoesNotExist()

        compose.onNodeWithContentDescription("Alphabet index")
            .performTouchInput { click(bottomCenter - Offset(0f, 4f)) }
        pressBack()
        waitForText(PRESS_TIP)

        compose.onNodeWithContentDescription("Page 2 of 2").performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
        compose.pressBackOnMenu()
        compose.onNodeWithText(PRESS_TIP).assertDoesNotExist()
    }

    @Test
    fun withoutTheLettersThereIsNoTipAboutThem() {
        runBlocking { app.layoutStore.update { it.copy(index = IndexEdge.Off) } }
        openEveryday()
        waitForText(SEARCH_TIP)
        compose.onNodeWithText(SEARCH_TIP).performClick()
        waitForText(PRESS_TIP)
    }

    private fun openSettings() {
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
    }

    @Test
    fun theDefaultLayoutCanBeRestoredAndThatCanBeUndoneAfterARestart() {
        waitForPage("Page 1 of 2")
        runBlocking {
            app.layoutStore.update {
                it.adding("everyday", "clock").copy(navigation = NavigationStyle.Tabs, index = IndexEdge.Left)
            }
        }
        val mine = savedLayout()
        waitForText("Everyday")
        openSettings()
        compose.onNodeWithText(UNDO).assertDoesNotExist()
        compose.onNodeWithText(RESTORE).performScrollTo().performClick()
        // Back answers no, and leads to the settings.
        pressBack()
        compose.onNodeWithText(RESTORE).assertIsDisplayed().performClick()
        assertEquals(mine, savedLayout())
        compose.onNodeWithText("Restore").performClick()
        waitForText(UNDO)
        assertTrue(savedLayout().isDefault())
        compose.onNodeWithText(RESTORE).assertIsNotEnabled()

        compose.activityRule.scenario.recreate()
        waitForText(UNDO)
        compose.onNodeWithText(UNDO).performScrollTo().performClick()
        compose.onNodeWithText("Bring back the previous layout?").assertIsDisplayed()
        compose.onNodeWithText(UNDO).performClick()
        waitFor("The layout is back") { savedLayout() == mine }
        compose.onNodeWithText(UNDO).assertDoesNotExist()
    }

    private companion object {
        const val SEARCH_TIP = "Swipe up to search your apps."
        const val INDEX_TIP = "Slide over the letters to reach any app."
        const val PRESS_TIP = "Touch and hold the page to edit it."
        const val RESTORE = "Restore default layout"
        const val UNDO = "Bring back previous layout"
    }
}
