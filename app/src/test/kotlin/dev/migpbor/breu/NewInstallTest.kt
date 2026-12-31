package dev.migpbor.breu

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.isDefault
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installNewApp
import java.io.File
import kotlinx.coroutines.flow.first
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

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun waitForText(text: String) =
        waitFor(text) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForPage(position: String) =
        waitFor(position) { compose.onAllNodesWithContentDescription(position).fetchSemanticsNodes().isNotEmpty() }

    private fun openEveryday() {
        waitForPage("Page 2 of 3")
        compose.onRoot().performTouchInput { swipeLeft() }
        waitForPage("Page 3 of 3")
    }

    /** After what was just opened is on screen, because only then does it get Back. */
    private fun pressBack() {
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun theDefaultLayoutIsSavedBeforeTheUserChangesAnything() {
        waitForPage("Page 2 of 3")
        assertEquals(DefaultLayout, Layout.fromJson(File(app.filesDir, "layout.json").readText()))
        compose.activityRule.scenario.recreate()
        waitForPage("Page 2 of 3")
        assertEquals(DefaultLayout, savedLayout())
    }

    /** In the real app, with its own database. */
    @Test
    fun theTasksOfTheEverydayPageStayAfterARestart() {
        openEveryday()
        // The calendar is the visible one of their stack until then, also after the restart.
        compose.onNodeWithContentDescription("Next month").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft(startX = centerX) }
        waitFor("The tasks") { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        val field = compose.onNode(hasSetTextAction())
        for (title in listOf("Buy bread", "Call the garage")) {
            field.performTextInput(title)
            field.performImeAction()
            waitFor(title) { compose.onAllNodes(isTask(title)).fetchSemanticsNodes().isNotEmpty() }
        }
        compose.onNode(isTask("Buy bread")).performClick()
        waitFor("It is saved") {
            (runWithMainThread { app.tasksSource.tasks.first() } as DataResult.Ok).value.map { it.isDone } ==
                listOf(true, false)
        }
        waitFor("It is on screen") {
            compose.onAllNodes(isTask("Buy bread") and isOn()).fetchSemanticsNodes().isNotEmpty()
        }

        // Closed and opened again, not only turned.
        compose.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            openEveryday()
            waitFor("The open one") { compose.onAllNodes(isTask("Call the garage")).fetchSemanticsNodes().size == 1 }
            compose.onNode(isTask("Call the garage")).assertIsOff()
            compose.onNode(isTask("Buy bread")).assertDoesNotExist()
        }
    }

    private fun isTask(title: String) = hasContentDescription(title) and isToggleable()

    private fun pressHome() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
        }
    }

    /** The library is on the left of the page that Home, Back and a cold start open. */
    @Test
    fun homeAndBackLeadToTheStartPage() {
        waitForPage("Page 2 of 3")
        for (goBack in listOf(::pressBack, ::pressHome)) {
            compose.onRoot().performTouchInput { swipeRight() }
            waitForPage("Page 1 of 3")
            compose.onNodeWithText("Library").assertIsDisplayed()
            goBack()
            waitForPage("Page 2 of 3")
            compose.onRoot().performTouchInput { swipeLeft() }
            waitForPage("Page 3 of 3")
            goBack()
            waitForPage("Page 2 of 3")
        }
        pressBack()
        waitForPage("Page 2 of 3")
    }

    @Test
    fun aColdStartOpensTheStartPageWhereverTheUserLeft() {
        waitForPage("Page 2 of 3")
        compose.onRoot().performTouchInput { swipeRight() }
        waitForPage("Page 1 of 3")
        compose.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use { waitForPage("Page 2 of 3") }
    }

    /** The default pages of the version before this one, on a phone that already has them. */
    @Test
    fun theEverydayPageOfBeforeTheCalendarStaysAsItIs() {
        val before = """{"version":14,"navigation":"Dots","start":"reading","pages":[
            {"id":"reading","modules":[{"id":"clock_1","moduleId":"clock","size":{"rows":6}}]},
            {"id":"everyday","modules":[
                {"id":"tasks_1","moduleId":"tasks","size":{"rows":19}},
                {"id":"favorites_2","moduleId":"favorites","size":{"rows":8}},
                {"id":"gesture_tips_1","moduleId":"gesture_tips","size":{"rows":3}}
            ]}]}"""
        val earlier = Layout.fromJson(before)
        assertEquals(listOf("tasks_1", "favorites_2", "gesture_tips_1"), earlier.pages[1].modules.map { it.id })
        compose.activityRule.scenario.close()
        // As the next start of the app reads it.
        val file = File(app.filesDir, "saved_before.json").apply { writeText(before) }
        val next = LayoutStore(file, { app.modules }, UiTestSources.scope())
        assertEquals(earlier, runWithMainThread { next.layout.first() })
        runWithMainThread { app.layoutStore.update { earlier } }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForPage("Page 1 of 2")
            compose.onRoot().performTouchInput { swipeLeft() }
            waitForPage("Page 2 of 2")
            compose.onNode(hasSetTextAction()).assertIsDisplayed()
            compose.onNodeWithContentDescription("Next month").assertDoesNotExist()
            assertEquals(earlier.copy(version = Layout.CURRENT_VERSION), savedLayout())
        }
    }

    /** As in every version before the start page. */
    @Test
    fun aLayoutWithoutAStartPageOpensOnItsFirstPage() {
        val earlier = Layout.fromJson(checkNotNull(javaClass.getResource("/layout/version_8.json")).readText())
        runWithMainThread { app.layoutStore.update { earlier.copy(previous = null) } }
        compose.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForPage("Page 1 of ${earlier.pages.size}")
            assertEquals(earlier.pages.map { it.id }, savedLayout().pages.map { it.id })
        }
    }

    @Test
    fun anotherStartPageCanBeChosen() {
        waitForPage("Page 2 of 3")
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("start page", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Everyday").performClick()
        compose.onNodeWithText("Start page").assertIsOff().performClick()
        waitFor("Saved") { savedLayout().start == "everyday" }
        compose.onNodeWithText("Start page").assertIsOn().assertIsNotEnabled()
        pressHome()
        waitForPage("Page 3 of 3")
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

        compose.onNodeWithContentDescription("Letters on the edge")
            .performTouchInput { swipe(bottomCenter - Offset(0f, 44f), bottomCenter - Offset(0f, 4f)) }
        pressBack()
        waitForText(PRESS_TIP)

        compose.onNodeWithContentDescription("Page 3 of 3").performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
        compose.pressBackOnMenu()
        compose.onNodeWithText(PRESS_TIP).assertDoesNotExist()
    }

    @Test
    fun withoutTheLettersThereIsNoTipAboutThem() {
        runWithMainThread { app.layoutStore.update { it.copy(index = IndexEdge.Off) } }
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
        waitForPage("Page 2 of 3")
        runWithMainThread {
            app.layoutStore.update {
                it.adding("everyday", "clock").copy(navigation = NavigationStyle.Tabs, index = IndexEdge.Left)
            }
        }
        val mine = savedLayout()
        waitForText("Everyday")
        openSettings()
        compose.onNodeWithText("Restore").performScrollTo().performClick()
        compose.onNodeWithText(UNDO).assertDoesNotExist()
        compose.onNodeWithText(RESTORE).performScrollTo().performClick()
        // Back answers no, and leads to where the question was asked.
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
        compose.onNodeWithText("Bring back the previous pages?").assertIsDisplayed()
        compose.onNodeWithText(UNDO).performClick()
        waitFor("The layout is back") { savedLayout() == mine }
        compose.onNodeWithText(UNDO).assertDoesNotExist()
    }

    private companion object {
        const val SEARCH_TIP = "Swipe up to search your apps."
        const val INDEX_TIP = "Slide over the letters to reach any app."
        const val PRESS_TIP = "Touch and hold an app or the page for its menu."
        const val RESTORE = "Restore default pages"
        const val UNDO = "Bring back previous pages"
    }
}
