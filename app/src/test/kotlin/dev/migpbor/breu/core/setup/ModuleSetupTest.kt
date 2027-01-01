package dev.migpbor.breu.core.setup

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.isEditorOpen
import dev.migpbor.breu.runWithMainThread
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The whole way of a setup, from the page or edit mode through the system screens to the saved layout. */
@RunWith(AndroidJUnit4::class)
@Config(application = SetupTestApplication::class, qualifiers = "en-w360dp-h780dp-xhdpi")
class ModuleSetupTest {
    private val app = ApplicationProvider.getApplicationContext<SetupTestApplication>()
    private val file = File(app.filesDir, "layout.json")
    private val fixture = checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()

    /** Before the activity starts, since it reads the layout at once. */
    @get:Rule(order = 0)
    val versionOne =
        object : ExternalResource() {
            override fun before() = file.writeText(fixture)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    private fun instance(id: String) = savedLayout().instances.first { it.id == id }

    private fun change(change: (Layout) -> Layout) {
        runWithMainThread { assertTrue(app.layoutStore.update(change)) }
        compose.waitForIdle()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    /** The cleanup waits for the time to undo, which here passes at once. In real time it takes almost the whole limit. */
    private fun waitForCleanup(isDone: () -> Boolean) = waitUntil("The cleanup ran") {
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        isDone()
    }

    private fun waitForText(text: String) = waitUntil("$text is on screen") {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForEditor(page: String) = waitUntil("The editor of $page") { compose.isEditorOpen(page) }

    private fun tap(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun pressHome() = compose.runOnUiThread {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
    }

    /** Takes the request that Breu made, checks which screen it opened, and answers it. */
    private fun answer(screen: String, uri: String?, afterRecreation: Boolean = false) {
        // After Android rebuilt Breu, the setup goes on only once the layout is read again.
        waitUntil("$screen was opened") { shadowOf(compose.activity).peekNextStartedActivityForResult() != null }
        val request = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(screen, request.intent.action)
        if (afterRecreation) compose.activityRule.scenario.recreate()
        val result = if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        val data = uri?.let { Intent().setData(Uri.parse(it)) }
        compose.runOnUiThread { shadowOf(compose.activity).callOnActivityResult(request.requestCode, result, data) }
        compose.waitForIdle()
    }

    private fun choose(uri: String) {
        tap("Pick")
        answer(SlotModule.PICK, uri)
        answer(SlotModule.CONFIRM, uri)
        tap("Use it")
    }

    private fun edit(page: String) {
        // The free space at the bottom of the page.
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
        compose.chooseInMenu("Edit page")
        waitForEditor(page)
    }

    private fun removeButton(name: String = "Remove Favorite") = compose.onNodeWithContentDescription(name)

    private fun answered(uri: String) = ModuleSettings().with(SlotModule.choice, uri)

    @Test
    fun lineStartsTheSetupAndTheAnswerSurvivesARestart() {
        tap(SlotModule.LINE)
        choose("content://one")
        waitForText("Slot: content://one")

        val expected = Layout.fromJson(fixture).migrated().repaired().fitted(app.modules)
            .configuring("current_book_1") { answered("content://one") }
        assertEquals("Only the answer and the sizes are saved", expected, Layout.fromJson(file.readText()))
        compose.activityRule.scenario.recreate()
        waitForText("Slot: content://one")
        assertEquals(emptyList<String?>(), app.slot.cancelled)
    }

    @Test
    fun setupGoesOnWhenAndroidRebuildsBreuBehindASystemScreen() {
        tap(SlotModule.LINE)
        tap("Pick")
        answer(SlotModule.PICK, "content://one", afterRecreation = true)
        answer(SlotModule.CONFIRM, "content://one", afterRecreation = true)
        tap("Use it")
        waitForText("Slot: content://one")
    }

    @Test
    fun answerBelongsToOneInstance() {
        waitForText(SlotModule.LINE)
        change { it.adding("reading", "current_book").configuring("current_book_1") { answered("content://one") } }
        tap(SlotModule.LINE)
        choose("content://two")
        waitForText("Slot: content://two")
        compose.onNodeWithText("Slot: content://one").assertIsDisplayed()
        assertEquals("content://one", instance("current_book_1").settings[SlotModule.choice])
        assertEquals("content://two", instance("current_book_2").settings[SlotModule.choice])
    }

    /** Each way out, at each step, frees the draft once and leaves the file as it was. */
    @Test
    fun cancellingChangesNothing() {
        waitForText(SlotModule.LINE)
        tap(SlotModule.LINE)
        tap("Cancel")
        waitForText(SlotModule.LINE)

        tap(SlotModule.LINE)
        tap("Pick")
        answer(SlotModule.PICK, null)
        waitForText(SlotModule.LINE)

        tap(SlotModule.LINE)
        tap("Pick")
        answer(SlotModule.PICK, "content://two")
        answer(SlotModule.CONFIRM, null)
        waitForText(SlotModule.LINE)

        for (leave in listOf(::pressBack, ::pressHome)) {
            tap(SlotModule.LINE)
            tap("Pick")
            answer(SlotModule.PICK, "content://three")
            answer(SlotModule.CONFIRM, "content://three")
            leave()
            waitForText(SlotModule.LINE)
        }
        assertEquals(
            listOf(null, null, "content://two", "content://three", "content://three"),
            app.slot.cancelled
        )
        assertEquals(fixture, file.readText())
    }

    @Test
    fun settingsStartTheSetupAgainAndCancellingKeepsTheAnswer() {
        waitForText(SlotModule.LINE)
        change { layout -> layout.configuring("current_book_1") { answered("content://one") } }
        edit("Leitura")
        tap("Favorite")
        compose.onNodeWithText("This module has no settings.").assertDoesNotExist()
        tap("Add to favorites")
        waitForText("Now: content://one")
        pressBack()
        // Back to the settings of the same module.
        waitForText("Move to another page")
        assertEquals("content://one", instance("current_book_1").settings[SlotModule.choice])

        tap("Add to favorites")
        choose("content://two")
        waitForText("Move to another page")
        waitUntil("The answer is saved") {
            instance("current_book_1").settings[SlotModule.choice] == "content://two"
        }

        pressHome()
        waitForText("Slot: content://two")
        edit("Leitura")
        compose.onNodeWithText("Move to another page").assertDoesNotExist()
    }

    @Test
    fun setupStartsRightAfterAddingUnlessASharedAnswerExists() {
        waitForText(SlotModule.LINE)
        edit("Leitura")
        tap("Add module")
        compose.onNodeWithText("Leave it empty to use the automatic name.").performScrollTo().performClick()
        tap("Pick folder")
        answer(SlotModule.PICK, "content://books")
        waitForEditor("Leitura")
        assertEquals("content://books", app.shared.folder)

        tap("Add module")
        compose.onNodeWithText("Leave it empty to use the automatic name.").performScrollTo().performClick()
        waitUntil("The second one is added") { savedLayout().instances.count { it.moduleId == "shared" } == 2 }
        waitForEditor("Leitura")
        compose.onNodeWithText("Pick folder").assertDoesNotExist()
    }

    @Test
    fun sharedAnswerStaysWhenOneOfItsModulesIsRemoved() {
        waitForText(SlotModule.LINE)
        change { it.adding("reading", "shared") }
        tap("No folder yet.")
        tap("Pick folder")
        answer(SlotModule.PICK, "content://books")
        waitForText("Folder: content://books")

        change { it.adding("day", "shared") }
        edit("Leitura")
        removeButton("Remove Pages").performClick()
        waitForCleanup { app.shared.removals == 1 }
        assertEquals("content://books", app.shared.folder)
        assertEquals(listOf("shared_2"), savedLayout().instances.filter { it.moduleId == "shared" }.map { it.id })
    }

    private fun twoSlots() {
        waitForText(SlotModule.LINE)
        change {
            it.adding("day", "current_book")
                .configuring("current_book_1") { answered("content://one") }
                .configuring("current_book_2") { answered("content://two") }
        }
        waitForText("Slot: content://one")
    }

    @Test
    fun removingAModuleCleansUpOnceAndOnlyForIt() {
        twoSlots()
        edit("Leitura")
        removeButton().performClick()
        waitForCleanup { app.slot.removed.isNotEmpty() }
        assertEquals(listOf<String?>("content://one"), app.slot.removed)
        assertEquals("content://two", instance("current_book_2").settings[SlotModule.choice])
        assertNull(savedLayout().instances.find { it.id == "current_book_1" })
    }

    @Test
    fun movingCleansUpNothingAndDeletingThePageCleansUpEachModuleOnce() {
        twoSlots()
        // They would leave no room on the Day page.
        val others = listOf("calendar", "tasks")
        change {
            it.copy(
                pages = it.pages.map { page ->
                    page.copy(
                        modules = page.modules.filterNot {
                            it.moduleId in
                                others
                        }
                    )
                }
            )
        }
        edit("Leitura")
        tap("Favorite")
        tap("Move to another page")
        tap("Day")
        waitUntil("The module moved") { savedLayout().pages.last().modules.any { it.id == "current_book_1" } }
        assertEquals(emptyList<String?>(), app.slot.removed)

        tap("Pages")
        tap("Day")
        tap("Delete page")
        // The question, whose button has the same words.
        tap("Delete page")
        waitUntil("The page is gone") { savedLayout().pages.none { it.id == "day" } }
        waitForCleanup { app.slot.removed.size >= 2 }
        assertEquals(listOf<String?>("content://two", "content://one"), app.slot.removed)
    }

    @Test
    fun answerThatCannotBeSavedKeepsTheSetupOpen() {
        tap(SlotModule.LINE)
        tap("Pick")
        answer(SlotModule.PICK, "content://one")
        answer(SlotModule.CONFIRM, "content://one")
        // DataStore writes to this file first, and cannot while there is a folder in its place.
        val blocked = File(file.path + ".tmp")
        File(blocked, "blocker").apply { parentFile?.mkdirs() }.writeText("")
        tap("Use it")
        waitForText("The change could not be saved. Try again.")
        compose.onNodeWithText("Chosen: content://one").assertIsDisplayed()
        assertEquals(emptyList<String?>(), app.slot.cancelled)

        assertTrue(blocked.deleteRecursively())
        tap("Use it")
        waitForText("Slot: content://one")
    }

    /** The modules in the file are the ones on screen, and only opening it saves nothing. */
    @Test
    fun versionOneLayoutOpensUnchanged() {
        waitForText(SlotModule.LINE)
        assertEquals(fixture, file.readText())
    }
}
