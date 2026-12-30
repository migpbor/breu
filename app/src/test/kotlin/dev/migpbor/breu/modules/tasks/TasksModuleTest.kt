package dev.migpbor.breu.modules.tasks

import android.app.Application
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.provider.Settings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The module on a real page, on top of a real database and of the real clock. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class TasksModuleTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val answers = ReminderAnswers()

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val reminders by lazy {
        val permissions = PermissionSource(app, File(temporary.root, "permissions.json"), UiTestSources.scope())
        ReminderPermissions(app, permissions)
    }
    private val today = LocalDate.of(2026, 12, 28)
    private var now = today.atTime(9, 0)
    private val file by lazy { File(temporary.root, "tasks.db") }
    private val source by lazy { TasksSource(app, file, UiTestSources.scope() + saves) }
    private val saves = HeldDispatcher()
    private lateinit var view: View
    private var pageId by mutableStateOf<String?>(null)
    private var searches = 0

    private fun show(
        theme: String = "dark",
        look: Theme = DefaultTheme,
        rows: Int = 19,
        settings: ModuleSettings = ModuleSettings(),
        layout: Layout = Layout(
            pages = listOf(
                Page("1", modules = listOf(ModuleInstance("tasks_1", "tasks", settings, ModuleSize(rows)))),
                Page("2")
            )
        )
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val clock = ClockSource(app) { now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        val registry = ModuleRegistry(listOf(TasksModule(source, clock, reminders)))
        compose.setContent {
            view = LocalView.current
            BreuTheme(darkTheme = theme == "dark", theme = look, registry = AllClosed.registry) {
                NavigationHost(
                    layout = layout,
                    registry = registry,
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onSearch = { searches++ },
                    onEdit = {},
                    onSetUp = {}
                )
            }
        }
        compose.waitForIdle()
    }

    private fun save(vararg tasks: Task) = runWithMainThread { tasks.forEach { source.add(it) } }

    private fun saved(): List<Task> = (runWithMainThread { source.tasks.first() } as? DataResult.Ok)?.value.orEmpty()

    /** As in the drawing. */
    private fun saveTheDrawing() {
        runWithMainThread {
            for ((name, color) in listOf(
                "Casa" to ListColor.Yellow,
                "Estudo" to ListColor.Green,
                "Viagem" to ListColor.Orange
            )) {
                val id = checkNotNull(source.addList(name))
                assertTrue(source.changeList(id) { it.copy(color = color) })
            }
        }
        save(
            Task("Devolver livro", date = today.minusDays(2), listId = 2),
            Task("Comprar pão", date = today, listId = 1),
            Task("Ligar para a oficina", date = today, listId = 1),
            Task("Pagar a conta", date = today.plusDays(2), time = LocalTime.of(10, 0), listId = 1),
            Task("Fazer a mala", date = today.plusDays(3), listId = 3),
            Task("Trocar a lâmpada", listId = 1),
            Task("Organizar as fotos", listId = 1)
        )
    }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        condition()
    }

    private fun isThere(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitFor(text) { isThere(text) }

    /** The checkbox, which has the title for screen readers. */
    private fun row(title: String) = compose.onNode(hasContentDescription(title) and isToggleable())

    /** The titles from the top down. */
    private fun rows(): List<String> = compose.onAllNodes(isToggleable()).fetchSemanticsNodes()
        .sortedBy { it.positionInRoot.y }
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private val field
        get() = compose.onNode(hasSetTextAction())

    private fun typed() = field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun add(title: String) {
        field.performClick()
        type(title)
    }

    private fun type(title: String) {
        field.performTextInput(title)
        field.performImeAction()
    }

    private fun finish(title: String) {
        row(title).performClick()
        waitFor("$title is finished on screen") {
            compose.onAllNodes(hasContentDescription(title) and isOn()).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(saved().single { it.title == title }.isDone)
    }

    private fun captureTheDrawing(name: String, theme: String, look: Theme = DefaultTheme) {
        saveTheDrawing()
        show(theme, look)
        waitForText("Comprar pão")
        finish("Ligar para a oficina")
        compose.captureScreen("tasks_${name}_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theDrawingDark() = captureTheDrawing("pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theDrawingLight() = captureTheDrawing("pt", "light")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun reticulaDark() = captureTheDrawing("reticula_pt", "dark", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun reticulaLight() = captureTheDrawing("reticula_pt", "light", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun persianaDark() = captureTheDrawing("persiana_pt", "dark", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun persianaLight() = captureTheDrawing("persiana_pt", "light", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextDark() = captureTheDrawing("large_text_pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextLight() = captureTheDrawing("large_text_pt", "light")

    /** Every kind of date in English, and titles that leave the date no room. */
    private fun captureEnglish(theme: String) {
        save(
            Task(LONG, date = today.minusDays(2), time = LocalTime.of(18, 30)),
            Task("Water the plants", date = today, time = LocalTime.of(8, 0)),
            Task("Buy bread", date = today),
            Task("Call the garage", date = today, time = LocalTime.of(15, 0)),
            Task("Pay the rent", date = LocalDate.of(2027, 1, 5)),
            Task(LONG)
        )
        show(theme)
        waitForText("Buy bread")
        compose.captureScreen("tasks_long_titles_$theme")
        // Below a title that leaves it no room, and not cut.
        compose.onNodeWithText("late, December 26, 18:30", useUnmergedTree = true).assertIsDisplayed()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        compose.onAllNodes(isToggleable()).fetchSemanticsNodes().indices.forEach {
            val bounds = compose.onAllNodes(isToggleable())[it].getUnclippedBoundsInRoot()
            assertTrue(bounds.right <= screen.right - 24.dp && bounds.bottom - bounds.top >= 44.dp)
        }
    }

    @Test
    fun longTitlesDark() = captureEnglish("dark")

    @Test
    fun longTitlesLight() = captureEnglish("light")

    private fun captureGray(theme: String) {
        saveTheDrawing()
        show(theme, settings = ModuleSettings().with(TasksModule.listColor, false))
        waitForText("Comprar pão")
        compose.captureScreen("tasks_gray_$theme")
    }

    @Test
    fun grayDark() = captureGray("dark")

    @Test
    fun grayLight() = captureGray("light")

    private fun captureEmpty(theme: String) {
        show(theme)
        waitForText(EMPTY)
        compose.captureScreen("tasks_empty_$theme")
    }

    @Test
    fun emptyDark() = captureEmpty("dark")

    @Test
    fun emptyLight() = captureEmpty("light")

    private fun damage() = file.writeText("This is not a database. ".repeat(400))

    private fun captureUnreadable(theme: String) {
        damage()
        show(theme)
        waitForText(UNREADABLE)
        compose.captureScreen("tasks_error_$theme")
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    private fun captureClosed(name: String, theme: String, summary: String, vararg tasks: Task) {
        if (tasks.isNotEmpty()) save(*tasks)
        show(theme, AllClosed.theme)
        waitForText(summary)
        compose.captureScreen("tasks_closed${name}_$theme")
    }

    private val someForToday = arrayOf(
        Task("Late", date = today.minusDays(1)),
        Task("One", date = today),
        Task("Two", date = today, time = LocalTime.of(8, 0)),
        Task("Finished", isDone = true, date = today),
        Task("Later", date = today.plusDays(1))
    )
    private val noneForToday = arrayOf(Task("One"), Task("Finished", isDone = true), Task("Two"), Task("Three"))

    @Test
    fun closedWithTasksForTodayDark() = captureClosed("_today", "dark", "2 for today", *someForToday)

    @Test
    fun closedWithTasksForTodayLight() = captureClosed("_today", "light", "2 for today", *someForToday)

    @Test
    fun closedWithOpenTasksDark() = captureClosed("_open", "dark", "3 open", *noneForToday)

    @Test
    fun closedWithOpenTasksLight() = captureClosed("_open", "light", "3 open", *noneForToday)

    @Test
    fun closedAndEmptyDark() = captureClosed("_empty", "dark", "None open")

    @Test
    fun closedAndEmptyLight() = captureClosed("_empty", "light", "None open")

    @Test
    fun closedAndUnreadableDark() {
        damage()
        captureClosed("_error", "dark", UNREADABLE)
    }

    @Test
    fun closedAndUnreadableLight() {
        damage()
        captureClosed("_error", "light", UNREADABLE)
    }

    @Test
    fun enterAddsATaskAndTheFieldIsReadyForTheNext() {
        show()
        waitForText(EMPTY)
        add("  Buy bread ")
        waitForText("Buy bread")
        field.assertIsFocused()
        assertEquals("", typed())
        assertTrue(!isThere(EMPTY))
        add("Call the garage")
        waitForText("Call the garage")
        assertEquals(listOf("Buy bread", "Call the garage"), rows())
        assertEquals(listOf(Task("Buy bread", id = 1), Task("Call the garage", id = 2)), saved())
    }

    @Test
    fun enterWithoutATitleOnlyEndsTheTyping() {
        show()
        waitForText(EMPTY)
        add("   ")
        field.assertIsNotFocused()
        assertEquals(emptyList<Task>(), saved())
    }

    @Test
    fun aFinishedTaskStaysUntilThePageIsLeftAndAWrongTapCanBeUndone() {
        save(Task("Buy bread"), Task("Call the garage"), Task("Finished before", isDone = true))
        show()
        waitForText("Buy bread")
        assertEquals(listOf("Buy bread", "Call the garage"), rows())
        finish("Buy bread")
        assertEquals("In the same place", listOf("Buy bread", "Call the garage"), rows())

        row("Buy bread").performClick()
        waitFor("It is open again on screen") {
            compose.onAllNodes(hasContentDescription("Buy bread") and isOff()).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(!saved().first().isDone)

        finish("Buy bread")
        compose.onRoot().performTouchInput { swipeLeft(startX = right - 1f) }
        waitFor("The other page") { pageId == "2" }
        compose.onRoot().performTouchInput { swipeRight() }
        waitFor("Only the open one is left") { pageId == "1" && rows() == listOf("Call the garage") }
        assertEquals(3, saved().size)
    }

    @Test
    fun screenReadersReadTheTitleTheDateAndWhetherItIsDone() {
        save(
            Task("Return the book", date = today.minusDays(2)),
            Task("Pay", date = today.plusDays(3), time = LocalTime.of(10, 0)),
            Task("Fix the lamp")
        )
        show()
        waitForText("Pay")
        val isCheckbox = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        fun texts(title: String) = compose.onNode(hasText(title) and isButton and hasClickAction()).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertEquals(listOf("Return the book", "late, December 26"), texts("Return the book"))
        assertEquals(listOf("Pay", "December 31, 10:00"), texts("Pay"))
        assertEquals(listOf("Fix the lamp"), texts("Fix the lamp"))
        row("Pay").assertIsOff()
        finish("Pay")
        compose.onAllNodes(isCheckbox).fetchSemanticsNodes().let { assertEquals("One checkbox each", 3, it.size) }
    }

    /** With the message of the system, and no timer. */
    @Test
    fun aTaskGetsLateWhileThePageIsOpen() {
        save(Task("Call", date = today, time = LocalTime.of(9, 0)))
        show()
        waitForText("today, 9:00".replace("9:00", "09:00"))
        now = now.plusMinutes(1)
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitForText("late, 09:00")
        now = LocalDateTime.of(2026, 12, 29, 0, 0)
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitForText("late, December 28, 09:00")
    }

    @Test
    fun whatCouldNotBeSavedIsBackInTheField() {
        save(Task("Buy bread"))
        show()
        waitForText("Buy bread")
        runWithMainThread { source.close() }
        add("Call the garage")
        waitForText("The change could not be saved. Try again.")
        assertEquals("Call the garage", typed())
    }

    private fun leaveThePage() {
        compose.onRoot().performTouchInput { swipeLeft(startX = right - 1f) }
        waitFor("The other page") { pageId == "2" }
    }

    private fun comeBack() {
        compose.onRoot().performTouchInput { swipeRight() }
        waitFor("The page") { pageId == "1" }
    }

    private fun pause() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.waitForIdle()
    }

    private fun resume() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    /** Lets the saves go on, and waits for them: the changes line up, so another one ends after all of them. */
    private fun endTheSaves() {
        saves.release()
        runWithMainThread { source.deleteTask(-1) }
        compose.waitForIdle()
    }

    /** The tasks can still be read, as when the page comes back. */
    private fun refuseEverySave() =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { database ->
            for (change in listOf("INSERT", "UPDATE")) {
                database.execSQL(
                    "CREATE TRIGGER no_$change BEFORE $change ON tasks BEGIN SELECT RAISE(ABORT, 'refused'); END"
                )
            }
        }

    private fun aFailedSaveShowsNothingAfter(leave: () -> Unit, back: () -> Unit) {
        save(Task("Buy bread"))
        show()
        waitForText("Buy bread")
        refuseEverySave()
        saves.hold()
        row("Buy bread").performClick()
        add("Call the garage")
        compose.waitForIdle()
        assertTrue("Both wait", saves.isHolding && !isThere(SAVE_FAILED))
        leave()
        endTheSaves()
        back()
        assertTrue(!isThere(SAVE_FAILED))
        assertEquals("", typed())
    }

    @Test
    fun aSaveThatFailsAfterThePageWasLeftShowsNothing() = aFailedSaveShowsNothingAfter(::leaveThePage, ::comeBack)

    @Test
    fun aSaveThatFailsWhileBreuIsPausedShowsNothing() = aFailedSaveShowsNothingAfter(::pause, ::resume)

    private fun aLateSaveDoesNotScrollAfter(leave: () -> Unit, back: () -> Unit) {
        save(*Array(30) { Task("Task $it") })
        show()
        waitForText("Task 0")
        saves.hold()
        add("The newest")
        compose.waitForIdle()
        assertTrue("It waits", saves.isHolding)
        leave()
        endTheSaves()
        back()
        assertEquals("It is saved all the same", "The newest", saved().last().title)
        // It is the last one, so it is on screen once the list was read again.
        val list = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        waitFor("The list has it") {
            compose.onNode(list).fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount == 31
        }
        assertEquals("Task 0", rows().first())
    }

    @Test
    fun aTaskSavedAfterThePageWasLeftDoesNotScrollTheList() = aLateSaveDoesNotScrollAfter(::leaveThePage, ::comeBack)

    @Test
    fun aTaskSavedWhileBreuIsPausedDoesNotScrollTheList() = aLateSaveDoesNotScrollAfter(::pause, ::resume)

    /** The damaged file is kept beside the new one. */
    @Test
    fun addingATaskStartsAgainAfterDamage() {
        damage()
        val damaged = file.readText()
        show()
        waitForText(UNREADABLE)
        add("Buy bread")
        waitForText("Buy bread")
        assertTrue(!isThere(UNREADABLE))
        assertEquals(damaged, File(file.path + ".corrupt").readText())
    }

    private fun openKeyboard(height: Int) {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .build()
            checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
        }
        compose.waitForIdle()
    }

    /** The module has the whole page, so moving all of it above the keyboard would hide the field. */
    @Test
    fun withTheKeyboardOpenTheFieldStaysAndEveryTaskCanBeReached() {
        save(*Array(30) { Task("Task $it") })
        show(rows = PAGE_ROWS)
        waitForText("Task 0")
        val before = field.getUnclippedBoundsInRoot()
        field.performClick()
        openKeyboard(height = 800)
        assertEquals(before, field.getUnclippedBoundsInRoot())

        val keyboard = compose.onRoot().getUnclippedBoundsInRoot().bottom - 400.dp
        // A tap would send the insets of the test window again, without a keyboard.
        type("The newest")
        waitForText("The newest")
        val bottom = row("The newest").getUnclippedBoundsInRoot().bottom
        assertTrue("$bottom is above $keyboard", bottom <= keyboard)
        finish("The newest")
        field.assertIsFocused()

        openKeyboard(height = 0)
        field.assertIsNotFocused()
        assertEquals(before, field.getUnclippedBoundsInRoot())
    }

    @Test
    fun aLongListScrollsAndAShortOneLeavesTheSwipeToThePage() {
        save(Task("Task 0"))
        show()
        waitForText("Task 0")
        val list = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        row("Task 0").performTouchInput { swipeUp(startY = centerY, endY = centerY - 200f) }
        assertEquals("The search opens", 1, searches)

        save(*Array(30) { Task("Task ${it + 1}") })
        waitForText("Task 1")
        row("Task 1").performTouchInput { swipeUp(startY = centerY, endY = centerY - 200f) }
        compose.waitForIdle()
        assertEquals(1, searches)
        assertTrue("It scrolled", "Task 0" !in rows())
        compose.onNode(list).performScrollToNode(hasContentDescription("Task 30"))
        row("Task 30").assertIsDisplayed()
    }

    /** The layout of the first version has the module on its Day page since before the module existed. */
    @Test
    fun theFirstLayoutShowsTheModuleWithoutEditingAnything() {
        val first = checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()
        val clock = ClockSource(app)
        val layout = Layout.fromJson(
            first
        ).repaired().migrated().fitted(ModuleRegistry(listOf(TasksModule(source, clock, reminders))))
        pageId = "day"
        show(layout = layout)
        waitForText(EMPTY)
        compose.onNodeWithText("Tasks").assertIsDisplayed()
        compose.captureScreen("tasks_first_layout_dark")
        add("Buy bread")
        waitForText("Buy bread")
    }

    /** With loose spaces, the page asks how much of its height the module needs. */
    @Test
    fun theLineAboutTheRemindersCountsInTheHeightThatTheModuleNeeds() {
        save(Task("Pay", date = today, time = LocalTime.of(10, 0)))
        val module = TasksModule(source, ClockSource(app), reminders)
        var use by mutableStateOf<HeightUse?>(null)
        compose.setContent { BreuTheme { use = module.heightUse(ModuleSettings()) } }
        fun least() = checkNotNull(use).least(IntSize(640, 1200), DefaultTheme.spacing)
        waitFor("The tasks are read") { use != null }
        val without = least()
        answers.allowNotifications(false)
        pauseAndStop()
        waitFor("The line of 48 dp has its room") { least() == without + 96 }
    }

    /** As when the user goes to the settings of Android and comes back. */
    private fun pauseAndStop() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private companion object {
        const val EMPTY = "Nothing to do. Write a task above."
        const val UNREADABLE = "Tasks not readable. Add one to start again."
        const val SAVE_FAILED = "The change could not be saved. Try again."
        const val LONG = "Ask the neighbor for the ladder before the painter comes, and give back the drill"
    }
}
