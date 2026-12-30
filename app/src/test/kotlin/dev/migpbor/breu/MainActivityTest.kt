package dev.migpbor.breu

import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.core.module.placing
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installNewApp
import dev.migpbor.breu.data.search.installWebSearch
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** With only a module of a later version on the Day page, which then has nothing to show. */
private val OldLayout = EarlierDefaultLayout.copy(
    pages = EarlierDefaultLayout.pages.map { page ->
        page.copy(
            modules = page.modules.filterNot { it.moduleId == "tasks" }
                .map { if (it.moduleId == "calendar") it.copy(moduleId = "from_the_future") else it }
        )
    }
)

/** On an install from before the current default layout, with an empty third page. [NewInstallTest] has a new one. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    private val roleManager =
        ApplicationProvider.getApplicationContext<Application>()
            .getSystemService(RoleManager::class.java)

    /** Runs before the activity starts, since it reads the role as soon as it resumes. */
    @get:Rule(order = 0)
    val homeRoleExists =
        object : ExternalResource() {
            override fun before() = shadowOf(roleManager).addAvailableRole(RoleManager.ROLE_HOME)
        }

    @get:Rule(order = 0)
    val savedLayout =
        object : ExternalResource() {
            override fun before() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                File(app.filesDir, "layout.json").writeText(OldLayout.toJson())
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val store = ApplicationProvider.getApplicationContext<BreuApplication>().layoutStore

    /** As they are saved, with the sizes of their modules. */
    private val defaultPages
        get() = OldLayout.fitted((compose.activity.application as BreuApplication).modules).pages

    private fun savedLayout() = runWithMainThread { store.layout.first() }

    /** Opens them from the Day page, which is still empty. */
    private fun openSettings(
        emptyPage: String = "Nothing here yet",
        edit: String = "Edit page",
        button: String = "Breu settings",
        settings: String = "Settings"
    ) {
        compose.onNodeWithText(emptyPage, substring = true).performTouchInput { longClick() }
        compose.chooseInMenu(edit)
        compose.onNodeWithText(button).performClick()
        compose.onNodeWithText(settings).assertIsDisplayed()
    }

    /** One screen of the settings of Breu, from their list. */
    private fun openSettings(subject: String) {
        openSettings()
        compose.onNodeWithText(subject).performScrollTo().performClick()
    }

    /** From a screen of the settings opened from edit mode: to the settings, to edit mode and to the page. */
    private fun backToThePage() = repeat(3) {
        pressBack()
        compose.waitForIdle()
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForEditor(page: String) = compose.waitUntil(timeoutMillis = 5_000) { compose.isEditorOpen(page) }

    /** The option shows as selected only after the layout is saved. */
    private fun choose(option: String) {
        compose.onNodeWithText(option).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(option) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** The layout is read in the background, so the first page takes a moment. */
    private fun waitForPage(position: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithContentDescription(position).fetchSemanticsNodes().isNotEmpty()
    }

    /** The Day page, the only one without modules to show. */
    private fun openThirdPage() {
        waitForPage("Page 1 of 3")
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun pressHome() = compose.runOnUiThread {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
    }

    @Test
    @Config(qualifiers = "en")
    fun switchingTheNavigationKeepsEveryModuleAndItsSettings() {
        val grayscale = Setting.Toggle("grayscale", label = 0, default = false, batteryImpact = false)
        val before = OldLayout.copy(
            pages = OldLayout.pages.map { page ->
                page.copy(modules = page.modules.map { it.copy(settings = it.settings.with(grayscale, true)) })
            }
        ).fitted((compose.activity.application as BreuApplication).modules)
        runWithMainThread { store.update { before } }
        openThirdPage()
        openSettings("Pages")

        choose("Bottom tabs")
        assertEquals(before.copy(navigation = NavigationStyle.Tabs), savedLayout())

        choose("Swipeable pages")
        assertEquals(before, savedLayout())
    }

    @Test
    @Config(qualifiers = "en")
    fun backFromTheSettingsReturnsToThePageEditorAndThenToThePage() {
        openThirdPage()
        openSettings()
        pressBack()
        compose.onNodeWithContentDescription("Edit: Day").assertIsDisplayed()
        pressBack()
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    private fun assertBackOpensTheFirstPageAndStaysThere() {
        repeat(2) {
            pressBack()
            compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
            assertFalse(compose.activity.isFinishing)
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun backOpensTheFirstPageAndThenDoesNothing() {
        waitForPage("Page 1 of 3")
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
        assertBackOpensTheFirstPageAndStaysThere()

        openThirdPage()
        assertBackOpensTheFirstPageAndStaysThere()
    }

    @Test
    @Config(qualifiers = "en")
    fun backOpensTheFirstTab() {
        runWithMainThread { store.update { OldLayout.copy(navigation = NavigationStyle.Tabs) } }
        waitForText("Day")
        compose.onNodeWithText("Day").performClick()
        compose.onNode(hasText("Day") and isSelected()).assertIsDisplayed()

        pressBack()
        compose.onNode(hasText("Reading") and isSelected()).assertIsDisplayed()
    }

    /** Stopping and starting again, as when an app is opened, must not change which screen gets Back first. */
    @Test
    @Config(qualifiers = "en")
    fun backLeavesEditModeOneStepAtATime() {
        openThirdPage()
        compose.onNodeWithText("Nothing here yet", substring = true).performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("Favorites").performClick()
        waitForText("Favorites")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        for (screen in listOf("Add module", "Favorites")) {
            compose.onNodeWithText(screen).performClick()
            compose.onNodeWithContentDescription("Edit: Day").assertDoesNotExist()
            pressBack()
            compose.onNodeWithContentDescription("Edit: Day").assertIsDisplayed()
        }
        pressBack()
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
        pressBack()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
    }

    private val searchField
        get() = compose.onNodeWithContentDescription(SEARCH)

    private fun openSearch() {
        compose.onRoot().performTouchInput { swipeUp() }
        searchField.assertIsDisplayed().assertIsFocused()
    }

    /** From the page with the clock and the current book. */
    private fun assertSearchIsClosedAndEmpty() {
        searchField.assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
        openSearch()
        compose.onNodeWithText("cam").assertDoesNotExist()
        compose.onNodeWithText(SEARCH).assertIsDisplayed()
    }

    /** Android replaces a label it cannot draw with the package name, so the labels need the real graphics. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h780dp-xhdpi")
    fun appIsFoundFromAPageWithoutAnAppList() {
        installNewApp(App("com.agua", "com.agua.Main", "Água"))
        installNewApp(App("com.instagram", "com.instagram.Main", "Instagram"))
        waitForPage("Page 1 of 3")
        openSearch()
        for ((query, name) in listOf("agua" to "Água", "ÁGU" to "Água", "instagram" to "Instagram")) {
            searchField.performTextReplacement(query)
            waitForText(name)
            compose.onNodeWithText(if (name == "Água") "Instagram" else "Água").assertDoesNotExist()
        }
        searchField.performImeAction()
        assertEquals("com.instagram", shadowOf(compose.activity.application).nextStartedActivity.component?.packageName)
    }

    @Test
    @Config(qualifiers = "en")
    fun backHomeAndASwipeDownCloseTheSearchAndClearIt() {
        waitForPage("Page 1 of 3")
        openSearch()
        for (close in listOf(::pressBack, ::pressHome, { compose.onRoot().performTouchInput { swipeDown() } })) {
            searchField.performTextInput("cam")
            close()
            assertSearchIsClosedAndEmpty()
        }
    }

    @Test
    @Config(qualifiers = "en")
    fun backFromTheSearchReturnsToTheSamePage() {
        openThirdPage()
        openSearch()
        pressBack()
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun searchSurvivesRecreationAndEndsWhenBreuIsLeft() {
        waitForPage("Page 1 of 3")
        openSearch()
        searchField.performTextInput("cam")
        compose.activityRule.scenario.recreate()
        waitForText("cam")

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertSearchIsClosedAndEmpty()
    }

    private val headingM = hasContentDescription("M") and isHeading()

    /** Touches the last letter, M. */
    private fun openIndex() {
        waitForPage(INDEX)
        compose.onNodeWithContentDescription(INDEX).performTouchInput {
            // To the last letter. A tap would go to what is below.
            swipe(bottomCenter - Offset(0f, 44f), bottomCenter - Offset(0f, 4f))
        }
        compose.onNode(headingM).assertIsDisplayed()
    }

    private fun assertIndexIsClosed(page: Int) {
        compose.onNode(headingM).assertDoesNotExist()
        compose.onNodeWithContentDescription("Page $page of 3").assertIsDisplayed()
    }

    /** The launcher is already open and may have read the app list, or not yet. */
    private fun installTwoApps() {
        installNewApp(App("com.agua", "com.agua.Main", "Água"))
        installNewApp(App("com.mapas", "com.mapas.Main", "Mapas"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h780dp-xhdpi")
    fun appsInstalledWhileThePageIsOpenJoinTheAlphabetIndex() {
        waitForPage("Page 1 of 3")
        compose.onNodeWithContentDescription(INDEX).assertDoesNotExist()
        installTwoApps()
        openIndex()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h780dp-xhdpi")
    fun backHomeAndLeavingBreuCloseTheAlphabetIndex() {
        installTwoApps()
        openThirdPage()
        openIndex()
        pressBack()
        assertIndexIsClosed(page = 3)

        openIndex()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(headingM).fetchSemanticsNodes().isNotEmpty() }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertIndexIsClosed(page = 3)

        openIndex()
        pressHome()
        assertIndexIsClosed(page = 1)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h780dp-xhdpi")
    fun settingsMoveTheAlphabetIndexAndTurnItOff() {
        installTwoApps()
        openThirdPage()
        waitForPage(INDEX)
        fun left() = compose.onNodeWithContentDescription(INDEX).fetchSemanticsNode().positionInRoot.x
        assertTrue(left() > 360)

        for ((option, edge) in listOf("Left edge" to IndexEdge.Left, "Off" to IndexEdge.Off)) {
            openSettings("Apps")
            compose.onNodeWithText("Letters on the edge").performClick()
            choose(option)
            assertEquals(edge, savedLayout().index)
            pressBack()
            compose.onNodeWithText("Letters on the edge").assertIsDisplayed()
            backToThePage()
            if (edge == IndexEdge.Left) assertTrue(left() < 360)
        }
        compose.onNodeWithContentDescription(INDEX).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en")
    fun settingsOpenTheSearchAndTurnItsSuggestionsOff() {
        openThirdPage()
        openSettings("Apps")
        val suggest = compose.onNodeWithText("Suggest apps before typing")
        suggest.performScrollTo().assertIsOn().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Suggest apps before typing") and isOff()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(SEARCH).performScrollTo().performClick()
        searchField.assertIsFocused()
        // Back to where it was opened from.
        pressBack()
        searchField.assertDoesNotExist()
        suggest.assertIsOff()
        backToThePage()
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun webSearchStartsOffAndTheSettingsTurnItOn() {
        installWebSearch()
        openThirdPage()
        openSettings("Apps")
        compose.onNodeWithText("Search the web too").performScrollTo().assertIsOff().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Search the web too") and isOn()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(SEARCH).performScrollTo().performClick()
        searchField.performTextInput("café")
        waitForText("Search the web for “café”")
    }

    @Test
    @Config(qualifiers = "en")
    fun settingsSayWhenNoAppCanSearchTheWeb() {
        openThirdPage()
        openSettings("Apps")
        waitForText("No app on this phone can search the web.")
    }

    @Test
    @Config(qualifiers = "en")
    fun homeButtonClosesTheSettingsAndOpensTheFirstPage() {
        openThirdPage()
        openSettings()

        pressHome()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
    }

    private fun editFirstPage() {
        waitForPage("Page 1 of 3")
        // The free space below the clock.
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithContentDescription("Edit: Reading").assertIsDisplayed()
    }

    /** Reads the file as the next start of the app does. It is also the layout JSON to export. */
    private fun waitForSaved(change: String, expected: (Layout) -> Boolean) {
        val file = File(compose.activity.filesDir, "layout.json")
        compose.waitUntil("$change is in the file", timeoutMillis = 5_000) {
            // The save needs the main thread, which only runs here when it is asked to.
            compose.waitForIdle()
            file.exists() && expected(Layout.fromJson(file.readText()))
        }
        assertEquals(file.readText(), savedLayout().toJson())
    }

    private fun Layout.firstPage() = pages.first().modules.map { it.id }

    @Test
    @Config(qualifiers = "en")
    fun everyEditIsInTheSavedLayout() {
        editFirstPage()
        // With a book of 18 rows the page has room for one more module at its minimum, and not at its default size.
        compose.onNodeWithText("Resize modules").performClick()
        compose.onNodeWithContentDescription("Current book", substring = true).performClick()
        for (rows in listOf(12, 15, 18)) {
            compose.onNodeWithText("Larger").performClick()
            waitForSaved("Size") { it.pages.first().modules.last().size?.rows == rows }
        }
        pressBack()
        for (module in listOf("App list", "Favorites")) {
            compose.onNodeWithText("Add module").performScrollTo().performClick()
            // The second time, no module has room even at its smallest size.
            if (module == "Favorites") compose.onNodeWithText("Add here anyway").performScrollTo().performClick()
            compose.onNodeWithText(module).performScrollTo().performClick()
            // The page is full, so the book gives its rows.
            compose.onNodeWithText("No room on this page").assertIsDisplayed()
            compose.onNodeWithText("Current book").performClick()
            waitForText(module)
        }
        // The current book, which this version does not have yet, keeps its place.
        val before = listOf("clock_1", "current_book_1")
        waitForSaved("Add") { it.firstPage() == before + listOf("app_list_1", "favorites_2") }

        waitForText("Favorites")
        compose.dragInEditor("Favorites", rows = -1.4f)
        waitForSaved("Reorder") { it.firstPage() == before + listOf("favorites_2", "app_list_1") }

        compose.onNodeWithText("App list").performClick()
        choose("Text only")
        waitForSaved("Setting") { it.pages.first().modules.last().settings[AppStyle.setting] == AppStyle.TextOnly.id }

        pressBack()
        compose.onNodeWithContentDescription("Remove Favorites").performClick()
        waitForSaved("Remove") { it.firstPage() == before + "app_list_1" }
    }

    @Test
    @Config(qualifiers = "en")
    fun aResizedModuleKeepsItsSizeAfterARestart() {
        editFirstPage()
        compose.onNodeWithText("Resize modules").performClick()
        compose.onNodeWithText("Larger").performClick()
        waitForSaved("Size") { it.pages.first().modules.map { module -> module.size?.rows } == listOf(9, 9) }

        compose.activityRule.scenario.recreate()
        waitForText("9 of 30 rows, full width")
        pressBack()
        compose.onNodeWithContentDescription("Edit: Reading").assertIsDisplayed()
    }

    /** Chosen in the settings of the favorites, and the same in the ones of the app list. */
    @Test
    @Config(qualifiers = "en")
    fun theAppMarkerIsOneChoiceAndSurvivesARestart() {
        // Only the styles with a marker offer it.
        val marked = ModuleSettings().with(AppStyle.setting, AppStyle.Dots.id)
        val modules = (compose.activity.application as BreuApplication).modules
        val pages = listOf(
            Page("page_1", modules = listOf(ModuleInstance("favorites_1", ModuleIds.FAVORITES, marked, ModuleSize(9)))),
            Page("page_2", modules = listOf(ModuleInstance("app_list_1", ModuleIds.APP_LIST, marked)))
        )
        runWithMainThread { store.update { it.copy(pages = pages).fitted(modules) } }
        fun openSettingsOf(module: String) {
            compose.onRoot().performTouchInput { longClick() }
            compose.chooseInMenu("Edit page")
            compose.onNodeWithText(module).performClick()
        }
        waitForPage("Page 1 of 2")
        openSettingsOf("Favorites")
        compose.onNodeWithText("Marker").performScrollTo().performClick()
        choose("Diamond")
        waitForSaved("Marker") { AppMarkerChoice.chosenIn(it) == "diamond" && it.pages == pages }

        compose.activityRule.scenario.recreate()
        waitForText("Diamond")
        pressBack()
        waitForText("Text with a colored marker")
        pressBack()
        waitForText("Resize modules")
        pressBack()
        waitForPage("Page 1 of 2")
        compose.onRoot().performTouchInput { swipeLeft() }
        waitForPage("Page 2 of 2")
        openSettingsOf("App list")
        compose.onNodeWithText("Text with a colored marker").assertIsSelected()
        compose.onNodeWithText("Marker").performScrollTo().performClick()
        compose.onNodeWithText("Diamond").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "en")
    fun newPageIsInBothNavigationStylesAfterARestart() {
        editFirstPage()
        compose.onNodeWithText("Pages").performScrollTo().performClick()
        compose.onNodeWithText("New page").performClick()
        waitForEditor("Page 4")
        pressBack()
        compose.onNodeWithText("Page 4").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Travel")
        waitForSaved("Name") { it.pages == defaultPages + Page("page_1", name = "Travel") }

        compose.activityRule.scenario.recreate()
        waitForText("Leave it empty to use the automatic name.")
        for (screen in listOf("Edit modules", "New page")) {
            pressBack()
            waitForText(screen)
        }
        pressBack()
        waitForEditor("Reading")
        pressBack()
        waitForPage("Page 1 of 4")
        compose.onNodeWithContentDescription("Page 1 of 4").assertIsDisplayed()

        runWithMainThread { store.update { it.copy(navigation = NavigationStyle.Tabs) } }
        waitForText("Travel")
        compose.onNodeWithText("Travel").performClick()
        compose.onNode(hasText("Travel") and isSelected()).assertIsDisplayed()
    }

    private fun Layout.pageIds() = pages.map { it.id }

    @Test
    @Config(qualifiers = "en")
    fun movedAndDeletedPagesAreTheSameAfterARestart() {
        editFirstPage()
        compose.onNodeWithText("Pages").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Move Apps up").performClick()
        waitForSaved("Move") { it.pageIds() == listOf("apps", "reading", "day") }
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithText("Delete page").performClick()
        // The question, whose button has the same words.
        compose.onNodeWithText("Delete page").performClick()
        waitForSaved("Delete") { it.pageIds() == listOf("apps", "reading") }

        compose.activityRule.scenario.recreate()
        waitForText("New page")
        pressBack()
        // Another page is the first now, but the one that was being edited is still open.
        compose.onNodeWithContentDescription("Edit: Reading").assertIsDisplayed()
        pressBack()
        compose.onNodeWithContentDescription("Page 2 of 2").assertIsDisplayed()
        pressHome()
        compose.onNodeWithContentDescription("Page 1 of 2").assertIsDisplayed()
        compose.onNodeWithText("Touch and hold an app and choose “Add to favorites”.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun movedModuleIsOnTheOtherPageAfterARestart() {
        editFirstPage()
        runWithMainThread { store.update { it.adding("reading", "favorites").adding("reading", "app_list") } }
        waitForText("App list")
        compose.onNodeWithText("App list").performClick()
        choose("Text only")
        val moved = savedLayout().pages.first().modules.last()
        compose.onNodeWithText("Move to another page").performScrollTo().performClick()

        compose.activityRule.scenario.recreate()
        waitForText("Move App list")
        // Back returns to the settings without moving anything.
        pressBack()
        compose.onNodeWithText("Move to another page").performScrollTo().performClick()
        compose.onNodeWithText("Day").performClick()
        waitForSaved("Move") {
            it.firstPage() == listOf("clock_1", "current_book_1", "favorites_2") &&
                it.pages.last().modules == defaultPages.last().modules + moved
        }

        compose.activityRule.scenario.recreate()
        waitForEditor("Reading")
        compose.onNodeWithText("App list").assertDoesNotExist()
        compose.onNodeWithText("Favorites").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun deletingTheOpenPageLeadsToTheFirstOne() {
        runWithMainThread { store.update { it.copy(pages = it.pages + Page("page_1", name = "Travel")) } }
        waitForPage("Page 1 of 4")
        repeat(3) { compose.onRoot().performTouchInput { swipeLeft() } }
        compose.onNodeWithContentDescription("Page 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("Nothing here yet", substring = true).performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithContentDescription("Edit: Travel").assertIsDisplayed()

        compose.onNodeWithText("Pages").performScrollTo().performClick()
        compose.onNodeWithText("Travel").performClick()
        compose.onNodeWithText("Delete page").performClick()
        waitForSaved("Delete") { it.pageIds() == OldLayout.pageIds() }
        // Until nobody can undo it, no other page gets its id.
        shadowOf(Looper.getMainLooper()).idleFor(7, TimeUnit.SECONDS)
        waitForSaved("The time to undo passed") { it.removed == null }
        // The new page gets the id of the deleted one, and must not open in its place.
        compose.onNodeWithText("New page").performClick()
        waitForSaved("New page") { it.pages == defaultPages + Page("page_1") }

        // Its editor, the list, and the one that was open below.
        waitForEditor("Page 4")
        repeat(2) {
            pressBack()
            compose.waitForIdle()
        }
        compose.onNodeWithContentDescription("Edit: Reading").assertIsDisplayed()
        pressBack()
        compose.onNodeWithContentDescription("Page 1 of 4").assertIsDisplayed()
    }

    /** An earlier save holds the queue, so the edit is still waiting when the screen goes away. */
    @Test
    @Config(qualifiers = "en")
    fun editIsSavedWhenTheScreenIsDestroyedRightAfterIt() {
        val file = File(compose.activity.filesDir, "layout.json")

        // Nothing is saved yet, so there may be no file.
        fun isSaved() = file.exists() && "favorites_2" in file.readText()
        editFirstPage()
        compose.onNodeWithText("Add module").performClick()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val earlier = CoroutineScope(Dispatchers.IO).launch {
            store.update {
                started.countDown()
                release.await()
                it
            }
        }
        assertTrue(started.await(5, TimeUnit.SECONDS))

        compose.onNodeWithText("Favorites").performClick()
        compose.activityRule.scenario.moveToState(Lifecycle.State.DESTROYED)
        assertFalse(isSaved())
        release.countDown()
        runBlocking { earlier.join() }

        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!isSaved() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("The edit was lost", isSaved())
        assertEquals(listOf("clock_1", "current_book_1", "favorites_2"), Layout.fromJson(file.readText()).firstPage())
    }

    @Test
    @Config(qualifiers = "en")
    fun editModeSurvivesRecreationAndHomeClosesIt() {
        editFirstPage()
        compose.activityRule.scenario.recreate()
        waitForEditor("Reading")

        pressHome()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun pageSurvivesRecreation() {
        openThirdPage()

        compose.activityRule.scenario.recreate()
        waitForText("Nothing here yet")
        compose.onNodeWithContentDescription("Page 3 of 3").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun theVisibleModuleOfAStackIsSavedAndSurvivesRecreation() {
        val modules = (compose.activity.application as BreuApplication).modules
        runWithMainThread { store.update { it.placing(Placement.Stack("current_book_1", onto = "clock_1"), modules) } }
        waitForPage("Current book, module 2 of 2")
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.1f), Offset(right, height * 0.1f))
        }
        compose.onNodeWithContentDescription("Clock, module 1 of 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
        waitForSaved("Visible module") { layout -> layout.pages[0].modules.single { it.shown }.id == "clock_1" }

        compose.activityRule.scenario.recreate()
        waitForPage("Clock, module 1 of 2")
    }

    /** Android builds the screen again in the new language, which also decides between 12 and 24 hours. */
    @Test
    @Config(qualifiers = "en-rUS")
    fun clockFollowsANewLanguageAtOnce() {
        val twelveHours = hasText("AM", substring = true) or hasText("PM", substring = true)
        val portugueseDate = hasText(" de ", substring = true)
        waitForPage("Page 1 of 3")
        compose.onNode(twelveHours).assertIsDisplayed()
        compose.onNode(portugueseDate).assertDoesNotExist()

        RuntimeEnvironment.setQualifiers("+pt-rBR")
        waitForPage("Página 1 de 3")
        compose.onNode(portugueseDate).assertIsDisplayed()
        compose.onNode(hasText(":", substring = true)).assertIsDisplayed()
        compose.onNode(twelveHours).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonRequestsTheHomeRole() {
        openThirdPage()
        openSettings()
        compose.onNodeWithText("Set as Home app").performScrollTo().performClick()

        val expected = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
        val started = shadowOf(compose.activity).nextStartedActivityForResult.intent
        assertEquals(expected.action, started.action)
        assertEquals(
            RoleManager.ROLE_HOME,
            started.getStringExtra("android.intent.extra.ROLE_NAME")
        )
    }

    @Test
    @Config(qualifiers = "pt")
    fun buttonIsTranslated() {
        waitForPage("Página 1 de 3")
        repeat(2) { compose.onRoot().performTouchInput { swipeLeft() } }
        openSettings(
            emptyPage = "Nada aqui ainda",
            edit = "Editar página",
            button = "Configurações do Breu",
            settings = "Configurações"
        )
        compose.onNodeWithText("Definir como app de início").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en")
    fun buttonGoesAwayOnceBreuIsTheHomeApp() {
        openThirdPage()
        openSettings()
        compose.onNodeWithText("Set as Home app").performScrollTo().assertIsDisplayed()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        shadowOf(roleManager).addHeldRole(RoleManager.ROLE_HOME)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Set as Home app").assertDoesNotExist()
    }

    private companion object {
        const val SEARCH = "Search apps"
        const val INDEX = "Letters on the edge"
    }
}
