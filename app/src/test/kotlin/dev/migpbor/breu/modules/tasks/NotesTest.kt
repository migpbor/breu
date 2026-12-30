package dev.migpbor.breu.modules.tasks

import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.withLines
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The notes on their page and in their screen, in the whole launcher. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class NotesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<UiTestApplication>()
    private val source
        get() = app.tasksSource
    private val file
        get() = app.getDatabasePath("tasks.db")

    private fun launch(
        themeId: String = "fresta",
        modules: List<ModuleInstance> = listOf(notesOf(rows = 20)),
        test: ActivityScenario<MainActivity>.() -> Unit
    ) {
        val layout = Layout(theme = ThemeStyle.Dark, themeId = themeId, pages = listOf(Page("1", modules = modules)))
        File(app.filesDir, "layout.json").writeText(layout.toJson())
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun notesOf(rows: Int) = ModuleInstance("notes_1", "notes", size = ModuleSize(rows), heightChosen = true)

    private fun save(vararg notes: Note) = runWithMainThread { notes.forEach { source.add(it) } }

    private fun saved(): List<Note> = (runWithMainThread { source.notes.first() } as? DataResult.Ok)?.value.orEmpty()

    private fun damage() = file.apply { parentFile?.mkdirs() }.writeText("This is not a database. ".repeat(400))

    /** Only inside this process. The notes can still be read. */
    private fun changeDatabase(sql: (change: String) -> String) =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { database ->
            listOf("INSERT", "UPDATE", "DELETE").forEach { database.execSQL(sql(it)) }
        }

    private fun refuseEverySave() = changeDatabase {
        "CREATE TRIGGER no_$it BEFORE $it ON notes BEGIN SELECT RAISE(ABORT, 'refused'); END"
    }

    private fun allowSaves() = changeDatabase { "DROP TRIGGER no_$it" }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        condition()
    }

    private fun isThere(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitFor(text) { isThere(hasText(text)) }

    /** The page can be there before the last save ends. */
    private fun waitForSaved(expected: List<Note>) = waitFor("$expected is saved") { saved() == expected }

    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction() and !hasSetTextAction()
        waitFor(text) { isThere(button) }
        compose.onNode(button).performClick()
        compose.waitForIdle()
    }

    private fun string(id: Int) = app.getString(id)

    private val title
        get() = compose.onNode(hasContentDescription(string(R.string.note_title)) and hasSetTextAction())
    private val text
        get() = compose.onNode(hasContentDescription(string(R.string.note_text)) and hasSetTextAction())

    private fun waitForTheNote() =
        waitFor("The note") { isThere(hasContentDescription(string(R.string.note_text)) and hasSetTextAction()) }

    private fun open(note: String) {
        tap(note)
        waitForTheNote()
    }

    private fun waitForThePage() =
        waitFor("The page") { isThere(hasText(string(R.string.new_note))) && !isThere(hasSetTextAction()) }

    private fun ActivityScenario<MainActivity>.pressBack() {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun ActivityScenario<MainActivity>.pressHome() = onActivity {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, home)
    }

    /** Home closes the screen at once, in the middle of a word. */
    @Test
    fun aNewNoteLeftWithHomeIsCompleteAlsoAfterARestart() {
        val expected = listOf(Note("Trip", "Leave early\nand bring the bo", id = 1))
        launch {
            open("New note")
            title.assertIsFocused()
            title.performTextInput("Trip")
            title.performImeAction()
            text.assertIsFocused()
            text.performTextInput("Leave early\nand bring")
            text.performTextInput(" the bo")
            pressHome()
            waitForThePage()
            waitForText("Trip")
            waitForSaved(expected)
        }
        launch {
            open("Trip")
            title.assertTextContains("Trip")
            text.assertTextContains("Leave early\nand bring the bo")
            assertEquals(expected, saved())
        }
    }

    @Test
    fun aNoteIsChangedInItsPlaceAndKeepsItsChecklist() {
        val checklist = listOf(ChecklistItem("Bag", isDone = true), ChecklistItem("Book"))
        save(Note("Trip", "Early", checklist))
        launch {
            open("Trip")
            text.performTextReplacement("Late")
            waitFor("It is saved while it is written") { saved().single().text == "Late" }
            title.performTextReplacement("Travel\nplan ")
            tap("Back")
            waitForThePage()
            waitForText("Travel plan")
            assertEquals(listOf(Note("Travel plan", "Late", checklist, 1)), saved())
        }
    }

    @Test
    fun anEmptyNewNoteIsNotKept() {
        launch {
            open("New note")
            pressBack()
            waitForThePage()
            open("New note")
            title.performTextInput("Trip")
            waitFor("It is saved") { saved().size == 1 }
            title.performTextClearance()
            tap("Back")
            waitForText("No notes. Write one above.")
            waitForSaved(emptyList())
            open("New note")
            tap("Delete")
            waitForThePage()
        }
    }

    /** It was kept before, and only the question deletes it. */
    @Test
    fun anOldNoteThatWasEmptiedStays() {
        save(Note("Trip"))
        launch {
            open("Trip")
            title.performTextClearance()
            pressBack()
            waitForText("Empty note")
            assertEquals(listOf(Note("", id = 1)), saved())
        }
    }

    @Test
    fun deletingANoteAsksFirst() {
        save(Note("Trip"), Note("Idea"))
        launch {
            open("Trip")
            tap("Delete")
            waitForText("Delete this note?")
            tap("Cancel")
            waitForTheNote()
            tap("Delete")
            pressBack()
            waitForTheNote()
            assertEquals(2, saved().size)
            tap("Delete")
            tap("Delete note")
            waitForThePage()
            waitFor("Only the other one") { !isThere(hasText("Trip")) }
            assertEquals(listOf("Idea"), saved().map { it.title })
        }
    }

    @Test
    fun aNewNoteIsDeletedToo() {
        launch {
            open("New note")
            text.performTextInput("Trip")
            tap("Delete")
            waitForText("Delete this note?")
            waitForSaved(listOf(Note("", "Trip", id = 1)))
            tap("Delete note")
            waitForText("No notes. Write one above.")
            waitForSaved(emptyList())
        }
    }

    @Test
    fun aSaveThatFailsSaysSoAndKeepsTheText() {
        save(Note("Trip"))
        launch {
            refuseEverySave()
            for (note in listOf("Trip", "New note")) {
                open(note)
                text.performTextInput("Leave early")
                waitForText(SAVE_FAILED)
                text.assertTextContains("Leave early")
                tap("Delete")
                tap("Delete note")
                if (note == "New note") {
                    // Nothing of it is saved, so there is nothing that can fail.
                    waitForThePage()
                    continue
                }
                waitForText(SAVE_FAILED)
                assertTrue("The question stays", isThere(hasText("Delete this note?")))
                pressBack()
                waitForTheNote()
                text.assertTextContains("Leave early")
                pressBack()
                waitForThePage()
            }
            assertEquals(listOf(Note("Trip", id = 1)), saved())
        }
    }

    @Test
    fun whatCouldNotBeSavedIsTriedAgainWhenBreuComesBack() {
        save(Note("Trip"))
        launch {
            open("Trip")
            refuseEverySave()
            text.performTextInput("Leave early")
            waitForText(SAVE_FAILED)
            moveToState(Lifecycle.State.CREATED)
            moveToState(Lifecycle.State.RESUMED)
            waitForText(SAVE_FAILED)
            moveToState(Lifecycle.State.CREATED)
            allowSaves()
            moveToState(Lifecycle.State.RESUMED)
            waitFor("It is saved") { saved().single().text == "Leave early" }
            waitFor("Nothing failed") { !isThere(hasText(SAVE_FAILED)) }
        }
    }

    /** The damage is found by the save, and what is on screen may be all that is left of the note. */
    @Test
    fun theTextStaysWhenTheNotesCannotBeReadAnyMore() {
        save(Note("Trip", "Leave"))
        launch {
            open("Trip")
            damage()
            text.performTextReplacement("Leave early")
            waitForText(SAVE_FAILED)
            text.assertTextContains("Leave early")
            pressBack()
            waitForText(UNREADABLE)
            // A new one starts again.
            open("New note")
            title.performTextInput("Trip")
            pressBack()
            waitForText("Trip")
            assertEquals(listOf(Note("Trip", id = 1)), saved())
        }
    }

    @Test
    fun aNewNoteIsStillTheSameAfterAndroidClosesBreu() {
        launch {
            open("New note")
            title.performTextInput("Trip")
            waitFor("It is saved") { saved().size == 1 }
            recreate()
            waitForTheNote()
            title.assertTextContains("Trip")
            text.performTextInput("Leave early")
            pressBack()
            waitForThePage()
            waitForSaved(listOf(Note("Trip", "Leave early", id = 1)))
        }
    }

    @Test
    fun theScreenClosesWhenItsNoteIsGone() {
        save(Note("Trip"), Note("Idea"))
        launch {
            open("Trip")
            runWithMainThread { source.deleteNote(1) }
            waitForThePage()
        }
    }

    private fun isWhole(note: String) = compose.onAllNodes(hasText(note)).fetchSemanticsNodes().any {
        it.boundsInRoot.height == it.size.height.toFloat()
    }

    @Test
    fun thePageHasTheLatestNotesAndTheRestIsOneTapAway() {
        save(*Array(30) { Note("Note $it", "First\nSecond") })
        launch {
            waitForText("Note 29")
            assertTrue("The latest are whole", isWhole("Note 29") && isWhole("Note 28"))
            assertTrue(!isThere(hasText("Note 0")))
            tap("All notes")
            waitFor("Every note") { isThere(hasScrollToNodeAction()) }
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Note 0"))
            open("Note 0")
            tap("Delete")
            tap("Delete note")
            waitFor("The others") { isThere(hasScrollToNodeAction()) && !isThere(hasText("Note 0")) }
            assertEquals(29, saved().size)
            pressBack()
            waitForThePage()
        }
    }

    @Test
    fun aNoteWithoutATitleHasItsFirstLineInItsPlace() {
        save(Note("", "\nLeave early\n\nBring the book\nand water\nand more"))
        launch {
            waitForText("Leave early")
            compose.onNode(hasText("Leave early")).assertTextContains("Bring the book\nand water")
        }
    }

    @Test
    fun aLongPressOnANoteOpensTheMenuOfThePage() {
        save(Note("Trip"))
        launch {
            for (place in listOf("Trip", "New note")) {
                waitForText(place)
                compose.onNode(hasText(place)).performTouchInput { longClick() }
                waitForText("Edit page")
                pressBack()
            }
        }
    }

    /** With loose spaces, the page asks how much of its height the module needs. */
    @Test
    fun aPageKnowsHowMuchTheNotesNeed() {
        save(*Array(5) { Note("Note $it") })
        var use by mutableStateOf<HeightUse?>(null)
        val module = checkNotNull(app.modules.find("notes"))
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContentView(
                    ComposeView(activity).apply {
                        setContent { BreuTheme { use = module.heightUse(ModuleSettings()) } }
                    }
                )
            }
            waitFor("The notes are read") { use != null }
            val theme = DefaultTheme.spacing
            fun least(height: Int, factor: Float = 1f) =
                checkNotNull(use).least(IntSize(640, height), theme.withLines(factor))
            val all = least(2000)
            assertEquals("All five fit", all, least(all))
            assertEquals("One of 48 dp less", all - 96, least(all - 1))
            assertTrue("Looser rows need more", least(2000, factor = 1.5f) > all)
        }
    }

    // Pictures.

    private fun corner() = compose.screenImage().run { getPixel(width - 1, height - 1) }

    /** In dark, and then the same screen in paper. */
    private fun captureBoth(name: String) {
        compose.waitForIdle()
        compose.captureScreen("notes_${name}_dark")
        val dark = corner()
        runWithMainThread { assertTrue(app.layoutStore.update { it.copy(theme = ThemeStyle.Light) }) }
        waitFor("The paper version") { corner() != dark }
        compose.captureScreen("notes_${name}_light")
    }

    private fun capture(
        name: String,
        themeId: String = "fresta",
        rows: Int = 20,
        until: ActivityScenario<MainActivity>.() -> Unit
    ) = launch(themeId, listOf(notesOf(rows))) {
        until()
        captureBoth(name)
    }

    private fun saveAFew() = save(
        Note("Livros para o clube", "Dom Casmurro\nA hora da estrela\nVidas secas"),
        Note("", "Perguntar à síndica sobre a garagem"),
        Note("Receita de pão", LONG_PARAGRAPH),
        Note("Senha do portão da casa da praia que mudou de novo no fim do ano passado")
    )

    private fun captureAFew(name: String, themeId: String = "fresta") {
        saveAFew()
        capture(name, themeId) { waitForText("Receita de pão") }
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun aFewNotes() = captureAFew("few_pt")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun aFewNotesInReticula() = captureAFew("few_reticula_pt", "reticula")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun aFewNotesInPersiana() = captureAFew("few_persiana_pt", "persiana")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun aFewNotesInLargeText() = captureAFew("few_large_text_pt")

    @Test
    fun theSmallestSize() {
        save(Note("Trip", "Leave early\nBring the book"), Note("Idea", "A lamp\nfor the desk"))
        capture("smallest", rows = 10) {
            waitForText("Idea")
            assertTrue("One note is whole", isWhole("Idea"))
        }
    }

    @Test
    fun noNotes() = capture("empty") { waitForText("No notes. Write one above.") }

    @Test
    fun unreadableNotes() {
        damage()
        capture("error") { waitForText(UNREADABLE) }
    }

    /** Below an open module, which closes the notes in Persiana. */
    private fun captureClosedInPersiana(name: String, summary: String) {
        val modules = listOf(ModuleInstance("tasks_1", "tasks", size = ModuleSize(15)), notesOf(rows = 15))
        launch("persiana", modules) {
            waitFor(summary) { isThere(hasText(summary, substring = true)) }
            assertTrue("It is closed", !isThere(hasText("New note")))
            compose.waitForTasks()
            captureBoth("closed_persiana_$name")
        }
    }

    /** Fresta closes no module by itself, so its arrangement is the one that closes all of them. */
    private fun captureClosed(name: String, summary: String) {
        var isDark by mutableStateOf(true)
        val layout = Layout(pages = listOf(Page("1", modules = listOf(notesOf(rows = 15)))))
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val view = ComposeView(activity).apply {
                    setContent {
                        BreuTheme(darkTheme = isDark, theme = AllClosed.theme, registry = AllClosed.registry) {
                            NavigationHost(layout, app.modules, "1", {}, {}, {}, {})
                        }
                    }
                }
                activity.setContentView(view)
            }
            waitFor(summary) { isThere(hasText(summary, substring = true)) }
            assertTrue("It is closed", !isThere(hasText("New note")))
            compose.captureScreen("notes_closed_${name}_dark")
            val dark = corner()
            scenario.onActivity { isDark = false }
            waitFor("The paper version") { corner() != dark }
            compose.captureScreen("notes_closed_${name}_light")
        }
    }

    private fun saveTwo() = save(Note("Trip"), Note("Idea", "A lamp"))

    @Test
    fun closedWithNotes() {
        saveTwo()
        captureClosed("few", "2 notes: Idea")
    }

    @Test
    fun closedWithoutNotes() = captureClosed("empty", "None")

    @Test
    fun closedAndUnreadable() {
        damage()
        captureClosed("error", UNREADABLE)
    }

    @Test
    fun closedWithNotesInPersiana() {
        saveTwo()
        captureClosedInPersiana("few", "2 notes: Idea")
    }

    @Test
    fun closedWithoutNotesInPersiana() = captureClosedInPersiana("empty", "None")

    @Test
    fun closedAndUnreadableInPersiana() {
        damage()
        captureClosedInPersiana("error", UNREADABLE)
    }

    private fun captureTheNote(name: String, themeId: String = "fresta") {
        saveAFew()
        capture("screen_$name", themeId) { open("Livros para o clube") }
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theNote() = captureTheNote("pt")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theNoteInReticula() = captureTheNote("reticula_pt", "reticula")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theNoteInPersiana() = captureTheNote("persiana_pt", "persiana")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theNoteInLargeText() = captureTheNote("large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun aLongNote() {
        save(Note("Receita de pão", List(12) { LONG_PARAGRAPH }.joinToString("\n\n")))
        capture("screen_long_pt") { open("Receita de pão") }
    }

    @Test
    fun aNewNote() = capture("screen_new") { open("New note") }

    @Test
    fun allNotes() {
        save(*Array(30) { Note("Note $it", "First line\nSecond line") })
        capture("screen_all") {
            tap("All notes")
            waitFor("Every note") { isThere(hasScrollToNodeAction()) }
        }
    }

    @Test
    fun theQuestion() {
        save(Note("Trip"))
        capture("screen_delete") {
            open("Trip")
            tap("Delete")
            waitForText("Delete this note?")
        }
    }

    /** The line is in sight wherever the user writes. */
    @Test
    fun aFailedSaveOfALongNote() {
        save(Note("Trip", List(40) { "Line $it" }.joinToString("\n")))
        refuseEverySave()
        capture("screen_save_failed") {
            open("Trip")
            text.performTextInput("Leave early. ")
            waitForText(SAVE_FAILED)
            compose.onNode(hasText(SAVE_FAILED)).assertIsDisplayed()
        }
    }

    private companion object {
        const val SAVE_FAILED = "The change could not be saved. Try again."
        const val UNREADABLE = "Not readable. Write a new one."
        const val LONG_PARAGRAPH = "Misturar a farinha com a água morna e o fermento, deixar descansar por uma hora, " +
            "sovar de novo e só então pôr o sal, porque antes ele atrasa o fermento."
    }
}
