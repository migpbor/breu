package dev.migpbor.breu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.reading.CurrentBookModule
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Where each choice of the launcher is reached from, and that every place changes the same saved answer. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SettingsPathsTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()

    @get:Rule(order = 0)
    val savedLayout = object : ExternalResource() {
        override fun before() {
            val pages = listOf(
                Page("one", name = "Books", modules = listOf(ModuleInstance("book_1", "current_book"))),
                Page(
                    "two",
                    name = "Tools",
                    modules = listOf(ModuleInstance("app_list_1", ModuleIds.APP_LIST, size = ModuleSize(12)))
                )
            )
            File(app.filesDir, "layout.json").writeText(Layout(pages = pages).toJson())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun saved() = runWithMainThread { app.layoutStore.layout.first() }

    private fun waitForText(text: String) = compose.waitUntil(text, timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForSaved(change: String, isSaved: (Layout) -> Boolean) = compose.waitUntil(change, 5_000) {
        compose.waitForIdle()
        isSaved(saved())
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun pressBack(times: Int = 1) = repeat(times) {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun assertIsOnThePage(position: Int = 1) =
        compose.onNodeWithContentDescription("Page $position of 2").assertIsDisplayed()

    private fun fromTheMenu(item: String) {
        compose.waitUntil("The page", timeoutMillis = 5_000) {
            compose.onAllNodesWithContentDescription("Page 1 of 2").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu(item)
    }

    /** The settings of the first module of the open page, from edit mode. */
    private fun openModule(name: String) {
        fromTheMenu("Edit page")
        click(name)
    }

    @Test
    fun theColorOfACoverIsOneAnswerInBothPlaces() {
        fun color() = saved().instances.first().settings[CurrentBookModule.coverColor]
        fromTheMenu("Breu settings")
        click("Appearance")
        val inAppearance = compose.onNode(isToggleable() and hasText("Cover of the current book"))
        inAppearance.performScrollTo().assertIsOn().performClick()
        waitForSaved("From Appearance") { !color() }
        pressBack(times = 2)

        openModule("Current book")
        val inTheModule = compose.onNode(isToggleable() and hasText("Show the cover in color"))
        inTheModule.performScrollTo().assertIsOff().performClick()
        waitForSaved("From the module") { color() }
        pressBack(times = 2)

        fromTheMenu("Breu settings")
        click("Appearance")
        inAppearance.performScrollTo().assertIsOn()
    }

    @Test
    fun theStyleAndTheMarkerAreOneAnswerInBothPlaces() {
        fun style() = AppStyle.of(saved().instances.last().settings)
        fromTheMenu("Breu settings")
        click("Apps")
        // The list decides how the search looks, and the screen says so.
        click("Style of the list and the search")
        compose.onNodeWithText("The search and the list that the letters open have this style too.").assertIsDisplayed()
        click("Text with a colored marker")
        waitForSaved("Style from Apps") { style() == AppStyle.Dots }
        pressBack()
        click("Marker")
        click("Beam")
        waitForSaved("Marker from Apps") { AppMarkerChoice.chosenIn(it) == "beam" }
        pressBack(times = 3)

        compose.runOnUiThread { compose.activity.recreate() }
        assertIsOnThePage()
        fromTheMenu("Edit page")
        // The app list is on the other page, so it is opened from there.
        pressBack()
        compose.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-width / 12f, 0f)) }
            up()
        }
        assertIsOnThePage(position = 2)
        compose.onRoot().performTouchInput { longClick(Offset(centerX, height * 0.85f)) }
        compose.chooseInMenu("Edit page")
        click("App list")
        compose.onNodeWithText("Text with a colored marker").performScrollTo().assertIsSelected()
        click("Marker")
        compose.onNodeWithText("Beam").assertIsSelected()
        click("Slit")
        waitForSaved("Marker from the module") { AppMarkerChoice.chosenIn(it) == "slit" }
        // To the settings of the module, and not further.
        pressBack()
        click("Text only")
        waitForSaved("Style from the module") { style() == AppStyle.TextOnly }
        pressBack(times = 2)

        compose.onRoot().performTouchInput { longClick(Offset(centerX, height * 0.85f)) }
        compose.chooseInMenu("Breu settings")
        click("Apps")
        waitForText("Text only, also in the letters")
        waitForText("Slit")
    }

    @Test
    fun thePagesAndHowTheyChangeAreTheSameInBothPlaces() {
        fromTheMenu("Breu settings")
        click("Pages")
        compose.onNodeWithContentDescription("Move Tools up").performClick()
        click("Bottom tabs")
        waitForSaved("From the settings") {
            it.navigation == NavigationStyle.Tabs && it.pages.map { page -> page.id } == listOf("two", "one")
        }
        pressBack(times = 2)

        waitForText("Books")
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        click("Pages")
        compose.onNodeWithText("Bottom tabs").assertIsSelected()
        compose.onNodeWithContentDescription("Move Books up").performClick()
        click("Swipeable pages")
        waitForSaved("From edit mode") {
            it.navigation == NavigationStyle.Pages && it.pages.map { page -> page.id } == listOf("one", "two")
        }
    }

    /** No page has the favorites, and the first one has a module that reads the folders. */
    @Test
    fun theFoldersAndTheFavoritesAreReachedFromTheSettingsAlsoAfterARestart() {
        fromTheMenu("Breu settings")
        click("Reading")
        compose.onNodeWithText("Reading folders").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        waitForText("Reading folders")
        pressBack()
        compose.onNodeWithText("Folders not chosen yet").assertIsDisplayed()

        click("Apps")
        click("Favorites and folders")
        compose.onNodeWithText("Organize favorites").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        waitForText("Organize favorites")
        // To Apps, from where it was opened, and not to the page.
        pressBack()
        compose.onNodeWithText("Letters on the edge").assertIsDisplayed()
        pressBack(times = 2)
        assertIsOnThePage()
    }

    /** Each screen, with a text that only it has. */
    @Test
    fun backReturnsToTheScreenBeforeAlsoFromEditModeAndAfterARestart() {
        val screens = listOf(
            "Pages" to "New page",
            "Appearance" to "Make everything gray",
            "Apps" to "Letters on the edge",
            "Shortcut button" to "Left side",
            "Restore" to "Restore default layout",
            "Help" to "Swipe up on a page"
        )
        fun assertEachOneReturns() {
            for ((name, inside) in screens) {
                click(name)
                compose.onNodeWithText(inside).assertExists()
                pressBack()
                // The list, which no other screen has.
                compose.onNodeWithText("Every gesture").assertExists()
            }
        }
        fromTheMenu("Edit page")
        click("Breu settings")
        assertEachOneReturns()
        click("Appearance")
        click("Theme")
        compose.activityRule.scenario.recreate()
        waitForText("Persiana")
        pressBack()
        compose.onNodeWithText("Make everything gray").assertExists()
        // The name of the screen before does the same as Back.
        click("Settings")
        compose.onNodeWithText("Every gesture").assertExists()
        pressBack()
        compose.onNodeWithText("Edit: Books").assertIsDisplayed()
        pressBack()
        assertIsOnThePage()

        fromTheMenu("Breu settings")
        assertEachOneReturns()
        compose.onNodeWithText("Back").performScrollTo().performClick()
        assertIsOnThePage()
    }
}
