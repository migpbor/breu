package dev.migpbor.breu

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.export.FakeDocuments
import dev.migpbor.breu.data.tasks.Task
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The import from the settings of Breu, with the picker of Android, the question and the way back. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ImportTest {
    @get:Rule(order = 0)
    val folder = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private lateinit var documents: FakeDocuments

    @Before
    fun setUp() {
        documents = FakeDocuments.setUp(folder.root)
    }

    private fun waitForText(text: String) = compose.waitUntil(text, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openRestore() {
        compose.waitUntil("The page", timeoutMillis = 5_000) {
            compose.onAllNodesWithContentDescription("Page 2 of 3").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
        compose.onNodeWithText("Restore").performScrollTo().performClick()
        waitForText("Export")
    }

    private fun tap(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** With this [text], from the picker of Android. */
    private fun choose(text: String) {
        tap("Import")
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, waitForPicker().action)
        val file = documents.create("mine.json")
        File(folder.root, "mine.json").writeText(text)
        answer(file)
    }

    private fun fixture() = checkNotNull(javaClass.getResource("/export/version_1.json")).readText()

    private fun titles() = runWithMainThread { app.tasksSource.all() }
        .let { (it as DataResult.Ok).value.tasks.map { task -> task.title } }

    private fun layout() = runWithMainThread { checkNotNull(app.layoutStore.saved()) }

    private fun waitForPicker(): Intent {
        var intent: Intent? = null
        compose.waitUntil("The picker", timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            intent = shadowOf(compose.activity).peekNextStartedActivityForResult()?.intent
            intent != null
        }
        return checkNotNull(intent)
    }

    private fun answer(file: Uri?) {
        val request = shadowOf(compose.activity).nextStartedActivityForResult
        compose.runOnUiThread {
            shadowOf(compose.activity).receiveResult(
                request.intent,
                if (file == null) Activity.RESULT_CANCELED else Activity.RESULT_OK,
                file?.let { Intent().setData(it) }
            )
        }
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun theFileReplacesEverythingAfterTheQuestionAndCanBeUndone() {
        runWithMainThread { app.tasksSource.add(Task("Buy bread")) }
        openRestore()
        val before = layout()
        choose(fixture())
        waitForText(QUESTION)
        compose.onNodeWithText("2 tasks").assertExists()
        assertEquals("Only asked", listOf("Buy bread"), titles())
        assertEquals(before, layout())
        compose.activityRule.scenario.recreate()
        waitForText(QUESTION)
        pressBack()
        waitForText("Export")
        assertEquals("Back is no", listOf("Buy bread"), titles())

        choose(fixture())
        waitForText(QUESTION)
        tap("Import")
        waitForText(DONE)
        assertEquals(listOf("Pagar a conta", "Ler \"Helena\""), titles())
        assertEquals("persiana", layout().themeId)

        // The way back is still there on another visit, and asks first.
        pressBack()
        tap("Restore")
        compose.onNodeWithText(DONE).assertDoesNotExist()
        tap("Undo the import")
        waitForText("Undo the import?")
        assertEquals("persiana", layout().themeId)
        tap("Undo the import")
        waitForText("What was here before the import is back.")
        assertEquals(listOf("Buy bread"), titles())
        assertEquals(before, layout())
        compose.onNodeWithText("Undo the import").assertDoesNotExist()
    }

    /** What the file has for a widget is a place without one, which asks for it. */
    @Test
    fun aWidgetSlotOfTheFileShowsItsSetupLine() {
        openRestore()
        choose(fixture().replace("persiana", "fresta"))
        tap("Import")
        waitForText(DONE)
        pressBack()
        pressBack()
        waitForText("Tap to choose a widget.")
    }

    @Test
    fun aFileThatCannotBeUsedChangesNothingAndAsksNothing() {
        openRestore()
        val before = layout()
        choose("{")
        waitForText("Nothing changed. This file is damaged or was not made by Breu. Choose another one.")
        choose("""{"version":99}""")
        waitForText("Nothing changed. This file is from a newer version of Breu. Update Breu, and import it again.")
        tap("Import")
        waitForPicker()
        answer(null)
        waitForText("Nothing changed, because no file was chosen.")
        assertEquals(before, layout())
        compose.onNodeWithText("Undo the import").assertDoesNotExist()
    }

    /** The question must not wait for whoever comes back, and nothing must be replaced without it. */
    @Test
    fun leavingWhileTheFileIsReadAsksNothing() {
        openRestore()
        val file = documents.create("mine.json")
        File(folder.root, "mine.json").writeText(fixture())

        /** Whether the question comes. */
        fun asksWhen(leave: () -> Unit): Boolean {
            var opened = 0
            documents.onOpen = {
                opened++
                leave()
            }
            app.importState.onChosen(file)
            runWithMainThread { app.importState.join() }
            compose.waitForIdle()
            assertEquals("It was being read", 1, opened)
            return app.importState.asked != null
        }
        assertEquals("Without leaving", true, asksWhen {})
        app.importState.forget()
        assertEquals("Paused", false, asksWhen { compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED) })
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals("Back", false, asksWhen { compose.activity.onBackPressedDispatcher.onBackPressed() })
    }

    private companion object {
        const val QUESTION = "Import this file?"
        const val DONE = "The file was imported. A module that needs you says so on its page."
    }
}
