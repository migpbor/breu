package dev.migpbor.breu.core.edit

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.deletingPage
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.dragInEditor
import dev.migpbor.breu.ui.theme.BreuTheme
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
class EditScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeModule(
        override val id: String,
        override val name: Int,
        override val description: Int,
        override val settings: List<Setting<*>> = emptyList(),
        override val permissions: Set<String> = emptySet()
    ) : BreuModule {
        override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
    }

    private val style = Setting.Choice(
        key = "style",
        label = R.string.app_style,
        default = "color",
        batteryImpact = true,
        options = listOf(
            Setting.Option("color", R.string.app_style_color_icons),
            Setting.Option("text", R.string.app_style_text)
        )
    )
    private val pinned = Setting.Toggle("pinned", R.string.pinned, default = false, batteryImpact = false)

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("recent_books", R.string.recent_books, R.string.recent_books_description),
            FakeModule(
                "favorites",
                R.string.favorites,
                R.string.favorites_description,
                permissions = setOf("a.permission")
            ),
            FakeModule(ModuleIds.APP_LIST, R.string.app_list, R.string.app_list_description, listOf(style, pinned))
        )
    )

    /** The default layout, with the three modules that this test knows on the Apps page. */
    private val threeModules = EarlierDefaultLayout.copy(
        pages = EarlierDefaultLayout.pages.map { page ->
            val first = ModuleInstance("recent_books_1", "recent_books")
            val last = ModuleInstance("app_list_1", ModuleIds.APP_LIST)
            if (page.id == "apps") page.copy(modules = listOf(first) + page.modules + last) else page
        }
    )

    private var layout by mutableStateOf(threeModules)
    private var saveFailures by mutableIntStateOf(0)
    private var layoutWasReset by mutableStateOf(false)
    private var canSave = true
    private var asked = emptySet<String>()
    private var closed = false
    private var pagesOpen by mutableStateOf(false)
    private var openPageId by mutableStateOf<String?>(null)
    private var editedId by mutableStateOf<String?>(null)
    private lateinit var focus: FocusManager
    private lateinit var backPresses: OnBackPressedDispatcher

    private val ids
        get() = compose.runOnIdle { layout.pages.first { it.id == "apps" }.modules.map { it.id } }

    /** Waits with every change until [saveHeldChanges], as a slow file does. */
    private var holdsChanges = false
    private val held = mutableListOf<(Layout) -> Layout>()

    /** Breu on the screen, until a test leaves it. */
    private val screen = object : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private fun saveHeldChanges() {
        held.forEach { layout = it(layout) }
        held.clear()
    }

    private fun change(change: (Layout) -> Layout, onFailed: () -> Unit = {}) {
        if (holdsChanges) {
            held += change
        } else if (canSave) {
            saveFailures = 0
            layout = change(layout)
        } else {
            saveFailures++
            onFailed()
        }
    }

    /** As the launcher does: the editor of [pageId], over which are the pages and the editor that they lead to. */
    private fun show(pageId: String = "apps", darkTheme: Boolean = true) = compose.setContent {
        CompositionLocalProvider(LocalLifecycleOwner provides screen) { Launcher(pageId, darkTheme) }
    }

    @Composable
    private fun Launcher(pageId: String, darkTheme: Boolean) {
        BreuTheme(darkTheme = darkTheme) {
            focus = LocalFocusManager.current
            backPresses = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            val edit = { id: String ->
                pagesOpen = true
                if (openPageId != id) openPageId = null
                editedId = id
            }
            if (pagesOpen && editedId == null) {
                PagesScreen(
                    layout = layout,
                    registry = registry,
                    back = "Edit page",
                    openPageId = openPageId,
                    onOpenPage = { openPageId = it },
                    saveFailures = saveFailures,
                    onChange = ::change,
                    onDeletePage = { id -> change({ it.deletingPage(id) }) },
                    onEditPage = edit,
                    onClose = { pagesOpen = false }
                )
                return@BreuTheme
            }
            EditScreen(
                layout = layout,
                registry = registry,
                pageId = editedId ?: pageId,
                saveFailures = saveFailures,
                layoutWasReset = layoutWasReset,
                onDismissReset = { layoutWasReset = false },
                onChange = ::change,
                onRemoveModule = { id, _ -> change({ it.removing(id) }) },
                onRequestPermissions = { asked = it },
                onSetUp = {},
                back = stringResource(if (editedId == null) R.string.back else R.string.pages),
                onEditPage = edit,
                onOpenPages = { pagesOpen = true }.takeIf { editedId == null },
                onOpenSettings = {}.takeIf { editedId == null },
                onClose = { if (editedId == null) closed = true else editedId = null }
            )
        }
    }

    private fun pressBack() = compose.runOnIdle { backPresses.onBackPressed() }

    private fun drag(name: String, rows: Float) = compose.dragInEditor(name, rows)

    private fun top(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().top

    @Test
    fun draggedModuleIsSavedInItsNewPlace() {
        show()
        drag("Recent books", rows = 2.5f)
        assertEquals(listOf("favorites_1", "app_list_1", "recent_books_1"), ids)
        assertTrue(top("App list") < top("Recent books"))

        drag("Recent books", rows = -1.2f)
        assertEquals(listOf("favorites_1", "recent_books_1", "app_list_1"), ids)
    }

    /** So that a tap meant for the arrow does not remove the module. */
    @Test
    fun theArrowsKeepTheirDistanceFromTheRemoveButton() {
        show()
        fun boundsOf(button: String) = compose.onNodeWithContentDescription(button).getUnclippedBoundsInRoot()
        val up = boundsOf("Move Favorites up")
        val down = boundsOf("Move Favorites down")
        val remove = boundsOf("Remove Favorites")
        assertEquals(8f, ((remove.left - down.right) - (down.left - up.right)).value, 0.5f)
    }

    @Test
    fun orderThatCouldNotBeSavedGoesBack() {
        canSave = false
        show()
        drag("Recent books", rows = 2.5f)
        compose.onNodeWithText("The change could not be saved. Try again.").assertIsDisplayed()
        assertTrue(top("Recent books") < top("Favorites"))
    }

    @Test
    fun buttonsMoveAModuleOnePlace() {
        show()
        compose.onNodeWithContentDescription("Move Recent books down").performClick()
        assertEquals(listOf("favorites_1", "recent_books_1", "app_list_1"), ids)
        compose.onNodeWithContentDescription("Move App list up").performClick()
        assertEquals(listOf("favorites_1", "app_list_1", "recent_books_1"), ids)
        assertTrue(top("App list") < top("Recent books"))
    }

    @Test
    fun buttonsAreDisabledAtBothEnds() {
        show()
        compose.onNodeWithContentDescription("Move Recent books up").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move Recent books down").assertIsEnabled()
        compose.onNodeWithContentDescription("Move App list up").assertIsEnabled()
        compose.onNodeWithContentDescription("Move App list down").assertIsNotEnabled()
    }

    @Test
    fun moveThatCouldNotBeSavedGoesBack() {
        canSave = false
        show()
        compose.onNodeWithContentDescription("Move Recent books down").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        assertTrue(top("Recent books") < top("Favorites"))
    }

    /** Compose announces a change only inside a region that was already there, and only if it has a size. */
    @Test
    fun everyFailedSaveChangesALiveRegionThatWasAlreadyThere() {
        canSave = false
        show()
        val liveRegion = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val before = compose.onNode(liveRegion).fetchSemanticsNode()
        assertTrue(before.size.height > 0 && before.children.isEmpty())

        val lines = List(2) {
            compose.onNodeWithContentDescription("Move Recent books down").performClick()
            val region = compose.onNode(liveRegion).fetchSemanticsNode()
            assertEquals(before.id, region.id)
            compose.onNode(hasText(SAVE_FAILED) and hasAnyAncestor(liveRegion)).fetchSemanticsNode().id
        }
        assertEquals("The second failure is not a new line", 2, lines.distinct().size)
    }

    @Test
    fun failedSaveIsVisibleOnALongPageWithoutScrolling() {
        repeat(20) { layout = layout.adding("apps", "favorites") }
        canSave = false
        show()
        compose.onNodeWithText("Add module").assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Move Recent books down").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()

        compose.onNodeWithText("Add module").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
    }

    @Test
    fun screenReaderMovesAModuleWithActions() {
        show()
        val actions = compose.onNodeWithText("Recent books").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move down"), actions.map { it.label })
        compose.runOnIdle { actions.single().action() }
        assertEquals(listOf("favorites_1", "recent_books_1", "app_list_1"), ids)
    }

    @Test
    fun addedModuleGoesLastAndAsksForItsPermissions() {
        show()
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("Your favorite apps and folders, one tap away.").assertIsDisplayed()
        assertEquals(emptySet<String>(), asked)

        compose.onNodeWithText("Favorites").performClick()
        assertEquals(listOf("recent_books_1", "favorites_1", "app_list_1", "favorites_2"), ids)
        assertEquals(setOf("a.permission"), asked)
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
    }

    @Test
    fun everyModuleCanBeRemoved() {
        show()
        for (name in listOf("Recent books", "App list", "Favorites")) {
            compose.onNodeWithContentDescription("Remove $name").performClick()
        }
        assertEquals(emptyList<String>(), ids)
        compose.onNodeWithText("No modules on this page yet.").assertIsDisplayed()
    }

    @Test
    fun tapOpensTheSettingsOfTheModule() {
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText("Color icons").assertIsSelected()
        compose.onNodeWithText("Favorite").assertIsOff()

        compose.onNodeWithText("Text only").performClick()
        compose.onNodeWithText("Text only").assertIsSelected()
        compose.onNodeWithText("Favorite").performClick()
        compose.onNodeWithText("Favorite").assertIsOn()

        val saved = compose.runOnIdle { layout.pages[1].modules.last().settings }
        assertEquals("text" to true, saved[style] to saved[pinned])
    }

    @Test
    fun moduleWithoutSettingsSaysSo() {
        show()
        compose.onNodeWithText("Recent books").performClick()
        compose.onNodeWithText("This module has no settings.").assertIsDisplayed()
    }

    @Test
    fun doneCloses() {
        show()
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    private fun capture(name: String, theme: String, marksOne: Boolean = false) {
        compose.captureScreen("edit_${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark", marksOne)
    }

    /** One module is being dragged. */
    private fun capturePage(theme: String) {
        show(darkTheme = theme == "dark")
        compose.dragInEditor("Favorites", rows = 1f, drop = false)
        capture("page", theme)
    }

    @Test
    fun pageDark() = capturePage("dark")

    @Test
    fun pageLight() = capturePage("light")

    /** The last change was not saved. */
    private fun captureSaveFailed(theme: String) {
        saveFailures = 1
        show(darkTheme = theme == "dark")
        capture("save_failed", theme)
    }

    @Test
    fun saveFailedDark() = captureSaveFailed("dark")

    @Test
    fun saveFailedLight() = captureSaveFailed("light")

    @Test
    fun tapDismissesTheResetLine() {
        layoutWasReset = true
        show()
        compose.onNodeWithText("The pages were reset. Tap to dismiss.").performClick()
        compose.onNodeWithText("The pages were reset. Tap to dismiss.").assertDoesNotExist()
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
    }

    private fun captureReset(theme: String) {
        layoutWasReset = true
        show(darkTheme = theme == "dark")
        capture("layout_reset", theme)
    }

    @Test
    fun resetDark() = captureReset("dark")

    @Test
    fun resetLight() = captureReset("light")

    private fun captureEmpty(theme: String, name: String = "empty_page") {
        show(pageId = "day", darkTheme = theme == "dark")
        capture(name, theme)
    }

    @Test
    fun emptyDark() = captureEmpty("dark")

    @Test
    fun emptyLight() = captureEmpty("light")

    private fun captureAdd(theme: String) {
        show(darkTheme = theme == "dark")
        compose.onNodeWithText("Add module").performClick()
        capture("add_module", theme)
    }

    @Test
    fun addDark() = captureAdd("dark")

    @Test
    fun addLight() = captureAdd("light")

    private fun captureSettings(theme: String) {
        show(darkTheme = theme == "dark")
        compose.onNodeWithText("App list").performClick()
        capture("module_settings", theme)
    }

    @Test
    fun settingsDark() = captureSettings("dark")

    @Test
    fun settingsLight() = captureSettings("light")

    private fun captureLargeText(theme: String) {
        show(darkTheme = theme == "dark")
        capture("page_large_text_pt", theme)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = captureLargeText("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = captureLargeText("light")

    /** The line about a failed save. */
    private fun captureLargeTextProblems(theme: String) {
        saveFailures = 1
        show(darkTheme = theme == "dark")
        capture("save_failed_large_text_pt", theme)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextProblemsDark() = captureLargeTextProblems("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextProblemsLight() = captureLargeTextProblems("light")

    private fun captureLargeTextSettings(theme: String) {
        show(darkTheme = theme == "dark")
        compose.onNodeWithText("Lista de apps").performClick()
        capture("module_settings_large_text_pt", theme)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextSettingsDark() = captureLargeTextSettings("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextSettingsLight() = captureLargeTextSettings("light")

    private fun openPages() = compose.onNodeWithText("Pages").performClick()

    @Test
    fun pageIsCreatedAtTheEndAndNamed() {
        show()
        openPages()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithContentDescription("Edit: Page 4").assertIsDisplayed()
        // The way back, which is the list and not the screen of the page.
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("Page 4").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Travel")
        // Saved before leaving the field.
        compose.runOnIdle { assertEquals(threeModules.pages + Page("page_1", name = "Travel"), layout.pages) }

        compose.onNodeWithContentDescription("Page name").performImeAction()
        compose.onNodeWithText("Edit modules").assertIsDisplayed()
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("New page").assertIsDisplayed()
        assertTrue(top("Day") < top("Travel"))
        compose.onNodeWithText("Edit page").performClick()
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
    }

    @Test
    fun renamedPageKeepsItsModulesAndAnEmptyNameBringsTheLabelBack() {
        show(pageId = "reading")
        openPages()
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Books")
        compose.runOnIdle {
            assertEquals(threeModules.pages[0].copy(name = "Books"), layout.pages[0])
        }
        compose.onNodeWithContentDescription("Page name").performTextClearance()
        // The hint of the field is the name the page goes back to.
        compose.onNodeWithText("Reading").assertExists()
        compose.onNodeWithText("Done").performClick()
        compose.onNode(hasText("Name") and hasText("Reading")).assertIsDisplayed()
        compose.runOnIdle { assertEquals(threeModules, layout) }
    }

    @Test
    fun nameThatCouldNotBeSavedStaysInTheFieldAndSaysSo() {
        canSave = false
        show()
        openPages()
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Work")
        compose.onNodeWithText("Work").assertIsDisplayed()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
    }

    private val pageIds
        get() = compose.runOnIdle { layout.pages.map { it.id } }

    @Test
    fun buttonsMoveAPageOnePlace() {
        show()
        openPages()
        compose.onNodeWithContentDescription("Move Reading up").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move Day down").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move Reading down").performClick()
        assertEquals(listOf("apps", "reading", "day"), pageIds)
        compose.onNodeWithContentDescription("Move Day up").performClick()
        assertEquals(listOf("apps", "day", "reading"), pageIds)
        assertTrue(top("Apps") < top("Day") && top("Day") < top("Reading"))
    }

    @Test
    fun pageMoveThatCouldNotBeSavedGoesBack() {
        canSave = false
        show()
        openPages()
        compose.onNodeWithContentDescription("Move Reading down").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        assertTrue(top("Reading") < top("Apps"))
    }

    /** From the list of pages. */
    private fun deletePage(name: String) {
        compose.onNodeWithText(name).performClick()
        compose.onNodeWithText("Delete page").performClick()
    }

    @Test
    fun emptyPageIsDeletedAtOnce() {
        layout = layout.addingPage()
        show()
        openPages()
        deletePage("Page 4")
        compose.runOnIdle { assertEquals(threeModules, layout) }
        compose.onNodeWithText("New page").assertIsDisplayed()
    }

    @Test
    fun pageWithModulesIsDeletedOnlyAfterTheQuestion() {
        show()
        openPages()
        deletePage("Reading")
        compose.onNodeWithText("Delete Reading?").assertIsDisplayed()
        compose.onNodeWithText("2 modules go with it.").assertIsDisplayed()
        // The modules of this test have neither the clock nor the current book.
        compose.onNodeWithText("Modules coming in a later version: 2").assertIsDisplayed()

        // Back to the page, from where the question came.
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Edit modules").assertIsDisplayed()
        compose.onNodeWithText("Pages").performClick()
        compose.runOnIdle { assertEquals(threeModules, layout) }

        deletePage("Reading")
        compose.onNodeWithText("Delete page").performClick()
        compose.onNodeWithText("New page").assertIsDisplayed()
        assertEquals(listOf("apps", "day"), pageIds)
    }

    @Test
    fun questionMentionsALaterVersionOnlyForModulesThisOneDoesNotHave() {
        layout = layout.addingPage().adding("page_1", "favorites")
        show()
        openPages()
        deletePage("Page 4")
        compose.onNodeWithText("1 module goes with it.").assertIsDisplayed()
        compose.onNodeWithText("later version", substring = true).assertDoesNotExist()
    }

    @Test
    fun pageThatHasToStayHasNoDeleteButtonAndSaysWhy() {
        show()
        openPages()
        for (page in listOf("Reading", "Day")) {
            deletePage(page)
            // The question comes after the button, which has the same words.
            compose.onNodeWithText("Delete page").performClick()
        }
        assertEquals(listOf("apps"), pageIds)
        compose.onNodeWithText("Apps").performClick()
        compose.onNodeWithText("Cannot be deleted: only page").assertIsDisplayed()
        compose.onNodeWithText("Delete page").assertDoesNotExist()
    }

    /** What the page can do, and that the keyboard waits for a tap on the name. */
    @Test
    fun aPageOpensItsScreenAndLeadsToItsEditorAndBack() {
        show()
        openPages()
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithContentDescription("Page name").assertDoesNotExist()
        compose.onNode(isFocused()).assertDoesNotExist()
        compose.onNodeWithText("No modules on this page yet.").assertIsDisplayed()
        compose.onNodeWithText("Edit modules").performClick()
        compose.onNodeWithContentDescription("Edit: Day").assertIsDisplayed()
        // They are the way back, so nothing else leads there.
        compose.onNodeWithText("Breu settings").assertDoesNotExist()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Edit modules").assertIsDisplayed()

        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").assertIsFocused()
    }

    @Test
    fun theStartPageIsTurnedOnOnItsScreenAndOffOnlyByAnotherOne() {
        show()
        openPages()
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithText("Start page").assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithText("Start page").assertIsOff().performClick()
        compose.onNodeWithText("Start page").assertIsOn().assertIsNotEnabled()
        compose.runOnIdle { assertEquals("day", layout.start) }
        compose.onNodeWithText("Pages").performClick()

        // The same one after it moves, and the first one again once it is gone.
        compose.onNodeWithContentDescription("Move Day up").performClick()
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Travel")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Start page").assertIsOn()
        compose.runOnIdle { assertEquals("Travel", layout.pages[layout.startIndex].name) }
        repeat(2) { compose.onNodeWithText("Delete page").performClick() }
        compose.runOnIdle { assertEquals("reading", layout.pages[layout.startIndex].id) }
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithText("Start page").assertIsOn()
    }

    @Test
    fun aNewPageThatCouldNotBeSavedOpensNothingAndCanBeTriedAgain() {
        canSave = false
        show()
        openPages()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        compose.onNodeWithText("New page").assertIsDisplayed()
        canSave = true
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithContentDescription("Edit: Page 4").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, layout.pages.size) }
    }

    /** The page is saved only after the user left the list, or never leaves it when they stay. */
    @Test
    fun aNewPageOpensOnlyOnceItIsSavedAndNotAfterTheListWasLeft() {
        holdsChanges = true
        show()
        openPages()
        // The second tap does not make a second page.
        repeat(2) { compose.onNodeWithText("New page").performClick() }
        compose.onNodeWithText("New page").assertIsDisplayed()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithContentDescription("Edit: Page 4").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, layout.pages.size) }

        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText("Edit page").performClick()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
        compose.runOnIdle { assertEquals(5, layout.pages.size) }
    }

    @Test
    fun aNewPageDoesNotOpenOverThePageThatWasOpenedBeforeItWasSaved() {
        holdsChanges = true
        show()
        openPages()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText("Reading").performClick()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithText("Edit modules").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, layout.pages.size) }

        // Nor once the list is there again.
        compose.onNodeWithText("Pages").performClick()
        compose.onNodeWithText("New page").assertIsDisplayed()
    }

    @Test
    fun aNewPageDoesNotOpenWhenBreuWasPausedBeforeItWasSaved() {
        holdsChanges = true
        show()
        openPages()
        compose.onNodeWithText("New page").performClick()
        compose.runOnIdle { screen.registry.currentState = Lifecycle.State.STARTED }
        compose.runOnIdle { screen.registry.currentState = Lifecycle.State.RESUMED }
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithText("New page").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, layout.pages.size) }
    }

    @Test
    fun theFreeRowsOfThePageAreKnownBeforeTheList() {
        show(pageId = "day")
        compose.onNodeWithText("30 rows free on this page").assertIsDisplayed()
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("Favorites").performClick()
        compose.onNodeWithText("27 rows free on this page").assertIsDisplayed()
    }

    private val fullPage
        get() = threeModules.copy(
            pages = threeModules.pages.map { page ->
                val module = ModuleInstance("favorites_9", "favorites", size = ModuleSize(29))
                if (page.id == "day") page.copy(modules = listOf(module)) else page
            }
        )

    @Test
    fun aFullPageOffersANewPageBeforeTheList() {
        layout = fullPage
        show(pageId = "day")
        compose.onNode(hasText("Add module") and hasText("This page is full")).performClick()
        compose.onNodeWithText("Add here anyway").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(fullPage, layout) }

        // One module can still give its rows.
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("Add here anyway").performClick()
        compose.onNodeWithText("Recent books").performClick()
        compose.onNodeWithText("Recent books needs 2 more rows.").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithContentDescription("Edit: Page 4").assertIsDisplayed()
        compose.onNodeWithText("30 rows free on this page").assertIsDisplayed()
        compose.runOnIdle { assertEquals(fullPage.pages + Page("page_1"), layout.pages) }
    }

    /** The question waits for the page. Leaving it, on to the list or back to the editor, opens nothing later. */
    @Test
    fun aNewPageOfAFullPageOpensOnlyWhileTheQuestionIsThere() {
        layout = fullPage
        holdsChanges = true
        show(pageId = "day")
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText("Add here anyway").performClick()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithText("Recent books").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, layout.pages.size) }

        pressBack()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Favorites").performClick()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithContentDescription("Edit: Page 5").assertDoesNotExist()
        compose.onNodeWithText("Change size").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("New page").performClick()
        compose.onNodeWithText("Add here anyway").assertIsDisplayed()
        compose.runOnIdle { saveHeldChanges() }
        compose.onNodeWithContentDescription("Edit: Page 6").assertIsDisplayed()
    }

    @Test
    fun holdingAModuleWithoutMovingItOpensNothing() {
        show()
        compose.dragInEditor("App list", rows = 0f)
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
        assertEquals(listOf("recent_books_1", "favorites_1", "app_list_1"), ids)
    }

    private fun captureFull(theme: String, name: String, add: String) {
        layout = fullPage
        show(pageId = "day", darkTheme = theme == "dark")
        capture("full_page$name", theme)
        compose.onNodeWithText(add).performScrollTo().performClick()
        capture("full_page_question$name", theme)
    }

    @Test
    fun fullDark() = captureFull("dark", "", "Add module")

    @Test
    fun fullLight() = captureFull("light", "", "Add module")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextFullDark() = captureFull("dark", "_large_text_pt", "Adicionar módulo")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextFullLight() = captureFull("light", "_large_text_pt", "Adicionar módulo")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextEmptyDark() = captureEmpty("dark", "empty_page_large_text_pt")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextEmptyLight() = captureEmpty("light", "empty_page_large_text_pt")

    /** The page has one module this version has and two it does not. */
    private fun captureDelete(theme: String, name: String, pages: String, page: String, delete: String) {
        layout = layout.adding("reading", "favorites")
        show(darkTheme = theme == "dark")
        compose.onNodeWithText(pages).performScrollTo().performClick()
        compose.onNodeWithText(page).performScrollTo().performClick()
        compose.onNodeWithText(delete).performScrollTo().performClick()
        capture(name, theme)
    }

    @Test
    fun deleteDark() = captureDelete("dark", "delete_page", "Pages", "Reading", "Delete page")

    @Test
    fun deleteLight() = captureDelete("light", "delete_page", "Pages", "Reading", "Delete page")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDeleteDark() =
        captureDelete("dark", "delete_page_large_text_pt", "Páginas", "Leitura", "Excluir página")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDeleteLight() =
        captureDelete("light", "delete_page_large_text_pt", "Páginas", "Leitura", "Excluir página")

    private fun captureLastPage(theme: String) {
        layout = layout.deletingPage("reading").deletingPage("day")
        show(darkTheme = theme == "dark")
        openPages()
        compose.onNodeWithText("Apps").performClick()
        capture("last_page", theme, marksOne = true)
    }

    @Test
    fun lastPageDark() = captureLastPage("dark")

    @Test
    fun lastPageLight() = captureLastPage("light")

    @Test
    fun moduleMovesToTheChosenPageWithItsSettings() {
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText("Text only").performClick()
        val before = compose.runOnIdle { layout }
        compose.onNodeWithText(MOVE).performClick()
        compose.onNodeWithText("Move App list").assertIsDisplayed()
        // The page it is on is not a choice.
        compose.onNodeWithText("Apps").assertDoesNotExist()
        compose.runOnIdle { assertEquals(before, layout) }

        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithContentDescription("Edit: Apps").assertIsDisplayed()
        compose.onNodeWithText("App list").assertDoesNotExist()
        assertEquals(listOf("recent_books_1", "favorites_1"), ids)
        compose.runOnIdle {
            // The page has modules this version does not know, and they stay before it.
            assertEquals(before.pages[2].modules + before.pages[1].modules.last(), layout.pages[2].modules)
        }
    }

    @Test
    fun moveToAnotherPageThatCouldNotBeSavedKeepsTheModuleAndSaysSo() {
        canSave = false
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText(MOVE).performClick()
        compose.onNodeWithText("Day").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        compose.onNodeWithText("App list").assertIsDisplayed()
        compose.runOnIdle { assertEquals(threeModules, layout) }
    }

    @Test
    fun moveIsHiddenWhenThereIsOnlyOnePage() {
        layout = layout.deletingPage("reading").deletingPage("day")
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText("Text only").assertIsDisplayed()
        compose.onNodeWithText(MOVE).assertDoesNotExist()
    }

    private fun captureMove(theme: String, name: String, module: String, move: String) {
        layout = eightPages
        show(darkTheme = theme == "dark")
        compose.onNodeWithText(module).performScrollTo().performClick()
        compose.onNodeWithText(move).performScrollTo().performClick()
        capture(name, theme)
    }

    @Test
    fun moveDark() = captureMove("dark", "move_module", "App list", MOVE)

    @Test
    fun moveLight() = captureMove("light", "move_module", "App list", MOVE)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextMoveDark() = captureMove("dark", "move_module_large_text_pt", "Lista de apps", MOVE_PT)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextMoveLight() = captureMove("light", "move_module_large_text_pt", "Lista de apps", MOVE_PT)

    private val eightPages
        get() = (1..5).fold(threeModules) { layout, _ -> layout.addingPage() }.renaming("page_1", LONG_NAME)

    private fun capturePages(theme: String, name: String = "pages", button: String = "Pages") {
        layout = eightPages
        show(darkTheme = theme == "dark")
        compose.onNodeWithText(button).performScrollTo().performClick()
        capture(name, theme, marksOne = true)
    }

    @Test
    fun pagesDark() = capturePages("dark")

    @Test
    fun pagesLight() = capturePages("light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextPagesDark() = capturePages("dark", "pages_large_text_pt", "Páginas")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextPagesLight() = capturePages("light", "pages_large_text_pt", "Páginas")

    /** The title of edit mode with a name that does not fit. */
    private fun captureLongTitle(theme: String) {
        layout = eightPages
        show(pageId = "page_1", darkTheme = theme == "dark")
        capture("long_page_name", theme)
    }

    @Test
    fun longTitleDark() = captureLongTitle("dark")

    @Test
    fun longTitleLight() = captureLongTitle("light")

    /** Without focus, so that the blinking cursor is not in the picture. */
    private fun captureRename(theme: String) {
        show(darkTheme = theme == "dark")
        openPages()
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithText("Name").performClick()
        compose.runOnIdle { focus.clearFocus() }
        capture("rename_page", theme)
    }

    @Test
    fun renameDark() = captureRename("dark")

    @Test
    fun renameLight() = captureRename("light")

    private companion object {
        const val LONG_NAME = "Things to read on the train to work every morning"
        const val MOVE = "Move to another page"
        const val MOVE_PT = "Mover para outra página"
        const val SAVE_FAILED = "The change could not be saved. Try again."
    }
}
