package dev.migpbor.breu.modules.tasks

import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestApplication
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.runWithMainThread
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Its tasks are for a day that never changes. */
class TasksApplication : UiTestApplication() {
    override val modules by lazy {
        val clock = ClockSource(this) {
            TODAY.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        val tasks = TasksModule(tasksSource, clock, ReminderPermissions(this, permissionSource))
        ModuleRegistry(super.modules.modules.map { if (it.id == tasks.id) tasks else it })
    }
}

private val TODAY = LocalDate.of(2026, 12, 28)

/** The screen of the tasks and the choice of the list, in the whole launcher. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TasksApplication::class, qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class TasksScreenTest {
    @get:Rule(order = 0)
    val reminders = ReminderAnswers()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TasksApplication>()
    private val source
        get() = app.tasksSource
    private val home = TaskList("Home", ListColor.Yellow, 1)
    private val study = TaskList("Study", ListColor.Green, 2)

    private fun launch(
        themeId: String = "fresta",
        style: ThemeStyle = ThemeStyle.Dark,
        hours: String = "24",
        modules: List<ModuleInstance> = listOf(ModuleInstance("tasks_1", "tasks", size = ModuleSize(20))),
        test: ActivityScenario<MainActivity>.() -> Unit
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, hours)
        val layout = Layout(theme = style, themeId = themeId, pages = listOf(Page("1", modules = modules)))
        File(app.filesDir, "layout.json").writeText(layout.toJson())
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun save(vararg tasks: Task, lists: List<TaskList> = listOf(home, study)) = runWithMainThread {
        for (list in lists) {
            val id = checkNotNull(source.addList(list.name))
            assertTrue(source.changeList(id) { it.copy(color = list.color) })
        }
        tasks.forEach { source.add(it) }
    }

    private fun tasks(): List<Task> = (runWithMainThread { source.tasks.first() } as? DataResult.Ok)?.value.orEmpty()

    private fun lists(): List<TaskList> =
        (runWithMainThread { source.lists.first() } as? DataResult.Ok)?.value.orEmpty()

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        condition()
    }

    private fun isThere(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitFor(text) { isThere(hasText(text)) }

    /** What a tap on [text] does, scrolled to. */
    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction()
        waitFor(text) { isThere(button) }
        val node = compose.onNode(button)
        if (isInAScroll(text)) node.performScrollTo()
        node.performClick()
        compose.waitForIdle()
    }

    private fun isInAScroll(text: String): Boolean {
        val node = compose.onNode(hasText(text) and hasClickAction()).fetchSemanticsNode()
        return generateSequence(node.parent) { it.parent }
            .any { it.config.getOrNull(SemanticsActions.ScrollBy) != null }
    }

    private fun tapDescription(description: String) {
        val button = hasContentDescription(description) and hasClickAction()
        waitFor(description) { isThere(button) }
        compose.onNode(button).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private val title
        get() = compose.onNode(hasContentDescription("Title") and hasSetTextAction())

    private fun open(task: String) {
        tap(task)
        waitFor("The screen of the task") { isThere(hasContentDescription("Title")) }
    }

    private fun isChosen(label: String) = isThere(
        hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
    )

    private fun waitUntilChosen(label: String) = waitFor("$label is chosen") { isChosen(label) }

    private fun ActivityScenario<MainActivity>.pressBack() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun ActivityScenario<MainActivity>.pressHome() = onActivity {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, home)
    }

    private fun waitForThePage() = waitFor("The page") { isThere(hasContentDescription("New task")) }

    /** The titles on the page, whose modules are one below the other. */
    private fun titles() = compose.onAllNodes(isToggleable()).fetchSemanticsNodes()
        .sortedBy { it.positionInRoot.y }
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    @Test
    fun aTaskGetsATitleADateATimeAndAListAndHasThemAfterARestart() {
        save(Task("Pay"))
        launch {
            open("Pay")
            assertTrue("It has no date", isChosen("No date") && !isThere(hasText("Time")))
            title.performTextReplacement("Pay the rent")
            tap("Today")
            waitUntilChosen("Today")
            tap("Tomorrow")
            waitUntilChosen("Tomorrow")
            tap("Other date")
            waitForText("December 2026")
            tapDescription("Wednesday, December 30, 2026")
            waitUntilChosen("Dec 30")

            tap("Choose time")
            tapDescription("10:00")
            waitForText("Minutes")
            tapDescription("10:15")
            tap("1 min later")
            waitForText("10:16")
            tap("Done")
            waitUntilChosen("10:16")

            tap("Home")
            waitUntilChosen("Home")
            val saved = Task("Pay the rent", date = TODAY.plusDays(2), time = LocalTime.of(10, 16), listId = 1, id = 1)
            assertEquals(listOf(saved), tasks())
            tap("Back")
            waitForText("December 30, 10:16")
        }
        launch {
            waitForText("Pay the rent")
            compose.onNode(hasText("Pay the rent")).assertTextContains("December 30, 10:16")
        }
    }

    @Test
    fun theDateAndTheTimeCanBeTakenAway() {
        save(Task("Pay", date = TODAY, time = LocalTime.of(10, 0), listId = 1))
        launch {
            open("Pay")
            tap("No time")
            waitUntilChosen("No time")
            assertEquals(listOf(Task("Pay", date = TODAY, listId = 1, id = 1)), tasks())
            tap("No list")
            waitUntilChosen("No list")
            runWithMainThread { source.changeTask(1) { it.copy(time = LocalTime.of(10, 0)) } }
            waitUntilChosen("10:00")
            tap("No date")
            waitUntilChosen("No date")
            assertEquals("The time goes with the date", listOf(Task("Pay", id = 1)), tasks())
        }
    }

    @Test
    fun anotherMonthHasItsOwnDays() {
        save(Task("Pay", date = LocalDate.of(2026, 12, 30)))
        launch {
            open("Pay")
            tap("Dec 30")
            compose.onNode(hasContentDescription("Wednesday, December 30, 2026")).assertIsSelected()
            tapDescription("Next month")
            tapDescription("Next month")
            waitForText("February 2027")
            assertTrue(!isThere(hasContentDescription("Monday, March 1, 2027")))
            tapDescription("Previous month")
            tapDescription("Friday, January 1, 2027")
            waitUntilChosen("Jan 1, 2027")
            assertEquals(LocalDate.of(2027, 1, 1), tasks().single().date)
        }
    }

    @Test
    fun theTimeFollowsTheTwelveHourFormat() {
        save(Task("Pay", date = TODAY))
        launch(hours = "12") {
            open("Pay")
            tap("Choose time")
            tap("PM")
            // The space before PM is another one in newer versions of Android.
            waitFor("The hours of the afternoon") { isThere(hasContentDescription("12:00", substring = true)) }
            compose.onAllNodes(hasText("3")).filterToOne(hasClickAction()).performClick()
            waitForText("Minutes")
            assertEquals(LocalTime.of(15, 0), tasks().single().time)
            tap("AM")
            waitFor("The morning") { tasks().single().time == LocalTime.of(3, 0) }
        }
    }

    @Test
    fun anEmptyTitleIsNotSaved() {
        save(Task("Pay"))
        launch {
            open("Pay")
            title.performTextClearance()
            waitForText("Pay")
            pressBack()
            waitForThePage()
            assertEquals("Pay", tasks().single().title)
        }
    }

    /** Home closes the screen at once, also while the keyboard writes. */
    @Test
    fun homeKeepsWhatWasTyped() {
        save(Task("Pay"))
        launch {
            open("Pay")
            title.performTextReplacement("Pay the rent\nat the bank")
            pressHome()
            waitForText("Pay the rent at the bank")
            assertEquals("Pay the rent at the bank", tasks().single().title)
        }
    }

    @Test
    fun deletingATaskAsksFirst() {
        save(Task("Pay"), Task("Read"))
        launch {
            open("Pay")
            tap("Delete")
            waitForText("Delete Pay?")
            assertEquals(2, tasks().size)
            tap("Cancel")
            waitFor("The task again") { isThere(hasContentDescription("Title")) }
            tap("Delete")
            pressBack()
            waitFor("The task again") { isThere(hasContentDescription("Title")) }
            assertEquals(2, tasks().size)
            tap("Delete")
            tap("Delete task")
            waitForThePage()
            waitFor("Only the other one") { titles() == listOf("Read") }
            assertEquals(listOf("Read"), tasks().map { it.title })
        }
    }

    @Test
    fun aListIsMadeForATaskRenamedColoredAndDeletedAndItsTasksStay() {
        save(Task("Pay"), Task("Read"), lists = emptyList())
        launch {
            open("Pay")
            assertTrue("There is none yet", !isThere(hasText("No list")) && !isThere(hasText("Change lists")))
            tap("New list")
            val name = hasContentDescription("Name of the list") and hasSetTextAction()
            compose.onNode(name).performTextInput(" Home ")
            compose.onNode(name).performImeAction()
            waitUntilChosen("Home")
            assertEquals(listOf(TaskList("Home", ListColor.Blue, 1)), lists())
            assertEquals(listOf(1L, null), tasks().map { it.listId })

            tapDescription("Red")
            waitFor("The color") { lists().single().color == ListColor.Red }
            tap("Gray")
            waitFor("Gray") { lists().single().color == ListColor.Gray }

            tap("Change lists")
            tap("Home")
            compose.onNode(name).performTextReplacement("House")
            waitFor("The name") { lists().single().name == "House" }
            compose.onNode(name).performTextClearance()
            compose.waitForIdle()
            assertEquals("House", lists().single().name)

            tap("Delete")
            waitForText("1 task stays, without a list.")
            assertEquals(1, lists().size)
            tap("Delete list")
            waitFor("The lists") { isThere(hasText("New list")) && !isThere(hasText("House")) }
            assertEquals(emptyList<TaskList>(), lists())
            assertEquals(listOf(Task("Pay", id = 1), Task("Read", id = 2)), tasks())
            pressBack()
            waitFor("The task") { isThere(hasContentDescription("Title")) }
        }
    }

    @Test
    fun aNewListIsNotMadeBeforeTheUserIsDone() {
        save(Task("Pay"), lists = emptyList())
        launch {
            open("Pay")
            tap("New list")
            compose.onNode(hasSetTextAction()).performTextInput("Home")
            pressBack()
            waitFor("The task") { isThere(hasContentDescription("Title")) }
            assertEquals(emptyList<TaskList>(), lists())
        }
    }

    /** Only inside this process: every table that a step saves refuses it. */
    private fun refuseEverySave() =
        SQLiteDatabase.openDatabase(app.getDatabasePath("tasks.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            for ((change, table) in listOf("UPDATE" to "tasks", "DELETE" to "tasks", "INSERT" to "lists")) {
                it.execSQL(
                    "CREATE TRIGGER no_${change}_$table BEFORE $change ON $table " +
                        "BEGIN SELECT RAISE(ABORT, 'refused'); END"
                )
            }
        }

    @Test
    fun whatCouldNotBeSavedIsSaidAndANewListKeepsItsName() {
        save(Task("Pay"))
        launch {
            open("Pay")
            refuseEverySave()
            tap("Today")
            waitForText(SAVE_FAILED)
            assertTrue(isChosen("No date"))
            tap("New list")
            compose.onNode(hasSetTextAction()).performTextInput("Garden")
            tap("Done")
            waitFor("The name is there again") {
                isThere(hasText(SAVE_FAILED)) && isThere(hasText("Garden") and hasSetTextAction())
            }
            pressBack()
            tap("Delete")
            tap("Delete task")
            waitForText(SAVE_FAILED)
            assertTrue("The question stays", isThere(hasText("Delete Pay?")))
        }
    }

    @Test
    fun theStepIsThereAgainAfterAndroidClosesBreu() {
        save(Task("Pay"))
        launch {
            open("Pay")
            tap("New list")
            compose.onNode(hasSetTextAction()).performTextInput("Garden")
            recreate()
            waitFor("The name") { isThere(hasText("Garden") and hasSetTextAction()) }
            tap("Back")
            waitFor("The task") { isThere(hasContentDescription("Title")) }
            tap("Back")
            waitForThePage()
        }
    }

    @Test
    fun itClosesWhenItsTaskIsGone() {
        save(Task("Pay"), Task("Read"))
        launch {
            open("Pay")
            tap("Other date")
            runWithMainThread { source.deleteTask(1) }
            waitFor("The page") { titles() == listOf("Read") }
        }
    }

    @Test
    fun finishedTasksAreSeenReopenedAndDeleted() {
        save(
            Task("Open"),
            Task("First", isDone = true, listId = 1),
            Task("Second", isDone = true),
            Task("Third", isDone = true, date = TODAY)
        )
        launch {
            tap("All lists")
            tap("Finished tasks")
            waitFor("The newest first") { titles() == listOf("Third", "Second", "First") }
            compose.onNode(hasContentDescription("Second") and isToggleable()).performClick()
            waitFor("It is open") { !tasks().single { it.title == "Second" }.isDone }
            compose.waitForIdle()
            compose.onNode(hasContentDescription("Second") and isToggleable()).assertIsOff()
            tap("First")
            tap("Delete")
            tap("Delete task")
            waitFor("The others") { titles() == listOf("Third", "Second") }
            pressBack()
            waitForThePage()
            waitFor("The page has it again") { titles() == listOf("Open", "Second") }
            assertEquals(listOf("Open", "Second", "Third"), tasks().map { it.title })
        }
    }

    private fun twoModules() = listOf("1" to "tasks_1", "2" to "tasks_2").map { (list, id) ->
        ModuleInstance(id, "tasks", ModuleSettings().with(TasksModule.shownList, list), ModuleSize(15))
    }

    private val someOfEach = arrayOf(
        Task("Buy bread", listId = 1),
        Task("Read a chapter", date = TODAY, listId = 2),
        Task("Without a list"),
        Task("Fix the lamp", listId = 1)
    )

    @Test
    fun twoModulesOfAPageShowTwoLists() {
        save(*someOfEach)
        launch(modules = twoModules()) {
            waitFor("Each has its own") { titles() == listOf("Buy bread", "Fix the lamp", "Read a chapter") }
            val field = compose.onAllNodes(hasSetTextAction())[1]
            field.performTextInput("Write")
            field.performImeAction()
            waitFor("A new one is in the list of its module") {
                titles() == listOf("Buy bread", "Fix the lamp", "Read a chapter", "Write")
            }
            assertEquals(2L, tasks().last().listId)
        }
    }

    @Test
    fun theListIsChosenOnThePageForOneModuleAndKept() {
        save(*someOfEach)
        val everything = listOf("Read a chapter", "Buy bread", "Without a list", "Fix the lamp")
        val modules = listOf("tasks_1", "tasks_2").map { ModuleInstance(it, "tasks", size = ModuleSize(15)) }
        launch(modules = modules) {
            waitFor("Everything") { titles().size >= everything.size }
            compose.onAllNodes(hasText("All lists") and hasClickAction())[1].performClick()
            waitFor("The panel") { isThere(hasContentDescription("Study, Show")) }
            compose.onNode(hasContentDescription("Study, Show")).performClick()
            waitFor("Only the second one changed") {
                compose.onAllNodes(hasContentDescription("Read a chapter") and isToggleable())
                    .fetchSemanticsNodes().size == 2 && titles().last() == "Read a chapter"
            }
            waitFor("It is saved") {
                Layout.fromJson(File(app.filesDir, "layout.json").readText()).pages.single().modules
                    .map { it.settings[TasksModule.shownList] } == listOf(null, "2")
            }
        }
    }

    @Test
    fun aModuleOfADeletedListShowsEverything() {
        save(*someOfEach)
        runWithMainThread { source.deleteList(1) }
        launch(modules = twoModules().take(1)) {
            waitForText("All lists")
            assertEquals(4, titles().size)
        }
    }

    /** What the launcher says in place of the name of the module, such as in its closed line. */
    @Test
    fun aClosedModuleSaysItsListAndCountsOnlyIt() {
        save(*someOfEach)
        launch(themeId = "persiana", modules = twoModules()) {
            waitForText("Tasks: Study")
            compose.onNode(hasText("Tasks: Study")).assertTextContains("1 for today")
        }
    }

    // Pictures.

    private fun version(style: ThemeStyle) = if (style == ThemeStyle.Dark) "dark" else "light"

    private fun string(id: Int) = app.getString(id)

    private enum class Shot(val text: String) {
        Task("task"),
        Date("date"),
        Time("time"),
        Lists("lists"),
        OneList("list"),
        Panel("panel"),
        Finished("finished"),
        DeleteList("delete_list")
    }

    /** As in docs/design/calendar/task. */
    private fun saveTheDrawing(title: String, lists: List<String>, finished: List<String>) = save(
        Task(title, date = TODAY.plusDays(2), time = LocalTime.of(10, 0), listId = 1),
        *finished.mapIndexed { index, it -> Task(it, isDone = true, date = TODAY.minusDays(index + 1L), listId = 2) }
            .toTypedArray(),
        lists = listOf(TaskList(lists[0], ListColor.Yellow), TaskList(lists[1], ListColor.Green))
    )

    private fun capture(name: String, style: ThemeStyle, shot: Shot, portuguese: Boolean, themeId: String = "fresta") {
        val title = if (portuguese) "Pagar a conta" else "Pay the bill"
        val lists = if (portuguese) listOf("Casa", "Estudo") else listOf("Home", "Study")
        val finished = if (portuguese) listOf("Devolver o livro", "Ler") else listOf("Return the book", "Read")
        saveTheDrawing(title, lists, finished)
        launch(themeId, style) {
            waitForText(title)
            if (shot in listOf(Shot.Panel, Shot.Finished)) {
                tap(string(R.string.all_task_lists))
                waitForText(string(R.string.shown_task_list))
                if (shot == Shot.Finished) {
                    tap(string(R.string.finished_tasks))
                    waitForText(finished.first())
                }
            } else {
                tap(title)
                waitFor("The task") { isThere(hasContentDescription(string(R.string.task_title))) }
                when (shot) {
                    Shot.Date -> tap(
                        TaskDates(app.resources.configuration.locales[0], true).short(TODAY.plusDays(2), TODAY)
                    )

                    Shot.Time -> tap("10:00")

                    Shot.Lists, Shot.OneList, Shot.DeleteList -> tap(string(R.string.change_task_lists))

                    else -> Unit
                }
                if (shot in listOf(Shot.OneList, Shot.DeleteList)) tap(lists[1])
                if (shot == Shot.DeleteList) {
                    tap(string(R.string.delete))
                    waitForText(string(R.string.delete_list))
                }
            }
            compose.waitForIdle()
            compose.captureScreen("tasks_screen_${shot.text}_${name}_${version(style)}")
        }
    }

    private fun english(style: ThemeStyle, shot: Shot) = capture("en", style, shot, portuguese = false)

    private fun portuguese(style: ThemeStyle, shot: Shot, name: String = "pt", themeId: String = "fresta") =
        capture(name, style, shot, portuguese = true, themeId)

    @Test fun taskDark() = english(ThemeStyle.Dark, Shot.Task)

    @Test fun taskLight() = english(ThemeStyle.Light, Shot.Task)

    @Test fun dateDark() = english(ThemeStyle.Dark, Shot.Date)

    @Test fun dateLight() = english(ThemeStyle.Light, Shot.Date)

    @Test fun timeDark() = english(ThemeStyle.Dark, Shot.Time)

    @Test fun timeLight() = english(ThemeStyle.Light, Shot.Time)

    @Test fun listsDark() = english(ThemeStyle.Dark, Shot.Lists)

    @Test fun listsLight() = english(ThemeStyle.Light, Shot.Lists)

    @Test fun oneListDark() = english(ThemeStyle.Dark, Shot.OneList)

    @Test fun oneListLight() = english(ThemeStyle.Light, Shot.OneList)

    @Test fun panelDark() = english(ThemeStyle.Dark, Shot.Panel)

    @Test fun panelLight() = english(ThemeStyle.Light, Shot.Panel)

    @Test fun finishedDark() = english(ThemeStyle.Dark, Shot.Finished)

    @Test fun finishedLight() = english(ThemeStyle.Light, Shot.Finished)

    @Test fun deleteListDark() = english(ThemeStyle.Dark, Shot.DeleteList)

    @Test fun deleteListLight() = english(ThemeStyle.Light, Shot.DeleteList)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskPortugueseDark() = portuguese(ThemeStyle.Dark, Shot.Task)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskPortugueseLight() = portuguese(ThemeStyle.Light, Shot.Task)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun datePortugueseDark() = portuguese(ThemeStyle.Dark, Shot.Date)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun datePortugueseLight() = portuguese(ThemeStyle.Light, Shot.Date)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun timePortugueseDark() = portuguese(ThemeStyle.Dark, Shot.Time)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun timePortugueseLight() = portuguese(ThemeStyle.Light, Shot.Time)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun listsPortugueseDark() = portuguese(ThemeStyle.Dark, Shot.Lists)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun listsPortugueseLight() = portuguese(ThemeStyle.Light, Shot.Lists)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun taskLargeTextDark() = portuguese(ThemeStyle.Dark, Shot.Task, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun taskLargeTextLight() = portuguese(ThemeStyle.Light, Shot.Task, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun dateLargeTextDark() = portuguese(ThemeStyle.Dark, Shot.Date, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun dateLargeTextLight() = portuguese(ThemeStyle.Light, Shot.Date, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun timeLargeTextDark() = portuguese(ThemeStyle.Dark, Shot.Time, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun timeLargeTextLight() = portuguese(ThemeStyle.Light, Shot.Time, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun listsLargeTextDark() = portuguese(ThemeStyle.Dark, Shot.Lists, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun listsLargeTextLight() = portuguese(ThemeStyle.Light, Shot.Lists, "large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskReticulaDark() = portuguese(ThemeStyle.Dark, Shot.Task, "reticula_pt", "reticula")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskReticulaLight() = portuguese(ThemeStyle.Light, Shot.Task, "reticula_pt", "reticula")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun dateReticulaDark() = portuguese(ThemeStyle.Dark, Shot.Date, "reticula_pt", "reticula")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskPersianaDark() = portuguese(ThemeStyle.Dark, Shot.Task, "persiana_pt", "persiana")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun taskPersianaLight() = portuguese(ThemeStyle.Light, Shot.Task, "persiana_pt", "persiana")

    private fun captureUnreadable(style: ThemeStyle) {
        val file = app.getDatabasePath("tasks.db")
        save(Task("Pay"))
        launch(style = style) {
            open("Pay")
            tap("Today")
            waitUntilChosen("Today")
            file.writeText("This is not a database. ".repeat(400))
            // The next change finds it, in the middle of what the user does.
            tap("Tomorrow")
            waitForText("Tasks not readable. Add one to start again.")
            compose.captureScreen("tasks_screen_error_${version(style)}")
            tap("Back")
            waitForThePage()
        }
    }

    @Test fun unreadableDark() = captureUnreadable(ThemeStyle.Dark)

    @Test fun unreadableLight() = captureUnreadable(ThemeStyle.Light)

    private fun captureTwoLists(style: ThemeStyle) {
        save(*someOfEach)
        launch(style = style, modules = twoModules()) {
            waitFor("Each has its own") { titles().size == 3 }
            compose.captureScreen("tasks_two_lists_${version(style)}")
        }
    }

    @Test fun twoListsDark() = captureTwoLists(ThemeStyle.Dark)

    @Test fun twoListsLight() = captureTwoLists(ThemeStyle.Light)

    private companion object {
        const val SAVE_FAILED = "The change could not be saved. Try again."
    }
}
