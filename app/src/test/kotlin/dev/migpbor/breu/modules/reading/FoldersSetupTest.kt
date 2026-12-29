package dev.migpbor.breu.modules.reading

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutEditor
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.setup.SetupScreen
import dev.migpbor.breu.core.setup.SetupState
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.ui.theme.BreuTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class FoldersSetupTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var setup: SetupState
    private lateinit var registry: ModuleRegistry

    private class ReadingModule(override val id: String, folders: FoldersSource) : BreuModule {
        override val name = R.string.reading_folders
        override val description = R.string.reading_folders
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
        override val permissions = emptySet<String>()
        override val setup = FoldersSetup(folders)

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
    }

    private val instances = listOf("current", "recent").map { ModuleInstance(id = it, moduleId = it) }
    private var layout = Layout(
        pages = listOf(Page("page", modules = instances + ModuleInstance("apps", ModuleIds.APP_LIST)))
    )

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        phone.createKoreader()
        phone.createFile("Books/One.epub")
        phone.createFile("Documents/Livros à toa/Two.epub")
        val context = ApplicationProvider.getApplicationContext<Application>()
        folders = FoldersSource(context, File(temporary.root, "folders.json"), File(STORAGE), UiTestSources.scope())
        registry = ModuleRegistry(instances.map { ReadingModule(it.moduleId, folders) })
        setup = newSetup()
    }

    /** The picker opens, and [pick] answers it. */
    private fun newSetup() = SetupState(registry, UiTestSources.scope(), openScreen = { true }, change = { _, _ -> })

    private fun show(theme: String = "dark", start: () -> Unit = { setup.start(instances.first()) }) {
        start()
        var shown by mutableStateOf(setup)
        restart = {
            val saved = checkNotNull(setup.save())
            setup = newSetup().apply { restore(saved) }
            shown = setup
        }
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark") {
                shown.moduleIn(layout)?.let { SetupScreen(it, shown, saveFailures = 0) }
            }
        }
    }

    private lateinit var restart: () -> Unit

    private fun pick(button: String, folder: Uri?, afterRestart: Boolean = false) {
        tap(button)
        compose.runOnIdle {
            if (afterRestart) restart()
            setup.onScreenClosed(ScreenResult(accepted = folder != null, uri = folder?.toString()))
        }
        compose.waitForIdle()
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    /** The button of the setup, which does not scroll with its content. */
    private fun done() = compose.onNodeWithText(DONE).performClick()

    private fun isOpen() = compose.runOnIdle { setup.moduleIn(layout) != null }

    private fun saved() = runBlocking { folders.chosen.first() }

    private fun chooseBoth(): Folders {
        val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
        pick(KOREADER, chosen.koreader)
        pick(BOOKS, chosen.books.single())
        done()
        assertFalse(isOpen())
        assertEquals(DataResult.Ok(chosen), saved())
        return chosen
    }

    /** From the settings of Breu, when no page has a module that reads the folders. */
    @Test
    fun theFoldersAreTheSameWithoutAModuleOnAPage() {
        layout = Layout(pages = listOf(Page("page")))
        show(start = { setup.startShared("current") })
        val chosen = chooseBoth()
        compose.runOnIdle { setup.startShared("recent") }
        assertTrue(isOpen())
        compose.onNodeWithText("koreader").assertExists()
        assertEquals(DataResult.Ok(chosen), saved())
    }

    private fun capture(theme: String) {
        show(theme)
        compose.captureScreen("folders_empty_$theme")
        pick(KOREADER, phone.pick("Books"))
        compose.onNodeWithText("Books: This is not the KOReader folder.").assertIsDisplayed()
        compose.captureScreen("folders_not_koreader_$theme")
        pick(KOREADER, phone.pick("koreader"))
        pick(BOOKS, phone.pick("Books"))
        pick(BOOKS, phone.pick("Documents/Livros à toa"))
        compose.captureScreen("folders_chosen_$theme")
    }

    @Test
    fun choosingDark() = capture("dark")

    @Test
    fun choosingLight() = capture("light")

    private fun captureProblems(theme: String) {
        val koreader = phone.pick("koreader")
        val gone = phone.pick("Documents/Livros à toa")
        val closed = phone.pick("Books")
        show(theme)
        pick(KOREADER, koreader)
        pick(BOOKS, gone)
        pick(BOOKS, closed)
        done()
        phone.removeAccess(closed)
        File(phone.root, "Documents/Livros à toa").deleteRecursively()

        compose.runOnIdle { setup.start(instances.first()) }
        compose.captureScreen("folders_problems_$theme")
    }

    @Test
    fun problemsDark() = captureProblems("dark")

    @Test
    @Config(qualifiers = "+pt")
    fun wrongFolderInPortuguese() {
        show("light")
        pick("Escolher pasta", phone.pick("koreader"))
        pick("Escolher pasta", phone.pick("Books"))
        compose.captureScreen("folders_not_koreader_portuguese_light")
    }

    @Test
    fun problemsLight() = captureProblems("light")

    @Test
    fun oneChoiceServesEveryReadingModule() {
        val setups = registry.modules.map { checkNotNull(it.setup) }
        assertTrue(runBlocking { setups.all { it.startsWhenAdded() } })

        show()
        chooseBoth()

        assertFalse(runBlocking { setups.any { it.startsWhenAdded() } })
    }

    @Test
    fun bothKindsOfFolderAreNeeded() {
        show()
        assertEquals(DataResult.Missing, saved())
        val koreader = phone.pick("koreader")
        pick(KOREADER, koreader)
        assertEquals(DataResult.Missing, saved())
        val books = phone.pick("Books")
        pick(BOOKS, books)
        assertEquals(DataResult.Ok(Folders(koreader, listOf(books))), saved())
        compose.onNodeWithContentDescription("Remove Books").performClick()
        compose.waitForIdle()
        assertEquals(DataResult.Missing, saved())
        assertEquals(setOf(koreader), phone.kept())
    }

    /** Also when it still needs another folder. */
    @Test
    fun leavingAtAnyMomentKeepsWhatWasChosen() {
        show()
        val koreader = phone.pick("koreader")
        pick(KOREADER, koreader)
        // As Home does.
        compose.runOnIdle { setup.cancel() }
        assertFalse(isOpen())

        compose.runOnIdle { setup.start(instances.last()) }
        compose.onNodeWithText("koreader").assertIsDisplayed()
        val books = phone.pick("Books")
        pick(BOOKS, books)
        compose.runOnIdle { setup.cancel() }
        assertEquals(DataResult.Ok(Folders(koreader, listOf(books))), saved())
        assertEquals(setOf(koreader, books), phone.kept())
    }

    @Test
    fun removingOneModuleKeepsTheFolders() {
        show()
        val chosen = chooseBoth()
        val store = LayoutStore(File(temporary.root, "layout.json"), { ModuleRegistry(emptyList()) })
        val editor = LayoutEditor(store, registry)

        runBlocking {
            assertNotNull(editor.update { layout })
            assertNotNull(
                editor.update { saved ->
                    saved.copy(pages = saved.pages.map { page -> page.copy(modules = page.modules.drop(1)) })
                }
            )
            editor.freeLeftovers()
        }

        assertEquals(DataResult.Ok(chosen), saved())
        assertEquals((chosen.books + chosen.koreader).toSet(), phone.kept())
    }

    @Test
    fun goesOnAfterAndroidRebuildsBreuBehindThePicker() {
        show()
        val koreader = phone.pick("koreader")
        val books = phone.pick("Books")
        pick(KOREADER, koreader)
        pick(BOOKS, books, afterRestart = true)

        assertEquals(DataResult.Ok(Folders(koreader, listOf(books))), saved())
    }

    @Test
    fun leavingThePickerOrAWrongFolderKeepsWhatWasChosen() {
        show()
        pick(KOREADER, phone.pick("koreader"))
        pick(KOREADER, null)
        compose.onNodeWithText("koreader").assertIsDisplayed()
        pick(KOREADER, phone.pick("Books"))
        compose.onNodeWithText("koreader").assertIsDisplayed()
        pick(BOOKS, FakePhone.tree("1234-5678:Books"))
        compose.onNodeWithText("Only the internal storage is supported.").assertIsDisplayed()
        assertTrue(isOpen())
    }

    @Test
    fun leavingKeepsAccessOnlyToTheChosenFolders() {
        show()
        val chosen = chooseBoth()
        compose.runOnIdle { setup.start(instances.last()) }
        val more = phone.pick("Documents/Livros à toa")
        pick(BOOKS, more)
        compose.onNodeWithContentDescription("Remove Books").performClick()
        compose.waitForIdle()
        done()

        assertEquals(DataResult.Ok(chosen.copy(books = listOf(more))), saved())
        assertEquals(setOf(more, chosen.koreader), phone.kept())
    }

    @Test
    fun saysThatTheChoiceCouldNotBeSavedAndStaysOpen() {
        val blocker = File(temporary.root, "folders.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocker.writeText("")
        show()
        pick(KOREADER, phone.pick("koreader"))
        compose.onNodeWithText("The change could not be saved. Try again.").assertIsDisplayed()

        blocker.parentFile?.deleteRecursively()
        val koreader = phone.pick("koreader")
        pick(KOREADER, koreader)
        compose.onNodeWithText("The change could not be saved. Try again.").assertDoesNotExist()
        assertEquals(setOf(koreader), phone.kept())
        done()
        assertFalse(isOpen())
        assertNull(setup.save())
    }

    private companion object {
        const val KOREADER = "Choose folder"
        const val BOOKS = "Add folder"
        const val DONE = "Done"
    }
}
