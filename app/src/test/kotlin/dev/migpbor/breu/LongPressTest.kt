package dev.migpbor.breu

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.modules.apps.AppStyle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The menu of a long press in the whole launcher. The one over a widget is in WidgetModuleTest. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class LongPressTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val agenda = App("com.agenda", "com.agenda.Main", "Agenda")

    /** Before the activity starts, since it reads them at once. The apps end at half of the page. */
    @get:Rule(order = 0)
    val saved = object : ExternalResource() {
        override fun before() {
            installApp(agenda, ColorDrawable(Color.RED))
            val pin = """{"packageName":"${agenda.packageName}","activityName":"${agenda.activityName}"}"""
            File(app.filesDir, "favorites.json")
                .writeText("""{"version":2,"entries":[{"type":"app","pin":$pin}]}""")
            val modules = listOf(
                ModuleInstance("favorites_1", "favorites", size = ModuleSize(6)),
                ModuleInstance("list", "app_list", size = ModuleSize(9))
            )
            val layout = Layout(pages = listOf(Page("1", modules = modules), Page("2")))
            File(app.filesDir, "layout.json").writeText(layout.toJson())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForPage() = compose.waitUntil(timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodesWithText("Agenda").fetchSemanticsNodes().size == 2
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** The favorite is first, and the app list is below it. */
    private fun pressApp(index: Int) = compose.onAllNodesWithText("Agenda")[index].performTouchInput { longClick() }

    private fun pressEmptyArea() = compose.onRoot().performTouchInput {
        longClick(Offset(centerX, height * 0.8f))
    }

    private fun openSettingsAndGoBack(item: String = "Breu settings") {
        compose.chooseInMenu(item)
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Appearance").assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
    }

    @Test
    fun theSettingsOpenFromAnEmptyArea() {
        waitForPage()
        pressEmptyArea()
        assertEquals(listOf("Edit page", "Breu settings"), compose.menuItems())
        openSettingsAndGoBack()
    }

    @Test
    fun theSettingsOpenFromTheFreeSpaceOfAModuleAndSoDoItsOwn() {
        waitForPage()
        // Below the only app of the list.
        val row = compose.onAllNodesWithText("Agenda")[1].fetchSemanticsNode().boundsInRoot
        val free = Offset(row.center.x, row.bottom + 60)
        compose.onRoot().performTouchInput { longClick(free) }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
        openSettingsAndGoBack()

        compose.onRoot().performTouchInput { longClick(free) }
        compose.chooseInMenu("Settings of this module")
        compose.onNodeWithText("App list").assertIsDisplayed()
        compose.onNodeWithText("Color icons").assertIsDisplayed()
        // Back returns to the page, where the press was.
        pressBack()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
    }

    private val ofPage = listOf("Edit page", "Breu settings")
    private val ofFavorites =
        listOf("Edit page", "Settings of this module", "Organize favorites", "New folder", "Breu settings")

    private fun showModules(vararg modules: ModuleInstance) {
        waitForPage()
        val page = Page("1", modules = modules.toList())
        runWithMainThread { assertTrue(app.layoutStore.update { Layout(pages = listOf(page, Page("2"), Page("3"))) }) }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.waitForIdle()
            // The third page says that this is the new layout.
            compose.onAllNodesWithContentDescription("Page 1 of 3").fetchSemanticsNodes().isNotEmpty() &&
                namesFromTheTop().size == modules.size
        }
    }

    private fun namesFromTheTop() =
        compose.onAllNodesWithText("Agenda").fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }

    private fun assertMenuAt(y: Float, items: List<String>) {
        compose.onRoot().performTouchInput { longClick(Offset(centerX, y)) }
        assertEquals("At $y", items, compose.menuItems())
        compose.pressBackOnMenu()
        compose.waitForIdle()
    }

    /** The page spreads the room, but it is still of the favorites, up to the end of the last module. */
    @Test
    fun theRoomThatTheFavoritesLeaveOpensTheirMenu() {
        // Much taller than its only app, so its saved rows would reach past the list.
        showModules(
            ModuleInstance("favorites_1", "favorites", size = ModuleSize(21)),
            ModuleInstance("list", "app_list", size = ModuleSize(9))
        )
        val (favorite, inList) = namesFromTheTop()
        assertMenuAt(favorite.top / 2, ofFavorites)
        assertMenuAt((favorite.bottom + inList.top) / 2, ofFavorites)
        // Below the list, where the saved rows of the favorites would still be.
        assertMenuAt(compose.onRoot().fetchSemanticsNode().size.height * 0.8f, ofPage)
    }

    @Test
    fun belowTheFavoritesAloneIsThePage() {
        showModules(ModuleInstance("favorites_1", "favorites", size = ModuleSize(27)))
        val favorite = namesFromTheTop().single()
        assertMenuAt(favorite.top / 2, ofFavorites)
        assertMenuAt(favorite.bottom + 150, ofPage)
    }

    /** Each one has the room up to the next. */
    @Test
    fun ofTwoFavoritesEachHasItsRoom() {
        val textOnly = ModuleSettings().with(AppStyle.setting, AppStyle.TextOnly.id)
        showModules(
            ModuleInstance("favorites_1", "favorites", textOnly, ModuleSize(9)),
            ModuleInstance("favorites_2", "favorites", size = ModuleSize(9))
        )
        val (one, two) = namesFromTheTop()
        assertMenuAt((one.bottom + two.top) / 2, ofFavorites)
        compose.onRoot().performTouchInput { longClick(Offset(centerX, (one.bottom + two.top) / 2)) }
        compose.chooseInMenu("Settings of this module")
        compose.onNodeWithText("Text only").assertIsSelected()
    }

    private val ofApp =
        listOf("Remove from favorites", "Add to folder", "App info", "Uninstall", "Edit page", "Settings")

    /** In the favorites and in the list. */
    @Test
    fun theSettingsOpenFromAnApp() {
        waitForPage()
        for (index in 0..1) {
            pressApp(index)
            assertEquals(ofApp, compose.menuItems())
            openSettingsAndGoBack("Settings")
            waitForPage()
        }
        assertNull(shadowOf(app as Application).nextStartedActivity)
    }

    private fun searchIsOpen() =
        compose.onAllNodesWithContentDescription("Search apps").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theSettingsOpenFromAnAppInTheSearchAndFromItsText() {
        waitForPage()
        compose.onNodeWithContentDescription("Page 1 of 2")
            .performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        compose.onNodeWithContentDescription("Search apps").performTextInput("agenda")
        waitForText("Agenda")
        compose.onNodeWithText("Agenda").performTouchInput { longClick() }
        assertEquals(ofApp, compose.menuItems())
        openSettingsAndGoBack("Settings")
        assertFalse(searchIsOpen())

        compose.onNodeWithContentDescription("Page 1 of 2")
            .performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        compose.onNodeWithContentDescription("Search apps").performTextInput("breu")
        waitForText("Breu settings")
        compose.onNodeWithText("Breu settings").performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        pressBack()
        assertFalse(searchIsOpen())
    }

    @Test
    fun theSettingsOpenFromAnAppInTheAlphabetIndex() {
        waitForPage()
        compose.onNodeWithContentDescription("Letters on the edge").performTouchInput { longClick() }
        assertFalse(compose.isMenuOpen())
        compose.onNodeWithText("Agenda").performTouchInput { longClick() }
        assertEquals(ofApp, compose.menuItems())
        openSettingsAndGoBack("Settings")
    }

    /** The finger goes on after the menu opens: sideways, which changes the page, and up, which opens the search. */
    @Test
    fun aLongPressThatThenMovesDoesNothingElse() {
        waitForPage()
        val places = listOf(
            compose.onAllNodesWithText("Agenda")[0].fetchSemanticsNode().boundsInRoot.center,
            compose.onAllNodesWithText("Agenda")[1].fetchSemanticsNode().boundsInRoot.center,
            Offset(360f, 1200f)
        )
        for (place in places) {
            for (move in listOf(Offset.Zero, Offset(-30f, 0f), Offset(0f, -30f))) {
                compose.onRoot().performTouchInput {
                    down(place)
                    advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                    move()
                    repeat(10) { moveBy(move) }
                    up()
                }
                assertTrue("$place, $move", compose.isMenuOpen())
                compose.pressBackOnMenu()
                compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
                assertFalse("$place, $move", searchIsOpen())
                assertNull(shadowOf(app as Application).nextStartedActivity)
            }
        }
    }

    @Test
    fun homeClosesTheMenu() {
        waitForPage()
        pressEmptyArea()
        assertTrue(compose.isMenuOpen())
        // Android pauses the launcher to give it the intent.
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        compose.runOnUiThread {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertFalse(compose.isMenuOpen())
        compose.onNode(hasText("Appearance")).assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
    }
}
