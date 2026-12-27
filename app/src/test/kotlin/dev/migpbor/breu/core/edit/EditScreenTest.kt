package dev.migpbor.breu.core.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.deletingPage
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.core.module.renaming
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
        override val sizes = ModuleSizes(minimum = ModuleSize(1), default = ModuleSize(1))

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
            FakeModule(AppAccess.APP_SEARCH, R.string.app_search, R.string.app_search_description),
            FakeModule(
                "favorites",
                R.string.favorites,
                R.string.favorites_description,
                permissions = setOf("a.permission")
            ),
            FakeModule(AppAccess.APP_LIST, R.string.app_list, R.string.app_list_description, listOf(style, pinned))
        )
    )

    private var layout by mutableStateOf(DefaultLayout)
    private var saveFailures by mutableIntStateOf(0)
    private var layoutWasReset by mutableStateOf(false)
    private var canSave = true
    private var asked = emptySet<String>()
    private var closed = false
    private lateinit var focus: FocusManager

    private val ids
        get() = compose.runOnIdle { layout.pages.first { it.id == "apps" }.modules.map { it.id } }

    private fun show(pageId: String = "apps", darkTheme: Boolean = true) = compose.setContent {
        BreuTheme(darkTheme = darkTheme) {
            focus = LocalFocusManager.current
            EditScreen(
                layout = layout,
                registry = registry,
                pageId = pageId,
                saveFailures = saveFailures,
                layoutWasReset = layoutWasReset,
                onDismissReset = { layoutWasReset = false },
                onChange = { change, onFailed ->
                    if (canSave) {
                        saveFailures = 0
                        layout = change(layout)
                    } else {
                        saveFailures++
                        onFailed()
                    }
                },
                onRequestPermissions = { asked = it },
                onSetUp = {},
                onOpenSettings = {},
                onClose = { closed = true }
            )
        }
    }

    private fun drag(name: String, rows: Float) = compose.onNodeWithTag("drag $name").performTouchInput {
        down(center)
        // Small steps, as a finger moves: the row changes place under it.
        repeat(20) { moveBy(Offset(0f, rows * height / 20)) }
        up()
    }

    private fun top(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot().top

    @Test
    fun draggedModuleIsSavedInItsNewPlace() {
        show()
        drag("App search", rows = 2.5f)
        assertEquals(listOf("favorites_1", "app_list_1", "app_search_1"), ids)
        assertTrue(top("App list") < top("App search"))

        drag("App search", rows = -1.2f)
        assertEquals(listOf("favorites_1", "app_search_1", "app_list_1"), ids)
    }

    @Test
    fun orderThatCouldNotBeSavedGoesBack() {
        canSave = false
        show()
        drag("App search", rows = 2.5f)
        compose.onNodeWithText("The change could not be saved.").assertIsDisplayed()
        assertTrue(top("App search") < top("Favorites"))
    }

    @Test
    fun buttonsMoveAModuleOnePlace() {
        show()
        compose.onNodeWithContentDescription("Move App search down").performClick()
        assertEquals(listOf("favorites_1", "app_search_1", "app_list_1"), ids)
        compose.onNodeWithContentDescription("Move App list up").performClick()
        assertEquals(listOf("favorites_1", "app_list_1", "app_search_1"), ids)
        assertTrue(top("App list") < top("App search"))
    }

    @Test
    fun buttonsAreDisabledAtBothEnds() {
        show()
        compose.onNodeWithContentDescription("Move App search up").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Move App search down").assertIsEnabled()
        compose.onNodeWithContentDescription("Move App list up").assertIsEnabled()
        compose.onNodeWithContentDescription("Move App list down").assertIsNotEnabled()
    }

    @Test
    fun moveThatCouldNotBeSavedGoesBack() {
        canSave = false
        show()
        compose.onNodeWithContentDescription("Move App search down").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        assertTrue(top("App search") < top("Favorites"))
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
            compose.onNodeWithContentDescription("Move App search down").performClick()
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
        compose.onNodeWithContentDescription("Move App search down").performClick()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()

        compose.onNodeWithText("Add module").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
    }

    @Test
    fun screenReaderMovesAModuleWithActions() {
        show()
        val actions = compose.onNodeWithText("App search").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move down"), actions.map { it.label })
        compose.runOnIdle { actions.single().action() }
        assertEquals(listOf("favorites_1", "app_search_1", "app_list_1"), ids)
    }

    @Test
    fun addedModuleGoesLastAndAsksForItsPermissions() {
        show()
        compose.onNodeWithText("Add module").performClick()
        compose.onNodeWithText("The apps you pinned, one tap away.").assertIsDisplayed()
        assertEquals(emptySet<String>(), asked)

        compose.onNodeWithText("Favorites").performClick()
        assertEquals(listOf("app_search_1", "favorites_1", "app_list_1", "favorites_2"), ids)
        assertEquals(setOf("a.permission"), asked)
        compose.onNodeWithText("Edit: Apps").assertIsDisplayed()
    }

    @Test
    fun lastAppAccessHasNoRemoveButtonAndSaysWhy() {
        show()
        compose.onNodeWithText(LAST_ACCESS).assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove App search").performClick()
        assertEquals(listOf("favorites_1", "app_list_1"), ids)

        compose.onNodeWithText(LAST_ACCESS).assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove App list").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Favorites").assertIsDisplayed()
    }

    @Test
    fun tapOpensTheSettingsOfTheModule() {
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText("Color icons").assertIsSelected()
        compose.onNodeWithText("Pinned").assertIsOff()

        compose.onNodeWithText("Text only").performClick()
        compose.onNodeWithText("Text only").assertIsSelected()
        compose.onNodeWithText("Pinned").performClick()
        compose.onNodeWithText("Pinned").assertIsOn()

        val saved = compose.runOnIdle { layout.pages[1].modules.last().settings }
        assertEquals("text" to true, saved[style] to saved[pinned])
    }

    @Test
    fun moduleWithoutSettingsSaysSo() {
        show()
        compose.onNodeWithText("App search").performClick()
        compose.onNodeWithText("This module has no settings.").assertIsDisplayed()
    }

    @Test
    fun doneCloses() {
        show()
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    private fun capture(name: String, theme: String) = compose.captureScreen("edit_${name}_$theme")

    /** One module is being dragged. */
    private fun capturePage(theme: String) {
        show(darkTheme = theme == "dark")
        compose.onNodeWithTag("drag Favorites").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, height / 10f)) }
        }
        capture("page", theme)
    }

    @Test
    fun pageDark() = capturePage("dark")

    @Test
    fun pageLight() = capturePage("light")

    /** The page has one way to reach the apps, and the last change was not saved. */
    private fun captureLastAccess(theme: String) {
        layout = layout.removing("app_search_1")
        saveFailures = 1
        show(darkTheme = theme == "dark")
        capture("last_app_access", theme)
    }

    @Test
    fun lastAccessDark() = captureLastAccess("dark")

    @Test
    fun lastAccessLight() = captureLastAccess("light")

    @Test
    fun tapDismissesTheResetLine() {
        layoutWasReset = true
        show()
        compose.onNodeWithText("The layout was reset. Tap to dismiss.").performClick()
        compose.onNodeWithText("The layout was reset. Tap to dismiss.").assertDoesNotExist()
        compose.onNodeWithText("Edit: Apps").assertIsDisplayed()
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

    private fun captureEmpty(theme: String) {
        show(pageId = "day", darkTheme = theme == "dark")
        capture("empty_page", theme)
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

    /** The note of the last access to apps and the line about a failed save. */
    private fun captureLargeTextProblems(theme: String) {
        layout = layout.removing("app_search_1")
        saveFailures = 1
        show(darkTheme = theme == "dark")
        capture("last_app_access_large_text_pt", theme)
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
        compose.onNodeWithText("Page 4").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Travel")
        // Saved before leaving the field.
        compose.runOnIdle { assertEquals(DefaultLayout.pages + Page("page_1", name = "Travel"), layout.pages) }

        compose.onNodeWithContentDescription("Page name").performImeAction()
        compose.onNodeWithText("New page").assertIsDisplayed()
        assertTrue(top("Day") < top("Travel"))
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Edit: Apps").assertIsDisplayed()
    }

    @Test
    fun renamedPageKeepsItsModulesAndAnEmptyNameBringsTheLabelBack() {
        show(pageId = "reading")
        openPages()
        compose.onNodeWithText("Reading").performClick()
        compose.onNodeWithContentDescription("Page name").performTextInput("Books")
        compose.runOnIdle {
            assertEquals(DefaultLayout.pages[0].copy(name = "Books"), layout.pages[0])
        }
        compose.onNodeWithContentDescription("Page name").performTextClearance()
        // The hint of the field is the name the page goes back to.
        compose.onNodeWithText("Reading").assertExists()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Reading").assertIsDisplayed()
        compose.runOnIdle { assertEquals(DefaultLayout, layout) }
    }

    @Test
    fun nameThatCouldNotBeSavedStaysInTheFieldAndSaysSo() {
        canSave = false
        show()
        openPages()
        compose.onNodeWithText("Day").performClick()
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

    @Test
    fun emptyPageIsDeletedAtOnce() {
        layout = layout.addingPage()
        show()
        openPages()
        compose.onNodeWithContentDescription("Delete Page 4").performClick()
        compose.runOnIdle { assertEquals(DefaultLayout, layout) }
        compose.onNodeWithText("New page").assertIsDisplayed()
    }

    @Test
    fun pageWithModulesIsDeletedOnlyAfterTheQuestion() {
        show()
        openPages()
        compose.onNodeWithContentDescription("Delete Reading").performClick()
        compose.onNodeWithText("Delete Reading?").assertIsDisplayed()
        compose.onNodeWithText("2 modules go with it. This cannot be undone.").assertIsDisplayed()
        // The modules of this test have neither the clock nor the current book.
        compose.onNodeWithText("Modules coming in a later version: 2").assertIsDisplayed()

        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("New page").assertIsDisplayed()
        compose.runOnIdle { assertEquals(DefaultLayout, layout) }

        compose.onNodeWithContentDescription("Delete Reading").performClick()
        compose.onNodeWithText("Delete page").performClick()
        compose.onNodeWithText("New page").assertIsDisplayed()
        assertEquals(listOf("apps", "day"), pageIds)
    }

    @Test
    fun questionMentionsALaterVersionOnlyForModulesThisOneDoesNotHave() {
        layout = layout.addingPage().adding("page_1", "favorites")
        show()
        openPages()
        compose.onNodeWithContentDescription("Delete Page 4").performClick()
        compose.onNodeWithText("1 module goes with it. This cannot be undone.").assertIsDisplayed()
        compose.onNodeWithText("later version", substring = true).assertDoesNotExist()
    }

    @Test
    fun pageThatHasToStayHasNoDeleteButtonAndSaysWhy() {
        show()
        openPages()
        compose.onNodeWithText("Cannot be deleted: only way to apps").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete Apps").assertDoesNotExist()

        for (page in listOf("Reading", "Day")) {
            compose.onNodeWithContentDescription("Delete $page").performClick()
            compose.onNodeWithText("Delete page").performClick()
        }
        assertEquals(listOf("apps"), pageIds)
        compose.onNodeWithText("Cannot be deleted: only page").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete Apps").assertDoesNotExist()
    }

    /** The page has one module this version has and two it does not. */
    private fun captureDelete(theme: String, name: String, pages: String, delete: String) {
        layout = layout.adding("reading", "favorites")
        show(darkTheme = theme == "dark")
        compose.onNodeWithText(pages).performScrollTo().performClick()
        compose.onNodeWithContentDescription(delete).performScrollTo().performClick()
        capture(name, theme)
    }

    @Test
    fun deleteDark() = captureDelete("dark", "delete_page", "Pages", "Delete Reading")

    @Test
    fun deleteLight() = captureDelete("light", "delete_page", "Pages", "Delete Reading")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDeleteDark() = captureDelete("dark", "delete_page_large_text_pt", "Páginas", "Excluir Leitura")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDeleteLight() = captureDelete("light", "delete_page_large_text_pt", "Páginas", "Excluir Leitura")

    private fun captureLastPage(theme: String) {
        layout = layout.deletingPage("reading").deletingPage("day")
        show(darkTheme = theme == "dark")
        openPages()
        capture("last_page", theme)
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
        compose.onNodeWithText("Edit: Apps").assertIsDisplayed()
        compose.onNodeWithText("App list").assertDoesNotExist()
        assertEquals(listOf("app_search_1", "favorites_1"), ids)
        compose.runOnIdle {
            // The page has modules this version does not know, and they stay before it.
            assertEquals(before.pages[2].modules + before.pages[1].modules.last(), layout.pages[2].modules)
        }
    }

    @Test
    fun onlyAppAccessCanBeMoved() {
        layout = layout.removing("app_search_1")
        show()
        compose.onNodeWithText("App list").performClick()
        compose.onNodeWithText(MOVE).performClick()
        compose.onNodeWithText("Reading").performClick()
        assertEquals(listOf("favorites_1"), ids)
        compose.runOnIdle { assertEquals("app_list_1", layout.pages[0].modules.last().id) }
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
        compose.runOnIdle { assertEquals(DefaultLayout, layout) }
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
        get() = (1..5).fold(DefaultLayout) { layout, _ -> layout.addingPage() }.renaming("page_1", LONG_NAME)

    private fun capturePages(theme: String, name: String = "pages", button: String = "Pages") {
        layout = eightPages
        show(darkTheme = theme == "dark")
        compose.onNodeWithText(button).performScrollTo().performClick()
        capture(name, theme)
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
        const val SAVE_FAILED = "The change could not be saved."
        const val LAST_ACCESS = "Cannot be removed: only way to apps"
    }
}
