package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.uninstallApp
import dev.migpbor.breu.isEditorOf
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Folders in the whole launcher, from the page to the screen that changes them. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class FavoriteFoldersTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val labels = listOf(
        "Agenda", "Biblioteca", "Calculadora", "Dicionário", "E-mail",
        "Fórum", "Grade de horários", "Horário dos ônibus", "Moodle", "Notas"
    )

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    private fun pin(label: String) = app(label).run {
        """{"packageName":"$packageName","activityName":"$activityName"}"""
    }

    /** One app before the folders and one after: ten apps in the first and none in the second. */
    private val saved = labels.joinToString { pin(it) }.let { ten ->
        """{"version":2,"entries":[{"type":"app","pin":${pin("Notas")}},""" +
            """{"type":"folder","id":"uni","name":"Universidade","apps":[$ten]},""" +
            """{"type":"folder","id":"empty","name":"Vazia","apps":[]},{"type":"app","pin":${pin("Agenda")}}]}"""
    }

    /** Before the activity starts, since it reads the apps and the favorites at once. */
    @get:Rule(order = 0)
    val favorites = object : ExternalResource() {
        override fun before() {
            labels.forEach { installApp(app(it), ColorDrawable(Color.RED)) }
            File(app.filesDir, "favorites.json").writeText(saved)
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun show(
        style: AppStyle = AppStyle.GrayIcons,
        theme: ThemeStyle = ThemeStyle.Dark,
        size: ModuleSize = ModuleSize(15)
    ) {
        val settings = ModuleSettings().with(AppStyle.setting, style.id)
        val page = Page("1", modules = listOf(ModuleInstance("favorites_1", "favorites", settings, size)))
        runWithMainThread { assertTrue(app.layoutStore.update { Layout(theme = theme, pages = listOf(page)) }) }
        waitFor(if (size.width == ModuleWidth.Half) hasContentDescription("Universidade") else hasText("Universidade"))
    }

    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        waitFor(hasText(text))
        compose.onNodeWithText(text).performClick()
    }

    private val inFolder = hasAnyAncestor(isPopup())

    private fun isFolderOpen(): Boolean {
        compose.waitForIdle()
        return compose.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty()
    }

    private fun open(folder: String = "Universidade") {
        tap(folder)
        assertTrue(isFolderOpen())
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    /** The folder has a window of its own, which gets the keys and the taps outside it. */
    private fun inFolderWindow(action: (View) -> Unit) {
        val folder = (compose.onNode(isPopup()).fetchSemanticsNode().root as ViewRootForTest).view.rootView
        compose.runOnUiThread { action(folder) }
    }

    private fun pressBackOnFolder() = inFolderWindow { folder ->
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            folder.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_BACK))
        }
    }

    private fun tapAboveFolder() = inFolderWindow { folder ->
        val now = SystemClock.uptimeMillis()
        folder.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, -20f, 0))
    }

    /** Android pauses the launcher to give it the intent. */
    private fun pressHome() {
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        compose.runOnUiThread {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun String.of(theme: ThemeStyle) = this + if (theme == ThemeStyle.Dark) "_dark" else "_light"

    private fun captureRows(theme: ThemeStyle) {
        for (style in listOf(AppStyle.GrayIcons, AppStyle.TextOnly, AppStyle.Dots)) {
            show(style, theme)
            compose.captureScreen("folder_row_${style.id}".of(theme))
        }
        show(AppStyle.GrayIcons, theme, ModuleSize(6, ModuleWidth.Half))
        compose.captureScreen("folder_row_smallest".of(theme))
    }

    @Test
    fun rowsDark() = captureRows(ThemeStyle.Dark)

    @Test
    fun rowsLight() = captureRows(ThemeStyle.Light)

    private fun captureOpen(theme: ThemeStyle) {
        show(theme = theme)
        open()
        compose.captureScreen("folder_open".of(theme))
        tapAboveFolder()
        open("Vazia")
        compose.captureScreen("folder_open_empty".of(theme))
    }

    @Test
    fun openDark() = captureOpen(ThemeStyle.Dark)

    @Test
    fun openLight() = captureOpen(ThemeStyle.Light)

    private fun captureLargeText(theme: ThemeStyle) {
        show(theme = theme)
        open()
        compose.captureScreen("folder_open_large_text".of(theme))
        val screen = compose.screenImage()
        val folder = compose.onNode(isPopup()).fetchSemanticsNode().size
        assertTrue("$folder", folder.width <= screen.width && folder.height <= screen.height)
        labels.forEach { label ->
            compose.onNode(hasScrollToIndexAction() and inFolder).performScrollToNode(hasText(label))
            compose.onNode(hasText(label) and inFolder).assertIsDisplayed()
        }
        compose.onNode(hasText("Notas") and inFolder).performClick()
        assertEquals("com.Notas", shadowOf(app as Application).nextStartedActivity.component?.packageName)
    }

    @Test
    @Config(fontScale = 2f)
    fun tenAppsWithLargeTextDark() = captureLargeText(ThemeStyle.Dark)

    @Test
    @Config(fontScale = 2f)
    fun tenAppsWithLargeTextLight() = captureLargeText(ThemeStyle.Light)

    @Test
    fun openingAFolderMovesNothingOnThePage() {
        show()
        fun places() = labels.filter { it in listOf("Agenda", "Notas") }.map { label ->
            compose.onAllNodesWithText(label).onFirst().fetchSemanticsNode().boundsInRoot
        }
        val before = places()
        open("Vazia")
        assertEquals(before, places())
    }

    @Test
    fun aTapOutsideBackAndHomeCloseTheFolder() {
        show()
        open()
        tapAboveFolder()
        assertTrue(!isFolderOpen())

        open()
        pressBackOnFolder()
        assertTrue(!isFolderOpen())

        open()
        pressHome()
        assertTrue(!isFolderOpen())
        assertEquals(null, shadowOf(app as Application).nextStartedActivity)
    }

    @Test
    fun anUninstalledAppLeavesAnOpenFolder() {
        show()
        open()
        uninstallApp(app("Biblioteca"))
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Biblioteca")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasText("Calculadora") and inFolder).assertIsDisplayed()
    }

    @Test
    fun theMenuOfAnAppInAFolderPinsIt() {
        show()
        open()
        compose.onNode(hasText("Biblioteca") and inFolder).performTouchInput { longClick() }
        compose.chooseInMenu("Add to favorites")
        waitFor(hasText("Biblioteca") and hasContentDescription("Favorite"))
    }

    private fun organize() {
        holdFreeSpace()
        compose.chooseInMenu("Organize favorites")
        waitFor(hasText("New folder"))
    }

    private fun captureOrganizing(theme: ThemeStyle) {
        show(theme = theme)
        organize()
        compose.captureScreen("organize_favorites".of(theme))
        tap("Universidade")
        compose.captureScreen("organize_folder".of(theme))
        compose.onNodeWithText("Choose apps").performScrollTo()
        tap("Choose apps")
        compose.captureScreen("organize_folder_apps".of(theme))
        pressBack()
        waitFor(hasText("Delete folder"))
        compose.onNodeWithText("Delete folder").performScrollTo()
        tap("Delete folder")
        compose.captureScreen("organize_delete_folder".of(theme))
    }

    @Test
    fun organizingDark() = captureOrganizing(ThemeStyle.Dark)

    @Test
    fun organizingLight() = captureOrganizing(ThemeStyle.Light)

    private fun inPicker(label: String): SemanticsNodeInteraction {
        waitFor(hasScrollToIndexAction())
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        return compose.onNodeWithText(label)
    }

    /** The row above another one on screen, without the text of the page or the buttons. */
    private fun top(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().positionInRoot.y

    private fun nameNewFolder(name: String) {
        waitFor(hasContentDescription("Folder name"))
        compose.onNodeWithContentDescription("Folder name").assertIsFocused().performTextInput(name)
    }

    /** Holding it, and "Edit" inside it. Back then leads to the page, and not to the favorites. */
    @Test
    fun aFolderOpensItsOwnScreenAndBackReturnsToThePage() {
        show()
        waitFor(hasText("Universidade"))
        compose.onNodeWithText("Universidade").performTouchInput { longClick() }
        waitFor(hasContentDescription("Remove Calculadora from the folder"))
        compose.onNodeWithContentDescription("Folder name").assert(hasText("Universidade"))
        compose.onNodeWithText("New folder").assertDoesNotExist()

        // Also after another step.
        compose.onNodeWithText("Choose apps").performScrollTo()
        tap("Choose apps")
        waitFor(hasText("Apps in Universidade"))
        pressBack()
        waitFor(hasText("Delete folder"))
        pressBack()
        waitFor(hasText("Vazia"))
        compose.onNodeWithText("Organize favorites").assertDoesNotExist()

        open("Vazia")
        tap("Edit")
        waitFor(hasContentDescription("Folder name") and hasText("Vazia"))
        assertTrue(!isFolderOpen())
        pressBack()
        waitFor(hasText("Universidade"))
        compose.onNodeWithText("Organize favorites").assertDoesNotExist()
    }

    /** From the favorites, which it goes back to, and from the menu of the page. */
    @Test
    fun givingUpANewFolderMakesNothing() {
        show()
        organize()
        for (leave in listOf({ tap("Cancel") }, { pressBack() })) {
            tap("New folder")
            nameNewFolder("Leitura")
            // It would say the same as one of the buttons of the question.
            compose.onAllNodesWithText("Done").assertCountEquals(1)
            leave()
            waitFor(hasContentDescription("Move Vazia up"))
        }
        tap("Done")

        for (leave in listOf({ tap("Cancel") }, { pressBack() }, { pressHome() })) {
            holdFreeSpace()
            compose.chooseInMenu("New folder")
            nameNewFolder("Leitura")
            leave()
            waitFor(hasText("Vazia"))
            compose.onNodeWithText("Organize favorites").assertDoesNotExist()
        }
        assertEquals(saved, file())
    }

    /** The folders are deleted on their own screens, which ask first. */
    @Test
    fun aRowRemovesItsAppAndUndoBringsItBack() {
        show()
        organize()
        compose.onNodeWithContentDescription("Move Vazia up").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { top("Vazia") < top("Universidade") }
        val before = file()
        compose.onNodeWithContentDescription("Remove Vazia from favorites").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove Notas from favorites").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText("Notas").fetchSemanticsNodes().isEmpty() }
        undo("Removed from favorites", before)
        waitFor(hasText("Notas"))
    }

    private fun captureNewFolder(theme: ThemeStyle) {
        show(theme = theme)
        organize()
        tap("New folder")
        waitFor(hasContentDescription("Folder name"))
        compose.captureScreen("organize_new_folder".of(theme))
    }

    @Test
    fun newFolderDark() = captureNewFolder(ThemeStyle.Dark)

    @Test
    fun newFolderLight() = captureNewFolder(ThemeStyle.Light)

    @Test
    fun createsNamesFillsOrdersAndDeletesAFolder() {
        show()
        organize()
        tap("New folder")
        nameNewFolder("Leitura")
        assertEquals("Nothing before the name is confirmed", saved, file())
        tap("Done")
        waitFor(hasText("Delete folder"))
        tap("Choose apps")
        for (label in listOf("Moodle", "Biblioteca")) {
            inPicker(label).performClick()
            waitFor(hasText(label) and isOn())
            compose.onNodeWithText(label).assertIsOn()
        }
        // The picker has the only button to finish, which goes back to the folder.
        tap("Done")
        waitFor(hasContentDescription("Move Biblioteca up"))
        assertTrue(top("Moodle") < top("Biblioteca"))
        compose.onNodeWithContentDescription("Move Biblioteca up").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { top("Biblioteca") < top("Moodle") }
        compose.onNodeWithContentDescription("Remove Moodle from the folder").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Moodle").fetchSemanticsNodes().isEmpty()
        }

        // To the list, where the new folder is last.
        pressBack()
        waitFor(hasText("Folder with 1 app"))
        assertTrue(top("Agenda") < top("Leitura"))
        compose.onNodeWithContentDescription("Move Leitura up").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { top("Leitura") < top("Agenda") }

        tap("Leitura")
        compose.onNodeWithText("Delete folder").performScrollTo().performClick()
        waitFor(hasText("Delete Leitura?"))
        tap("Cancel")
        waitFor(hasContentDescription("Folder name"))
        compose.onNodeWithText("Delete folder").performScrollTo().performClick()
        tap("Delete folder")
        waitFor(hasText("New folder"))
        compose.onNodeWithText("Leitura").assertDoesNotExist()
        compose.onNodeWithText("Biblioteca").assertExists()
        tap("Done")
        waitFor(hasText("Biblioteca"))
        compose.onNodeWithText("New folder").assertDoesNotExist()
    }

    @Test
    fun choosesTheFavoritesWithTheSamePicker() {
        show()
        organize()
        tap("Choose apps")
        waitFor(hasText("Favorites"))
        inPicker("Agenda").assertIsOn().performClick()
        waitFor(hasText("Agenda") and isOff())
        compose.activityRule.scenario.recreate()
        waitFor(hasText("Biblioteca"))
        inPicker("Biblioteca").assertIsOff().performClick()
        waitFor(hasText("Biblioteca") and isOn())
        pressBack()
        waitFor(hasText("Vazia"))
        compose.onNodeWithText("Agenda").assertDoesNotExist()
        assertTrue(top("Vazia") < top("Biblioteca"))
    }

    private fun file() = File(app.filesDir, "favorites.json").readText()

    private fun undo(text: String, before: String) {
        waitFor(hasText(text))
        assertTrue("Something was saved", file() != before)
        tap("Undo")
        compose.waitUntil("It is back in its place", timeoutMillis = 5_000) {
            compose.waitForIdle()
            file() == before
        }
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    /** With the button of the folder, and by unchecking it in the list of apps. */
    @Test
    fun anAppTakenOutOfAFolderComesBackToItsPlace() {
        show()
        organize()
        // Any change, so that the file is as this version writes it.
        compose.onNodeWithContentDescription("Move Vazia up").performClick()
        waitFor(hasContentDescription("Move Vazia down"))
        compose.waitUntil(timeoutMillis = 5_000) { top("Vazia") < top("Universidade") }
        val before = file()
        tap("Universidade")
        waitFor(hasContentDescription("Remove Calculadora from the folder"))
        compose.onNodeWithContentDescription("Remove Calculadora from the folder").performScrollTo().performClick()
        undo("Removed from the folder", before)

        compose.onNodeWithText("Choose apps").performScrollTo()
        tap("Choose apps")
        inPicker("Calculadora").assertIsOn().performClick()
        undo("Removed from the folder", before)
        inPicker("Calculadora").assertIsOn()
    }

    @Test
    fun anUncheckedFavoriteComesBackToItsPlace() {
        show()
        organize()
        compose.onNodeWithContentDescription("Move Vazia up").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { top("Vazia") < top("Universidade") }
        val before = file()
        tap("Choose apps")
        inPicker("Notas").assertIsOn().performClick()
        undo("Removed from favorites", before)
        inPicker("Notas").assertIsOn()
    }

    @Test
    fun aChoiceThatCannotBeSavedShowsOneLineInThePickerToo() {
        show()
        organize()
        tap("Choose apps")
        waitFor(hasText("Agenda"))
        File(app.filesDir, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }.writeText("")
        inPicker("Agenda").performClick()
        waitFor(hasText("The change could not be saved. Try again."))
        tap("Done")
        waitFor(hasText("New folder"))
        compose.onNodeWithText("The change could not be saved. Try again.").assertExists()
    }

    @Test
    fun editInAnOpenFolderAndTheSettingsOfTheModuleOpenTheScreenOfTheFavorites() {
        show()
        open("Vazia")
        tap("Edit")
        waitFor(hasText("Delete folder"))
        assertTrue(!isFolderOpen())
        tap("Done")

        waitFor(hasText("Vazia"))
        // Free space below the module.
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
        compose.chooseInMenu("Edit page")
        tap("Favorites")
        waitFor(hasText("Organize favorites"))
        compose.onNodeWithText("Organize favorites").performScrollTo().performClick()
        waitFor(hasText("New folder"))
    }

    private fun holdFreeSpace() {
        waitFor(hasText("Vazia"))
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.4f)) }
    }

    /** The menu of the module and its row in edit mode lead to the same screen, and go back to where they were. */
    @Test
    fun theMenuAndTheRowOfTheModuleLeadToOrganizeFavorites() {
        show()
        holdFreeSpace()
        assertEquals(
            listOf("Edit page", "Settings of this module", "Organize favorites", "New folder", "Breu settings"),
            compose.menuItems()
        )
        compose.chooseInMenu("Organize favorites")
        waitFor(hasContentDescription("Move Vazia up"))
        tap("Done")

        holdFreeSpace()
        compose.chooseInMenu("Edit page")
        tap("Organize favorites")
        waitFor(hasContentDescription("Move Vazia up"))
        tap("Done")
        waitFor(isEditorOf("Page 1"))
    }

    /** It starts at the name, and is made once. */
    @Test
    fun newFolderInTheMenuAndInTheRowOfTheModuleStartsAtItsName() {
        show()
        for ((name, isRow) in listOf("Leitura" to false, "Viagem" to true)) {
            holdFreeSpace()
            if (isRow) {
                compose.chooseInMenu("Edit page")
                tap("New folder")
            } else {
                compose.chooseInMenu("New folder")
            }
            nameNewFolder(name)
            compose.activityRule.scenario.recreate()
            waitFor(hasText(name))
            tap("Done")
            waitFor(hasText("Delete folder"))
            tap("Done")
            if (isRow) {
                waitFor(isEditorOf("Page 1"))
                tap("Done")
            }
            waitFor(hasText("Vazia"))
        }
        val names = Regex(""""name":"(\w*)"""").findAll(File(app.filesDir, "favorites.json").readText())
        assertEquals(listOf("Universidade", "Vazia", "Leitura", "Viagem"), names.map { it.groupValues[1] }.toList())
    }

    private fun captureEntries(name: String, theme: ThemeStyle, editPage: String) {
        show(theme = theme)
        holdFreeSpace()
        compose.captureScreen("favorites_menu$name".of(theme))
        compose.onNodeWithText(editPage).performClick()
        compose.waitForIdle()
        compose.captureScreen("edit_page_favorites$name".of(theme))
    }

    @Test
    fun entriesDark() = captureEntries("", ThemeStyle.Dark, "Edit page")

    @Test
    fun entriesLight() = captureEntries("", ThemeStyle.Light, "Edit page")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun entriesWithLargeText() = captureEntries("_large_text_pt", ThemeStyle.Dark, "Editar página")

    @Test
    fun aFolderThatCannotBeSavedShowsOneLine() {
        show()
        organize()
        // A folder in place of the file that is written first. It has something in it, so it cannot be deleted.
        File(app.filesDir, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }.writeText("")
        tap("New folder")
        tap("Done")
        waitFor(hasText("The change could not be saved. Try again."))
        compose.captureScreen("organize_favorites_save_failed_dark")
    }
}
