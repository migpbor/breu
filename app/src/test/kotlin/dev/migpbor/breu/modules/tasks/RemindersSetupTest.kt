package dev.migpbor.breu.modules.tasks

import android.Manifest
import android.app.Activity
import android.os.Looper
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.setup.QUESTION
import dev.migpbor.breu.core.setup.endQuestion
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.runWithMainThread
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the reminders need from the user, in the whole launcher. Android has allowed nothing yet. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TasksApplication::class, qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class RemindersSetupTest {
    @get:Rule(order = 0)
    val answers = ReminderAnswers(canNotify = false, isOnTime = false)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TasksApplication>()
    private val today = LocalDate.of(2026, 12, 28)
    private val withTime = Task("Pay", date = today.plusDays(2), time = LocalTime.of(10, 0))
    private lateinit var activity: MainActivity

    private fun launch(
        style: ThemeStyle = ThemeStyle.Dark,
        modules: List<ModuleInstance> = listOf(ModuleInstance("tasks_1", "tasks", size = ModuleSize(15))),
        test: ActivityScenario<MainActivity>.() -> Unit
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val layout = Layout(theme = style, pages = listOf(Page("1", modules = modules)))
        File(app.filesDir, "layout.json").writeText(layout.toJson())
        ActivityScenario.launch(MainActivity::class.java).use {
            it.onActivity { opened -> activity = opened }
            it.test()
        }
    }

    private fun save(vararg tasks: Task) = runWithMainThread { tasks.forEach { app.tasksSource.add(it) } }

    private fun tasks() = (runWithMainThread { app.tasksSource.tasks.first() } as? DataResult.Ok)?.value.orEmpty()

    private fun text(@StringRes id: Int) = app.getString(id)

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        condition()
    }

    private fun isThere(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(@StringRes id: Int) = waitFor(text(id)) { isThere(hasText(text(id))) }

    private fun waitForTask(title: String = "Pay") =
        waitFor(title) { isThere(hasContentDescription(title) and isToggleable()) }

    private fun tap(what: SemanticsMatcher) {
        waitFor(what.description) { isThere(what) }
        val node = compose.onNode(what)
        val scrolls = generateSequence(node.fetchSemanticsNode().parent) { it.parent }
            .any { it.config.getOrNull(SemanticsActions.ScrollBy) != null }
        if (scrolls) node.performScrollTo()
        node.performClick()
        compose.waitForIdle()
    }

    private fun tap(@StringRes id: Int) = tap(hasText(text(id)) and hasClickAction())

    /** What the page says about the reminders, if anything. */
    private fun line(): String? = listOf(R.string.reminders_not_shown_tap, R.string.reminders_late_tap).map(::text)
        .singleOrNull { isThere(hasText(it)) }

    private fun assertNoLine() {
        compose.waitForIdle()
        assertEquals(null, line())
    }

    /** Nothing of Android is on top of Breu. */
    private fun assertNothingIsAsked() {
        compose.waitForIdle()
        assertEquals(null, shadowOf(activity).lastRequestedPermission)
        assertEquals(null, shadowOf(activity).peekNextStartedActivityForResult())
    }

    private fun opened(action: String): Int {
        waitFor("$action was opened") { shadowOf(activity).peekNextStartedActivityForResult() != null }
        val request = shadowOf(activity).nextStartedActivityForResult
        assertEquals(action, request.intent.action)
        if (action == Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) {
            assertEquals("package:${app.packageName}", request.intent.dataString)
        }
        return request.requestCode
    }

    private fun answerQuestion(granted: Boolean) {
        val code = opened(QUESTION)
        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(activity).lastRequestedPermission.requestedPermissions.toList()
        )
        answers.allowNotifications(granted)
        compose.runOnUiThread { activity.endQuestion(Manifest.permission.POST_NOTIFICATIONS, code, granted) }
    }

    private fun answerExactAlarms(allowed: Boolean) {
        val code = opened(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        answers.allowExactAlarms(allowed)
        // The screen never says what the user did.
        compose.runOnUiThread { shadowOf(activity).callOnActivityResult(code, Activity.RESULT_CANCELED, null) }
    }

    /** As when the user changes something in the settings of Android and comes back. */
    private fun ActivityScenario<MainActivity>.awayAndBack(change: () -> Unit) {
        moveToState(Lifecycle.State.CREATED)
        change()
        moveToState(Lifecycle.State.RESUMED)
    }

    @Test
    fun allowingBothTakesTheLineAway() {
        save(withTime)
        launch {
            waitForText(R.string.reminders_not_shown_tap)
            assertNothingIsAsked()
            tap(R.string.reminders_not_shown_tap)
            waitForText(R.string.show_reminders)
            tap(R.string.allow)
            answerQuestion(granted = true)
            waitForText(R.string.remind_on_time)
            tap(R.string.allow)
            answerExactAlarms(allowed = true)
            waitForTask()
            waitFor("No line") { line() == null }
        }
    }

    @Test
    fun refusingBothLeavesTheLineAndTheTasksWork() {
        save(withTime)
        launch {
            tap(R.string.reminders_not_shown_tap)
            tap(R.string.allow)
            answerQuestion(granted = false)
            waitForText(R.string.remind_on_time)
            tap(R.string.allow)
            answerExactAlarms(allowed = false)
            waitForText(R.string.reminders_not_shown_tap)

            val field = compose.onNode(hasContentDescription(text(R.string.new_task)) and hasSetTextAction())
            field.performTextInput("Buy bread")
            field.performImeAction()
            waitForTask("Buy bread")
            tap(hasContentDescription("Pay") and isToggleable())
            waitFor("It is finished") { tasks().first().isDone }
            // It is the only one with a time.
            waitFor("No line") { line() == null }
        }
    }

    @Test
    fun notNowGoesOnWithoutAskingAndOnlyTheMissingStepIsThere() {
        save(withTime)
        launch {
            tap(R.string.reminders_not_shown_tap)
            waitForText(R.string.show_reminders)
            tap(R.string.not_now)
            waitForText(R.string.remind_on_time)
            tap(R.string.not_now)
            waitForText(R.string.reminders_not_shown_tap)
            assertNothingIsAsked()

            awayAndBack { answers.allowNotifications(true) }
            waitForText(R.string.reminders_late_tap)
            tap(R.string.reminders_late_tap)
            waitForText(R.string.remind_on_time)
            assertFalse(isThere(hasText(text(R.string.show_reminders))))
            tap(R.string.allow)
            answerExactAlarms(allowed = true)
            waitForTask()
            waitFor("No line") { line() == null }

            awayAndBack { answers.allowExactAlarms(false) }
            waitForText(R.string.reminders_late_tap)
        }
    }

    /** Android has a screen for the alarms, and Breu may be rebuilt behind it. */
    @Test
    fun theSetupGoesOnAfterBreuWasRebuilt() {
        save(withTime)
        launch {
            tap(R.string.reminders_not_shown_tap)
            tap(R.string.not_now)
            tap(R.string.allow)
            val code = opened(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            answers.allowExactAlarms(true)
            recreate()
            onActivity { activity = it }
            compose.runOnUiThread { shadowOf(activity).callOnActivityResult(code, Activity.RESULT_CANCELED, null) }
            waitForText(R.string.reminders_not_shown_tap)
        }
    }

    @Test
    fun onlyATaskWithATimeBringsTheLine() {
        save(Task("Read"), Task("Call", date = today), withTime.copy(title = "Finished", isDone = true))
        launch {
            waitForTask("Read")
            assertNoLine()
            save(withTime)
            waitForText(R.string.reminders_not_shown_tap)
        }
    }

    /** The reminders are of all the tasks, and not only of the ones in the list on the page. */
    @Test
    fun theLineIsThereForATaskOfAnotherList() {
        val other = runWithMainThread {
            app.tasksSource.addList("Home")
            checkNotNull(app.tasksSource.addList("Study"))
        }
        save(withTime.copy(listId = 1), Task("Read", listId = other))
        val settings = ModuleSettings().with(TasksModule.shownList, other.toString())
        launch(modules = listOf(ModuleInstance("tasks_1", "tasks", settings, ModuleSize(15)))) {
            waitForTask("Read")
            waitForText(R.string.reminders_not_shown_tap)
            assertFalse(isThere(hasContentDescription("Pay")))
        }
    }

    /** Also with a task that has a time, which is what needs them. */
    @Test
    fun breuAsksForNothingWhenItStarts() {
        save(withTime)
        File(app.filesDir, "layout.json").delete()
        ActivityScenario.launch(MainActivity::class.java).use { breu ->
            breu.onActivity { activity = it }
            waitFor("The default layout") { isThere(hasContentDescription("Page 2 of 3")) }
            assertNothingIsAsked()
        }
    }

    private fun modulesOnThePages() = runWithMainThread { app.layoutStore.layout.first() }.instances.map { it.moduleId }

    private fun addTheModule() {
        tap(R.string.add_module)
        tap(hasText(text(R.string.tasks_description)))
        waitFor("It is saved") { "tasks" in modulesOnThePages() }
        compose.waitForIdle()
    }

    private fun openMenu() {
        // The free space below the module.
        compose.onRoot().performTouchInput { longClick(bottomCenter.copy(y = height * 0.8f)) }
    }

    private fun addToAnEmptyPage(then: () -> Unit) = launch(modules = emptyList()) {
        waitFor("The page") { isThere(hasText("Nothing here yet", substring = true)) }
        openMenu()
        compose.chooseInMenu(text(R.string.edit_page))
        addTheModule()
        then()
    }

    private fun assertAddingAsksNothing() = addToAnEmptyPage {
        assertTrue(isThere(hasText(text(R.string.add_module))))
        assertFalse(isThere(hasText(text(R.string.allow))))
        assertNothingIsAsked()
    }

    @Test
    fun addingTheModuleStartsTheSetup() = addToAnEmptyPage {
        waitForText(R.string.show_reminders)
        assertNothingIsAsked()
    }

    @Test
    fun addingTheModuleAsksNothingWhenAllIsAllowed() {
        answers.allowNotifications(true)
        answers.allowExactAlarms(true)
        assertAddingAsksNothing()
    }

    private fun assertThePageHasNoLine() {
        save(withTime)
        launch {
            waitForTask()
            assertNoLine()
            assertNothingIsAsked()
        }
    }

    /** Neither permission exists. What Android answers about them there must not matter. */
    @Test
    @Config(sdk = [28])
    fun beforeAndroid12NoLineAppears() = assertThePageHasNoLine()

    @Test
    @Config(sdk = [28])
    fun beforeAndroid12AddingTheModuleAsksNothing() = assertAddingAsksNothing()

    /** Only the exact alarms exist, and Android allows them by itself. */
    @Test
    @Config(sdk = [32])
    fun onAndroid12NoLineAppears() {
        answers.allowExactAlarms(true)
        assertThePageHasNoLine()
    }

    @Test
    @Config(sdk = [32])
    fun onAndroid12AddingTheModuleAsksNothing() {
        answers.allowExactAlarms(true)
        assertAddingAsksNothing()
    }

    /** The user can still take the exact alarms away. */
    @Test
    @Config(sdk = [32])
    fun onAndroid12OnlyTheExactAlarmsAreAskedFor() {
        save(withTime)
        launch {
            tap(R.string.reminders_late_tap)
            waitForText(R.string.remind_on_time)
            tap(R.string.allow)
            answerExactAlarms(allowed = true)
            waitForTask()
            waitFor("No line") { line() == null }
        }
    }

    /** To the editor, and then to the page. */
    private fun ActivityScenario<MainActivity>.backFromTheModule() = repeat(2) {
        onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** The same state and the same setup in the settings of the module and in the ones of Breu. */
    @Test
    fun bothSettingsSayTheStateAndStartTheSetup() {
        launch {
            waitFor("The page") { isThere(hasContentDescription(text(R.string.new_task))) }
            openMenu()
            compose.chooseInMenu(text(R.string.edit_page))
            tap(hasText(text(R.string.tasks)) and hasClickAction())
            waitForText(R.string.reminders_not_shown)
            tap(hasText(text(R.string.task_reminders)) and hasClickAction())
            tap(R.string.allow)
            answerQuestion(granted = true)
            waitForText(R.string.remind_on_time)
            tap(R.string.not_now)
            waitForText(R.string.reminders_late)

            backFromTheModule()
            waitFor("The page") { isThere(hasContentDescription(text(R.string.new_task))) }
            openMenu()
            compose.chooseInMenu(text(R.string.launcher_settings))
            waitForText(R.string.reminders_late)
            tap(hasText(text(R.string.tasks)) and hasClickAction())
            tap(R.string.allow)
            answerExactAlarms(allowed = true)
            waitForText(R.string.reminders_on_time)

            // Started again, it has nothing to ask.
            tap(hasText(text(R.string.tasks)) and hasClickAction())
            waitFor("Nothing to ask") { isThere(hasText(text(R.string.done))) }
            assertFalse(isThere(hasText(text(R.string.allow))))
            tap(R.string.done)
            waitForText(R.string.settings)
        }
    }

    @Test
    fun withoutTheModuleTheSettingsHaveNoEntryForIt() = launch(modules = emptyList()) {
        waitFor("The page") { isThere(hasText("Nothing here yet", substring = true)) }
        openMenu()
        compose.chooseInMenu(text(R.string.launcher_settings))
        waitForText(R.string.appearance)
        assertFalse(isThere(hasText(text(R.string.tasks))))
    }

    /** Each step and each line, on the way through the setup. */
    private fun capture(name: String, style: ThemeStyle) {
        val version = "${name}_${if (style == ThemeStyle.Dark) "dark" else "light"}"
        save(withTime, Task(text(R.string.page_reading)))
        launch(style) {
            waitForText(R.string.reminders_not_shown_tap)
            compose.captureScreen("reminders_not_shown_$version")
            tap(R.string.reminders_not_shown_tap)
            waitForText(R.string.show_reminders)
            compose.captureScreen("reminders_step_notify_$version")
            tap(R.string.allow)
            answerQuestion(granted = true)
            waitForText(R.string.remind_on_time)
            compose.captureScreen("reminders_step_on_time_$version")
            tap(R.string.not_now)
            waitForText(R.string.reminders_late_tap)
            compose.captureScreen("reminders_late_$version")
        }
    }

    @Test fun setupDark() = capture("en", ThemeStyle.Dark)

    @Test fun setupLight() = capture("en", ThemeStyle.Light)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun setupInPortugueseDark() = capture("pt", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun setupInPortugueseLight() = capture("pt", ThemeStyle.Light)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun setupInLargeText() = capture("large_text_pt", ThemeStyle.Dark)

    /** The smallest module still shows a whole task above the line. */
    private fun captureSmallest(style: ThemeStyle) {
        save(withTime)
        val smallest = ModuleInstance("tasks_1", "tasks", size = ModuleSize(9), heightChosen = true)
        launch(style, modules = listOf(smallest)) {
            waitForText(R.string.reminders_not_shown_tap)
            compose.captureScreen("reminders_smallest_${if (style == ThemeStyle.Dark) "dark" else "light"}")
        }
    }

    @Test fun smallestDark() = captureSmallest(ThemeStyle.Dark)

    @Test fun smallestLight() = captureSmallest(ThemeStyle.Light)

    private fun captureSettings(style: ThemeStyle) {
        val version = if (style == ThemeStyle.Dark) "dark" else "light"
        launch(style) {
            waitFor("The page") { isThere(hasContentDescription(text(R.string.new_task))) }
            openMenu()
            compose.chooseInMenu(text(R.string.edit_page))
            tap(hasText(text(R.string.tasks)) and hasClickAction())
            waitForText(R.string.reminders_not_shown)
            compose.captureScreen("reminders_module_settings_$version")
            backFromTheModule()
            waitFor("The page") { isThere(hasContentDescription(text(R.string.new_task))) }
            answers.allowNotifications(true)
            answers.allowExactAlarms(true)
            openMenu()
            compose.chooseInMenu(text(R.string.launcher_settings))
            waitForText(R.string.reminders_on_time)
            compose.captureScreen("reminders_breu_settings_$version")
            tap(hasText(text(R.string.tasks)) and hasClickAction())
            waitFor("Nothing to ask") { isThere(hasText(text(R.string.done))) }
            compose.captureScreen("reminders_nothing_to_ask_$version")
        }
    }

    @Test fun settingsDark() = captureSettings(ThemeStyle.Dark)

    @Test fun settingsLight() = captureSettings(ThemeStyle.Light)
}
