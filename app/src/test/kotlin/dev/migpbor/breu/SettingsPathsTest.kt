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
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.reading.CurrentBookModule
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.TextSize
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
            listOf("Agenda", "Jogo").forEach { installApp(App("com.$it", "com.$it.Main", it)) }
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

    /** Also after a restart and in another theme. */
    @Test
    fun thePositionOfAModuleIsOneAnswerInBothPlaces() {
        val setting = checkNotNull(app.modules.find(ModuleIds.CURRENT_BOOK)?.position)
        fun Layout.position() = shared[setting]
        fromTheMenu("Breu settings")
        click("Appearance")
        waitForText("As in the theme")
        click("Position and space")
        // The clock has the first one.
        compose.onAllNodesWithText("Center")[1].performScrollTo().performClick()
        compose.onAllNodesWithText("Tight").onFirst().performScrollTo().performClick()
        waitForSaved("From Appearance") { it.position() == "center" && it.moduleSpace == SpaceChoice.Tight }
        pressBack()
        waitForText("Chosen by you")
        click("Theme")
        click("Persiana")
        waitForSaved("The theme") { it.themeId == "persiana" }
        pressBack(times = 3)

        compose.activityRule.scenario.recreate()
        openModule("Current book")
        click("Position")
        compose.onNodeWithText("Center").assertIsSelected()
        click("Right")
        waitForSaved("From the module") { it.position() == "right" }
        // As the next start reads it.
        val read = checkNotNull(Layout.fromJson(File(app.filesDir, "layout.json").readText()))
        assertEquals("right", read.position())
        assertEquals(SpaceChoice.Tight, read.moduleSpace)
        assertEquals("persiana", read.themeId)
    }

    /** At once, and also after a restart, in another theme and with the default pages. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theTextSizeCountsAtOnceAndStays() {
        fun height(text: String, substring: Boolean) =
            compose.onNodeWithText(text, substring = substring).fetchSemanticsNode().size.height
        fromTheMenu("Breu settings")
        click("Appearance")
        click("Text size")
        val normal = height("Works together", substring = true)
        click("Very large")
        compose.waitUntil("Larger text on the same screen", timeoutMillis = 5_000) {
            height("Works together", substring = true) > normal
        }
        compose.onNodeWithText("Very large").assertIsSelected()
        waitForSaved("The size") { it.textSize == TextSize.VeryLarge }
        pressBack()
        click("Theme")
        click("Reticula")
        waitForSaved("The theme") { it.themeId == "reticula" }
        pressBack(times = 2)
        click("Restore")
        click("Restore default pages")
        compose.onAllNodesWithText("Restore").onLast().performClick()
        waitForSaved("The default pages") { it.previous != null }
        assertEquals(TextSize.VeryLarge, saved().textSize)

        compose.activityRule.scenario.recreate()
        waitForText("Bring back previous pages")
        assertEquals(
            TextSize.VeryLarge,
            Layout.fromJson(File(app.filesDir, "layout.json").readText()).textSize
        )
        click("Bring back previous pages")
        compose.onNodeWithText("Bring back previous pages").performClick()
        waitForSaved("The pages from before") { it.previous == null }
        assertEquals(TextSize.VeryLarge, saved().textSize)
    }

    @Test
    fun theStyleAndTheMarkerAreOneAnswerInBothPlaces() {
        fun style() = AppStyle.of(saved().instances.last().settings)
        fromTheMenu("Breu settings")
        click("Apps")
        // No style has a marker.
        compose.onNodeWithText("Marker").assertDoesNotExist()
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

        val before = compose.activity
        compose.runOnUiThread { before.recreate() }
        // The new screen is empty until the layout is read again, which waitForIdle does not wait for.
        compose.waitUntil("The page after the restart", timeoutMillis = 5_000) {
            compose.waitForIdle()
            compose.activity !== before &&
                compose.onAllNodesWithContentDescription("Page 1 of 2").fetchSemanticsNodes().isNotEmpty()
        }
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
        compose.onNodeWithText("Marker").assertDoesNotExist()
        pressBack(times = 2)

        compose.onRoot().performTouchInput { longClick(Offset(centerX, height * 0.85f)) }
        compose.chooseInMenu("Breu settings")
        click("Apps")
        waitForText("Text only, also in the letters")
        compose.onNodeWithText("Marker").assertDoesNotExist()
        // A style that has one brings back the choice of before.
        click("Style of the list and the search")
        click("Text with a gray marker")
        pressBack()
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

    /** From the settings of Breu, without leaving them, also when Android rebuilds Breu in the editor. */
    @Test
    fun aNewPageGetsAModuleANameAndBecomesTheStartPageInTheSettings() {
        fromTheMenu("Breu settings")
        click("Pages")
        click("New page")
        compose.waitUntil("The editor of the new page", 5_000) { compose.isEditorOpen("Page 3") }
        compose.activityRule.scenario.recreate()
        compose.waitUntil("The editor after a restart", 5_000) { compose.isEditorOpen("Page 3") }
        click("Add module")
        click("Clock")
        waitForText("With the date")
        waitForSaved("The module") { it.pages.last().modules.map { module -> module.moduleId } == listOf("clock") }

        // To the list, and not to a screen of the page that was never opened.
        pressBack()
        click("Page 3")
        click("Name")
        compose.onNodeWithContentDescription("Page name").performTextInput("Travel")
        click("Done")
        compose.onNodeWithText("Start page").performScrollTo().assertIsOff().performClick()
        waitForSaved("The name and the start") { it.pages[it.startIndex].name == "Travel" }
        compose.onNodeWithText("Start page").assertIsOn()

        // The editor leads back to the screen of the page, and that one to the list.
        click("Edit modules")
        assertTrue(compose.isEditorOpen("Travel"))
        compose.onNodeWithText("Page").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Edit modules").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("New page").assertIsDisplayed()
        pressBack(times = 3)
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    /** Its setup starts as in edit mode, and its end leads back to the editor. */
    @Test
    fun aModuleAddedInTheSettingsStartsItsSetup() {
        fromTheMenu("Breu settings")
        click("Pages")
        click("Tools")
        click("Edit modules")
        click("Add module")
        click("Library")
        waitForText("Reading folders")
        pressBack()
        assertTrue(compose.isEditorOpen("Tools"))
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

    /** Also while a group is open, whose way back is the screen with both. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFocusAppsAreSavedAndTheSameAfterARestart() {
        fromTheMenu("Breu settings")
        click("Focus")
        click("Essential apps")
        waitForText("Agenda")
        compose.onNode(isToggleable() and hasText("Agenda")).performClick()
        compose.onNodeWithText("Done").performClick()
        click("Apps with a pause")
        compose.onNode(isToggleable() and hasText("Jogo")).performClick()
        val file = File(app.filesDir, "focus.json")
        compose.waitUntil("Both are saved", 5_000) {
            compose.waitForIdle()
            file.isFile && "essential" in file.readText() && "paused" in file.readText()
        }
        compose.activityRule.scenario.recreate()
        waitForText("They open after a pause.")
        compose.onNode(isToggleable() and hasText("Jogo")).assertIsOn()
        compose.onNode(isToggleable() and hasText("Agenda")).assertIsOff()
        pressBack()
        assertEquals(2, compose.onAllNodesWithText("1 app").fetchSemanticsNodes().size)
        pressBack()
        compose.onNodeWithText("Every gesture").assertExists()
    }

    /** Each screen, with a text that only it has. */
    @Test
    fun backReturnsToTheScreenBeforeAlsoFromEditModeAndAfterARestart() {
        val screens = listOf(
            "Pages" to "New page",
            "Appearance" to "Make everything gray",
            "Apps" to "Letters on the edge",
            "Focus" to "Essential apps",
            "Shortcut button" to "Left side",
            "Restore" to "Restore default pages",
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
        click("Position and space")
        compose.activityRule.scenario.recreate()
        waitForText("Space between lines")
        pressBack()
        compose.onNodeWithText("Make everything gray").assertExists()
        // The name of the screen before does the same as Back.
        click("Settings")
        compose.onNodeWithText("Every gesture").assertExists()
        pressBack()
        compose.onNodeWithContentDescription("Edit: Books").assertIsDisplayed()
        pressBack()
        assertIsOnThePage()

        fromTheMenu("Breu settings")
        assertEachOneReturns()
        compose.onNodeWithText("Back").performScrollTo().performClick()
        assertIsOnThePage()
    }
}
