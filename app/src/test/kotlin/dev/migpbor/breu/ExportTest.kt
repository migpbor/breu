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
import dev.migpbor.breu.data.export.ExportSource
import dev.migpbor.breu.data.export.FakeDocuments
import dev.migpbor.breu.data.tasks.Task
import java.io.File
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The export from the settings of Breu, with the picker of Android and back. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ExportTest {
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

    private fun tapExport() {
        compose.onNodeWithText("Export").performScrollTo().performClick()
        compose.waitForIdle()
    }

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
    fun theFileGoesWhereTheUserChoseAndTheScreenSaysSo() {
        runWithMainThread { app.tasksSource.add(Task("Buy bread")) }
        openRestore()
        compose.onNodeWithText("not encrypted", substring = true).assertExists()
        tapExport()
        val intent = waitForPicker()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertEquals("breu-${LocalDate.now()}.json", intent.getStringExtra(Intent.EXTRA_TITLE))
        // A second tap before the picker covers the screen.
        tapExport()
        answer(documents.create("mine.json"))
        waitForText(SAVED)
        assertNull("Only one picker", shadowOf(compose.activity).nextStartedActivityForResult)

        val file = Json.parseToJsonElement(File(folder.root, "mine.json").readText()).jsonObject
        assertEquals("${ExportSource.VERSION}", file.getValue("version").toString())
        assertTrue("Buy bread" in file.getValue("sections").jsonObject.getValue("tasks").toString())

        compose.activityRule.scenario.recreate()
        waitForText(SAVED)

        // The next visit starts without it.
        pressBack()
        compose.onNodeWithText("Restore").performScrollTo().performClick()
        waitForText("Export")
        compose.onNodeWithText(SAVED).assertDoesNotExist()
    }

    @Test
    fun aCancelledChoiceSavesNothingAndCanBeMadeAgain() {
        openRestore()
        tapExport()
        waitForPicker()
        answer(null)
        waitForText(CANCELLED)
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())

        tapExport()
        waitForPicker()
        answer(documents.create("mine.json"))
        waitForText(SAVED)
    }

    @Test
    fun aFullDiskGivesOneLineAndNoFile() {
        documents.isFull = true
        openRestore()
        tapExport()
        waitForPicker()
        answer(documents.create("mine.json"))
        waitForText("The file could not be saved. Check the free space, or choose another place.")
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())
    }

    @Test
    fun unreadableDataOpensNoPicker() {
        // Nothing has read this one yet, because no page is of the user's own order.
        File(app.filesDir, "library_order.json").writeText("{")
        openRestore()
        tapExport()
        waitForText("Nothing was saved, because this could not be read: library order.")
        assertNull(shadowOf(compose.activity).nextStartedActivityForResult)
    }

    /** The picker must not open over the page or over another app. */
    @Test
    fun leavingDuringTheCheckOpensNoPicker() {
        val task = checkNotNull(runWithMainThread { app.tasksSource.add(Task("Buy bread")) })
        openRestore()

        /** The check reads the tasks after the change before it, which goes on until [leave] is over. */
        fun pickersAfter(leave: () -> Unit): Int {
            var opened = 0
            val started = CountDownLatch(1)
            val hasLeft = CountDownLatch(1)
            val change = CoroutineScope(Dispatchers.Main.immediate).async {
                // In a thread of the database, so the main thread goes on.
                app.tasksSource.changeTask(task) {
                    started.countDown()
                    check(hasLeft.await(30, TimeUnit.SECONDS)) { "The test did not leave" }
                    it
                }
            }
            try {
                compose.waitUntil("The change", timeoutMillis = 5_000) {
                    shadowOf(Looper.getMainLooper()).idle()
                    started.count == 0L
                }
                app.exportState.start { ++opened > 0 }
                leave()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals("The check is not over yet", 0, opened)
            } finally {
                hasLeft.countDown()
            }
            // Every read of the check, and then what it does with them.
            assertTrue(runWithMainThread { change.await() })
            runWithMainThread { app.exportState.join() }
            compose.waitForIdle()
            return opened
        }
        assertEquals("Without leaving", 1, pickersAfter {})
        app.exportState.forget()
        assertEquals("Paused", 0, pickersAfter { compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED) })
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals("Back", 0, pickersAfter(::pressBack))
    }

    private companion object {
        const val SAVED = "The file was saved."
        const val CANCELLED = "Nothing was saved, because no place was chosen."
    }
}
