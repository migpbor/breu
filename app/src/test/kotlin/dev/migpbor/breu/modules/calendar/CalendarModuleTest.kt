package dev.migpbor.breu.modules.calendar

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.core.nav.OpenModules
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.calendar.EventRow
import dev.migpbor.breu.data.calendar.FakeCalendars
import dev.migpbor.breu.data.calendar.allDay
import dev.migpbor.breu.data.calendar.millis
import dev.migpbor.breu.data.calendar.timed
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver

/** The module on a real page as wide as the one of the S25, on top of a made up calendar provider. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class CalendarModuleTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val calendars = FakeCalendars()
    private val originalZone = TimeZone.getDefault()
    private var now = "2026-12-28T08:00-03:00"
    private var pageId by mutableStateOf<String?>(null)
    private val open = OpenModules()
    private val setUp = mutableListOf<String>()
    private val tasksFile by lazy { File(temporary.root, "tasks.db") }
    private val tasks by lazy { TasksSource(app, tasksFile, UiTestSources.scope()) }

    @Before
    fun prepare() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"))
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        calendars.install()
    }

    @After
    fun restore() = TimeZone.setDefault(originalZone)

    private fun registry(): ModuleRegistry {
        val clock = ClockSource(app) { millis(now) }
        val permissions = PermissionSource(app, File(temporary.root, "permissions.json"), UiTestSources.scope())
        return ModuleRegistry(
            listOf(CalendarModule(CalendarSource(app, UiTestSources.dispatcher), tasks, clock, permissions))
        )
    }

    private fun show(
        theme: String = "dark",
        look: Theme = DefaultTheme,
        rows: Int = 21,
        settings: ModuleSettings = ModuleSettings(),
        layout: Layout? = null,
        settingsNow: () -> ModuleSettings = { settings }
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val registry = registry()
        val saved = layout?.repaired()?.migrated()?.fitted(registry)
        compose.setContent {
            val calendar = ModuleInstance("calendar_1", "calendar", settingsNow(), ModuleSize(rows))
            val pages = saved ?: Layout(pages = listOf(Page("1", modules = listOf(calendar)), Page("2")))
            BreuTheme(darkTheme = theme == "dark", theme = look, registry = AllClosed.registry) {
                NavigationHost(
                    layout = pages,
                    registry = registry,
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onSearch = {},
                    onEdit = {},
                    onSetUp = { setUp += it.moduleId },
                    openModules = open
                )
            }
        }
        compose.waitForIdle()
    }

    private val withoutTitles = ModuleSettings().with(CalendarModule.dayTitles, false)

    private val week = ModuleSettings().with(CalendarModule.view, "week")

    private fun showRead(
        theme: String = "dark",
        look: Theme = DefaultTheme,
        rows: Int = 21,
        settings: ModuleSettings = ModuleSettings()
    ) {
        show(theme, look, rows, settings)
        compose.waitForCalendar()
        assertEquals("The view", settings == week, days().size == 7)
    }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        condition()
    }

    private fun isThere(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitFor(text) { isThere(hasText(text)) }

    private val isDay = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and
        SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    /** What screen readers say of each day of the grid, in order. */
    private fun days() = compose.onAllNodes(isDay).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun selected() = compose.onAllNodes(isDay).fetchSemanticsNodes()
        .single { it.config[SemanticsProperties.Selected] }
        .config[SemanticsProperties.ContentDescription].single()

    /** @param date with the day of the week, as "Thursday, December 31, 2026". */
    private fun day(date: String) = compose.onNode(isDay and hasContentDescription(date, substring = true))

    private fun tapDay(date: String) {
        day(date).performClick()
        compose.waitForIdle()
    }

    private fun press(button: String) {
        val it = if (button == TODAY) hasText(button) else hasContentDescription(button)
        compose.onNode(it).performClick()
        compose.waitForIdle()
    }

    /** What the list of the day shows, from the top down: the time and the title of each event. */
    private fun events(): List<String> = compose.onAllNodes(isEvent).fetchSemanticsNodes()
        // The one that did not fit was measured all the same.
        .filter { it.layoutInfo.isPlaced }
        .sortedBy { it.positionInRoot.y }
        .map { node -> node.config[SemanticsProperties.Text].joinToString(" ") { it.text } }

    private fun color(value: Long) = Instances.EVENT_COLOR to value.toInt()

    /** What the list of the day shows, events and tasks, from the top down: the time, and the title. */
    private fun list(): List<String> = compose.onAllNodes(isEvent or isToggleable()).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }
        .sortedBy { it.positionInRoot.y }
        .map { node -> node.config[SemanticsProperties.Text].joinToString(" ") { it.text } }

    private fun save(vararg tasks: Task) = runWithMainThread { tasks.forEach { checkNotNull(this.tasks.add(it)) } }

    private fun savedTasks(): List<Task> =
        (runWithMainThread { tasks.tasks.first() } as? DataResult.Ok)?.value.orEmpty()

    private fun task(title: String, day: Int, time: String? = null, list: Long? = null, isDone: Boolean = false) =
        Task(title, isDone, LocalDate.of(2026, 12, day), time?.let(LocalTime::parse), list)

    /** The same month with its tasks, which are events in [addTheDrawing], and one task without a date. */
    private fun addTheDrawingWithTasks() {
        addTheDrawing()
        calendars.events = calendars.events.filterNot { row ->
            listOf("Estudar", "Entregar", "Trabalho", "Relatório", "Pagar a conta", "Fazer a mala")
                .any { it in row.toString() }
        }
        val (home, study, travel) = listOf(ListColor.Yellow, ListColor.Green, ListColor.Orange).map { color ->
            runWithMainThread {
                checkNotNull(tasks.addList(color.name)).also { id ->
                    assertTrue(tasks.changeList(id) { it.copy(color = color) })
                }
            }
        }
        save(
            task("Estudar", 7, "15:00", study),
            task("Entregar", 11, "15:00", study),
            task("Trabalho", 14, list = study, isDone = true),
            task("Relatório", 16, "15:00", study, isDone = true),
            task("Comprar pão", 28, list = home),
            task("Ligar para a oficina", 28, "17:00", home, isDone = true),
            task("Pagar a conta", 30, list = home),
            task("Fazer a mala", 31, list = travel),
            Task("Organizar as fotos", listId = home)
        )
    }

    /** The month of docs/design/calendar/month-marks. */
    private fun addTheDrawing() {
        fun hour(id: Long, title: String, day: Int, hour: String, color: Long) = timed(
            id,
            title,
            "2026-12-%02dT$hour-03:00".format(day),
            "2026-12-%02dT23:00-03:00".format(day),
            color(color)
        )
        calendars.events = listOf(
            hour(1, "Reunião", 1, "09:00", BLUE),
            hour(2, "Renovar o seguro", 1, "14:00", BLUE),
            allDay(3, "Aniversário Ana", "2026-12-03", "2026-12-03", color(PURPLE)),
            hour(4, "Prova BD", 7, "08:00", RED),
            hour(5, "Prova Redes", 7, "10:00", RED),
            hour(6, "Estudar", 7, "15:00", GREEN),
            hour(7, "Prova Estatística", 9, "08:00", RED),
            hour(8, "Prova MDD", 11, "08:00", RED),
            hour(9, "Entregar", 11, "15:00", GREEN),
            hour(10, "Trabalho", 14, "15:00", GREEN),
            hour(11, "Entrega", 16, "08:00", RED),
            hour(12, "Relatório", 16, "15:00", GREEN),
            hour(13, "Cinema", 18, "20:00", ORANGE),
            hour(14, "Curso", 22, "10:00", GREEN),
            allDay(15, "Natal", "2026-12-25", "2026-12-25", color(PURPLE)),
            hour(16, "Dentista", 28, "09:30", BLUE),
            hour(17, "Jantar com o grupo", 28, "19:00", ORANGE),
            hour(18, "Pagar a conta", 30, "10:00", YELLOW),
            allDay(19, "Aniversário", "2026-12-31", "2026-12-31", color(PURPLE)),
            hour(20, "Fazer a mala", 31, "16:00", ORANGE),
            allDay(21, "Ano-novo", "2027-01-01", "2027-01-01", color(PURPLE))
        )
    }

    /** Every text and every number of a day is whole, and inside the screen. */
    private fun assertNothingIsCut(isWeek: Boolean = false) {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val texts = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }
        assertTrue(texts.isNotEmpty())
        for (node in texts) {
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val layout = results.single()
            val text = layout.layoutInput.text.text
            // The titles inside the days are cut at their edge, because the list has them whole.
            val isTitle = layout.layoutInput.style.fontSize == DefaultTheme.type.dayTitle.size.sp && "+" !in text
            assertTrue("$text is lower than its line", layout.size.height + 1 >= layout.multiParagraph.height)
            assertTrue(
                "$text is cut",
                isTitle || !(layout.didOverflowHeight || (0 until layout.lineCount).any(layout::isLineEllipsized))
            )
            assertTrue(
                "$text is wider than its place",
                isTitle || layout.lineCount > 1 || layout.multiParagraph.maxIntrinsicWidth <= layout.size.width + 1
            )
            assertEquals("$text is cut by its module", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
            // The bounds of a node end at the margins, although the page is only cut at the edges of the screen.
            val right = node.positionInRoot.x + node.size.width
            assertTrue("$text leaves the screen", node.positionInRoot.x >= 0 && right <= screen.right)
        }
        // And no number reaches the next day.
        val numbers = texts.filter { node -> node.config[SemanticsProperties.Text].single().text.toIntOrNull() != null }
            .groupBy { it.positionInRoot.y }.values
        for (week in numbers) {
            assertTrue("A whole week", !isWeek || week.size == 7)
            week.sortedBy { it.positionInRoot.x }.zipWithNext { day, next ->
                assertTrue(day.positionInRoot.x + day.size.width < next.positionInRoot.x)
            }
        }
    }

    /** @param rows by default as tall as the drawing with titles. */
    private fun captureTheDrawing(name: String, theme: String, look: Theme = DefaultTheme, rows: Int = 24) {
        addTheDrawingWithTasks()
        showRead(theme, look, rows)
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_today_$theme")
        tapDay("31 de dezembro")
        waitForText("Aniversário")
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_other_day_$theme")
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
    fun largeTextDark() = captureTheDrawing("large_text_pt", "dark", rows = 21)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextLight() = captureTheDrawing("large_text_pt", "light", rows = 21)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextInReticula() = captureTheDrawing("reticula_large_text_pt", "dark", Reticula, rows = 21)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextInPersiana() = captureTheDrawing("persiana_large_text_pt", "dark", Persiana, rows = 21)

    /** As tall as the default page of the S25 has it. */
    private fun captureTheWeek(name: String, theme: String, look: Theme = DefaultTheme) {
        addTheDrawingWithTasks()
        showRead(theme, look, settings = week)
        assertEquals("One row", 7, days().size)
        assertEquals("No titles", listOf("S", "28"), inside("28 de dezembro"))
        assertEquals(4, list().size)
        assertNothingIsCut(isWeek = true)
        compose.captureScreen("calendar_week_${name}_today_$theme")
        tapDay("31 de dezembro")
        waitForText("Aniversário")
        assertNothingIsCut(isWeek = true)
        compose.captureScreen("calendar_week_${name}_other_day_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekDark() = captureTheWeek("pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekLight() = captureTheWeek("pt", "light")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekInReticulaDark() = captureTheWeek("reticula_pt", "dark", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekInReticulaLight() = captureTheWeek("reticula_pt", "light", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekInPersianaDark() = captureTheWeek("persiana_pt", "dark", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun theWeekInPersianaLight() = captureTheWeek("persiana_pt", "light", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextDark() = captureTheWeek("large_text_pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextLight() = captureTheWeek("large_text_pt", "light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextInReticulaDark() = captureTheWeek("reticula_large_text_pt", "dark", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextInReticulaLight() = captureTheWeek("reticula_large_text_pt", "light", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextInPersianaDark() = captureTheWeek("persiana_large_text_pt", "dark", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theWeekInLargeTextInPersianaLight() = captureTheWeek("persiana_large_text_pt", "light", Persiana)

    /** What keeps the events away is one line, and the days can still be used. */
    private fun captureWeekLine(name: String, theme: String, line: String) {
        show(theme, settings = week)
        waitForText(line)
        assertEquals("The days stay", 7, days().size)
        assertNothingIsCut(isWeek = true)
        compose.captureScreen("calendar_week_${name}_$theme")
        press(NEXT_WEEK)
        waitForText(line)
        compose.onNodeWithText("January 2027").assertIsDisplayed()
    }

    @Test
    fun emptyWeekDark() = captureWeekLine("empty", "dark", NO_EVENTS)

    @Test
    fun emptyWeekLight() = captureWeekLine("empty", "light", NO_EVENTS)

    private fun captureUnreadableWeek(theme: String) {
        calendars.isSilent = true
        captureWeekLine("error", theme, UNREADABLE)
    }

    @Test
    fun unreadableWeekDark() = captureUnreadableWeek("dark")

    @Test
    fun unreadableWeekLight() = captureUnreadableWeek("light")

    /** From Sunday, December 27, to Saturday, January 2. The name above it is the month of the selected day. */
    @Test
    fun aWeekGoesOnIntoAnotherMonthAndYear() {
        addTheDrawing()
        showRead(settings = week)
        assertEquals(7, days().size)
        assertTrue("${days()}", "December 27, 2026" in days().first() && "January 2, 2027" in days().last())
        compose.onNodeWithText("December").assertIsDisplayed()
        val before = days().map { it.replace(", today", "") }

        tapDay("January 1, 2027")
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        compose.onNodeWithText("Friday, 1").assertIsDisplayed()
        assertEquals("The same week", before, days().map { it.replace(", today", "") })
        assertEquals(listOf("all day Ano-novo"), events())
        assertEquals("One query is enough for the week", 1, calendars.queries.size)

        tapDay("December 31, 2026")
        compose.onNodeWithText("December").assertIsDisplayed()
        assertEquals(listOf("all day Aniversário", "16:00 Fazer a mala"), events())
    }

    @Test
    fun theButtonsGoToAnotherWeekAndBackToToday() {
        showRead(settings = week)
        assertTrue("Only weeks", !isThere(hasContentDescription(NEXT)) && !isThere(hasContentDescription(PREVIOUS)))
        press(NEXT_WEEK)
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        assertTrue(selected(), selected().startsWith("Sunday, January 3, 2027"))
        press(PREVIOUS_WEEK)
        compose.onNodeWithText("December").assertIsDisplayed()
        assertTrue("Today in its own week", selected().startsWith("Monday, December 28, 2026, today"))
        repeat(4) { press(PREVIOUS_WEEK) }
        compose.onNodeWithText("November").assertIsDisplayed()
        assertTrue(selected(), selected().startsWith("Sunday, November 29, 2026"))
        assertTrue("${days()}", "December 5, 2026" in days().last())
        press(TODAY)
        assertTrue(selected().startsWith("Monday, December 28, 2026, today"))
        assertTrue(!isThere(hasText(TODAY)))
    }

    @Test
    @Config(qualifiers = "+en-rGB")
    fun aWeekStartsAsInTheCountryOfThePhone() {
        showRead(settings = week)
        assertTrue("${days()}", "28 December 2026" in days().first() && "3 January 2027" in days().last())
        assertEquals("M", inside("28 December 2026").first())
    }

    @Test
    fun theTitlesChangeOnlyTheMonthAndTheWeekHidesTheirSetting() {
        val module = registry().modules.single()
        assertEquals(listOf("view", "day_titles", "item_color"), module.settings.map { it.key })
        assertTrue(module.settings.all { module.hasEffect(it, ModuleSettings()) })
        assertEquals(listOf(CalendarModule.dayTitles), module.settings.filterNot { module.hasEffect(it, week) })

        addTheDrawing()
        var settings by mutableStateOf(week)
        show(settingsNow = { settings })
        compose.waitForCalendar()
        val before = compose.screenImage()
        settings = week.with(CalendarModule.dayTitles, false)
        compose.waitForIdle()
        assertTrue("The week is the same", before.sameAs(compose.screenImage()))
    }

    @Test
    fun anotherViewKeepsTheSelectedDay() {
        addTheDrawing()
        var settings by mutableStateOf(ModuleSettings())
        show(settingsNow = { settings })
        compose.waitForCalendar()
        tapDay("December 18, 2026")
        for ((view, count) in listOf(week to 7, ModuleSettings() to 35)) {
            settings = view
            waitFor("The events of that view") { events() == listOf("20:00 Cinema") }
            assertEquals(count, days().size)
            assertEquals("Friday, December 18, 2026, 1 item", selected())
        }
    }

    private fun captureGray(theme: String) {
        addTheDrawingWithTasks()
        show(theme, settings = ModuleSettings().with(CalendarModule.itemColor, false))
        compose.waitForCalendar()
        compose.captureScreen("calendar_gray_$theme")
        val pixels = compose.screenImage().run {
            IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        }
        assertTrue("Only grays", pixels.distinct().all { (it shr 16 and 0xFF) - (it and 0xFF) in -8..8 })
    }

    @Test
    fun grayDark() = captureGray("dark")

    @Test
    fun grayLight() = captureGray("light")

    /** February, September and August of 2026, in weeks from Sunday. */
    private fun captureMonths(theme: String) {
        now = "2026-02-10T08:00-03:00"
        showRead(theme)
        for ((month, weeks) in listOf("February" to 4, "September" to 5, "August" to 6)) {
            val steps = mapOf("February" to 0, "September" to 7, "August" to -1).getValue(month)
            repeat(steps) { press(NEXT) }
            if (steps < 0) press(PREVIOUS)
            compose.onNodeWithText(month).assertIsDisplayed()
            assertEquals(month, weeks * 7, days().size)
            compose.waitForCalendar()
            assertNothingIsCut()
            compose.captureScreen("calendar_${weeks}_weeks_$theme")
        }
    }

    @Test
    fun monthsOfEverySizeDark() = captureMonths("dark")

    @Test
    fun monthsOfEverySizeLight() = captureMonths("light")

    /** The week starts on another day in the United Kingdom. */
    @Test
    @Config(qualifiers = "+en-rGB")
    fun theWeekStartsAsInTheCountryOfThePhone() {
        now = "2026-02-10T08:00-03:00"
        showRead()
        // From Monday, January 26, to Sunday, March 1.
        assertEquals(35, days().size)
        assertTrue(days().first(), "26 January 2026" in days().first() && "1 March 2026" in days().last())
        compose.captureScreen("calendar_from_monday_dark")
    }

    /** What keeps the events away is one line, and the days can still be used. */
    private fun captureLine(name: String, theme: String, line: String) {
        show(theme)
        waitForText(line)
        assertEquals("The grid stays", 35, days().size)
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_$theme")
        press(NEXT)
        waitForText(line)
        compose.onNodeWithText("January 2027").assertIsDisplayed()
    }

    @Test
    fun emptyDark() = captureLine("empty", "dark", NO_EVENTS)

    @Test
    fun emptyLight() = captureLine("empty", "light", NO_EVENTS)

    private fun captureNotAllowed(theme: String) {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        captureLine("not_allowed", theme, NOT_ALLOWED)
        assertEquals(0, calendars.queries.size)
        compose.onNodeWithText(NOT_ALLOWED).performClick()
        assertEquals(listOf("calendar"), setUp)
    }

    @Test
    fun notAllowedDark() = captureNotAllowed("dark")

    @Test
    fun notAllowedLight() = captureNotAllowed("light")

    /** As on a phone without a calendar app, whose provider has no calendars or is not there. */
    private fun captureNoCalendars(theme: String) {
        calendars.calendars = emptyList()
        captureLine("none", theme, NO_CALENDARS)
    }

    @Test
    fun noCalendarsDark() = captureNoCalendars("dark")

    @Test
    fun noCalendarsLight() = captureNoCalendars("light")

    @Test
    fun aPhoneThatKeepsNoCalendarsShowsTheSameLine() {
        ShadowContentResolver.reset()
        show()
        waitForText(NO_CALENDARS)
    }

    private fun captureUnreadable(theme: String) {
        calendars.isSilent = true
        captureLine("error", theme, UNREADABLE)
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    private fun captureClosed(name: String, theme: String, summary: String) {
        show(theme, AllClosed.theme)
        waitForText(summary)
        compose.captureScreen("calendar_closed_${name}_$theme")
    }

    private fun captureClosedWithEvents(theme: String) {
        addTheDrawing()
        captureClosed("next", theme, "09:30 Dentista")
        now = "2026-12-28T09:31-03:00"
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitForText("19:00 Jantar com o grupo")
        now = "2026-12-28T23:30-03:00"
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitForText("Nothing else today")
    }

    @Test
    fun closedDark() = captureClosedWithEvents("dark")

    @Test
    fun closedLight() = captureClosedWithEvents("light")

    @Test
    fun closedAndEmptyDark() = captureClosed("empty", "dark", "Nothing else today")

    @Test
    fun closedAndEmptyLight() = captureClosed("empty", "light", "Nothing else today")

    @Test
    fun closedAndUnreadableDark() {
        calendars.isSilent = true
        captureClosed("error", "dark", UNREADABLE)
    }

    @Test
    fun closedAndUnreadableLight() {
        calendars.isSilent = true
        captureClosed("error", "light", UNREADABLE)
    }

    @Test
    fun aDayOfTheMonthIsSelectedAndADimmedOneAlsoGoesToItsMonth() {
        addTheDrawing()
        showRead()
        assertTrue(selected(), selected().startsWith("Monday, December 28, 2026, today"))
        compose.onNodeWithText("Today, 28").assertIsDisplayed()
        assertTrue("Nothing to go back to", !isThere(hasText(TODAY)))
        assertEquals(listOf("09:30 Dentista", "19:00 Jantar com o grupo"), events())

        tapDay("December 18, 2026")
        compose.onNodeWithText("Friday, 18").assertIsDisplayed()
        assertEquals(listOf("20:00 Cinema"), events())
        assertEquals("Friday, December 18, 2026, 1 item", selected())

        tapDay("January 1, 2027")
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        compose.onNodeWithText("Friday, 1").assertIsDisplayed()
        waitFor("The events of that month") { events() == listOf("all day Ano-novo") }
        // December 27 is now one of the dimmed ones.
        tapDay("December 28, 2026")
        compose.onNodeWithText("December").assertIsDisplayed()
        compose.onNodeWithText("Today, 28").assertIsDisplayed()
    }

    @Test
    fun theButtonsGoToAnotherMonthAndBackToToday() {
        showRead()
        press(NEXT)
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        assertTrue(selected().startsWith("Friday, January 1, 2027"))
        press(PREVIOUS)
        compose.onNodeWithText("December").assertIsDisplayed()
        assertTrue("Today in its own month", selected().startsWith("Monday, December 28, 2026, today"))
        press(PREVIOUS)
        compose.onNodeWithText("November").assertIsDisplayed()
        assertTrue(selected().startsWith("Sunday, November 1, 2026"))
        press(TODAY)
        compose.onNodeWithText("December").assertIsDisplayed()
        assertTrue(selected().startsWith("Monday, December 28, 2026, today"))
        assertTrue(!isThere(hasText(TODAY)))
    }

    @Test
    fun homeBringsBackTodayAndTheCalendarAppDoesNot() {
        showRead()
        tapDay("December 18, 2026")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertTrue("It stays", selected().startsWith("Friday, December 18"))
        compose.runOnUiThread(open::reset)
        compose.waitForIdle()
        assertTrue(selected().startsWith("Monday, December 28, 2026, today"))
        // Another day can be chosen again.
        tapDay("December 18, 2026")
        assertTrue(selected().startsWith("Friday, December 18"))
    }

    /** With the message of the clock, and no timer. */
    @Test
    fun theDayChangesAtMidnight() = assertDayChangesAtMidnight(ModuleSettings())

    @Test
    fun theDayChangesAtMidnightInAWeek() = assertDayChangesAtMidnight(week)

    private fun assertDayChangesAtMidnight(settings: ModuleSettings) {
        now = "2026-12-31T23:59-03:00"
        addTheDrawing()
        showRead(settings = settings)
        compose.onNodeWithText("Today, 31").assertIsDisplayed()
        now = "2027-01-01T00:00-03:00"
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitForText("Today, 1")
        compose.onNodeWithText("January").assertIsDisplayed()
        assertTrue(selected().startsWith("Friday, January 1, 2027, today"))
        waitFor("The events of the new day") { events() == listOf("all day Ano-novo") }
    }

    @Test
    fun allDayEventsComeFirstAndTheOthersByTime() {
        calendars.events = listOf(
            timed(1, "Late", "2026-12-28T19:00-03:00", "2026-12-28T20:00-03:00"),
            timed(2, null, "2026-12-28T07:05-03:00", "2026-12-28T08:00-03:00"),
            allDay(3, "Holiday", "2026-12-28")
        )
        showRead()
        assertEquals(listOf("all day Holiday", "07:05 No title", "19:00 Late"), events())
    }

    @Test
    fun aTapOpensTheEventInTheCalendarAppAndALongPressTheMenu() {
        addTheDrawing()
        showRead()
        compose.onNodeWithText("Dentista").performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
        assertEquals(null, shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aTapOpensTheEventOrSaysThatItCouldNot() = assertEventOpens(ModuleSettings(), other = "December 18, 2026")

    @Test
    fun aTapOpensTheEventInAWeek() = assertEventOpens(week, other = "December 30, 2026")

    private fun assertEventOpens(settings: ModuleSettings, other: String) {
        addTheDrawing()
        showRead(settings = settings)
        compose.onNodeWithText("Dentista").performClick()
        val intent = shadowOf(app).nextStartedActivity
        assertEquals("content://com.android.calendar/events/16", intent.dataString)
        assertEquals(millis("2026-12-28T09:30-03:00"), intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
        assertTrue(!isThere(hasText(NOT_OPENED)))

        shadowOf(app).checkActivities(true)
        compose.onNodeWithText("Dentista").performClick()
        waitForText(NOT_OPENED)
        tapDay(other)
        assertTrue("It was about the other day", !isThere(hasText(NOT_OPENED)))
    }

    /** Asks for a new event with the button that names [day], and gives when it would start. */
    private fun newEventOn(day: String): Long {
        press("New event on $day")
        val intent = checkNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals("content://com.android.calendar/events", intent.dataString)
        return intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0)
    }

    /** At the time of the tap, also when the clock has not told a new minute yet. */
    @Test
    fun theButtonAsksForANewEventOnTheSelectedDay() = assertNewEvents(ModuleSettings())

    @Test
    fun theButtonAsksForANewEventInAWeek() = assertNewEvents(week)

    private fun assertNewEvents(settings: ModuleSettings) {
        showRead(settings = settings)
        assertEquals(millis("2026-12-28T09:00-03:00"), newEventOn("Monday, December 28, 2026"))
        now = "2026-12-28T14:20-03:00"
        assertEquals(millis("2026-12-28T15:00-03:00"), newEventOn("Monday, December 28, 2026"))
        now = "2026-12-28T23:30-03:00"
        assertEquals(millis("2026-12-29T00:00-03:00"), newEventOn("Monday, December 28, 2026"))
        tapDay("December 31, 2026")
        assertEquals(millis("2026-12-31T09:00-03:00"), newEventOn("Thursday, December 31, 2026"))
        assertTrue(!isThere(hasText(NOT_CREATED)))
        val button = compose.onNodeWithContentDescription("New event on Thursday, December 31, 2026")
        assertEquals(Role.Button, button.fetchSemanticsNode().config[SemanticsProperties.Role])
    }

    @Test
    fun theNewEventIsAtTheTimeOfThePlaceOfThePhone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        now = "2026-12-28T23:30-03:00"
        showRead()
        assertEquals(millis("2026-12-29T12:00+09:00"), newEventOn("Tuesday, December 29, 2026"))
        tapDay("December 28, 2026")
        assertEquals(millis("2026-12-28T09:00+09:00"), newEventOn("Monday, December 28, 2026"))
    }

    @Test
    fun aNewEventIsThereWhenTheUserComesBack() {
        showRead()
        tapDay("December 31, 2026")
        newEventOn("Thursday, December 31, 2026")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        calendars.events = listOf(timed(1, "Party", "2026-12-31T09:00-03:00", "2026-12-31T10:00-03:00"))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("The new event") { events() == listOf("09:00 Party") }
    }

    /** As on a phone without a calendar app. */
    private fun captureNotCreated(theme: String) {
        calendars.calendars = emptyList()
        shadowOf(app).checkActivities(true)
        show(theme)
        waitForText(NO_CALENDARS)
        press("New event on Monday, December 28, 2026")
        waitForText(NOT_CREATED)
        assertEquals(null, shadowOf(app).nextStartedActivity)
        assertNothingIsCut()
        compose.captureScreen("calendar_not_created_$theme")
        tapDay("December 18, 2026")
        assertTrue("It was about the other day", !isThere(hasText(NOT_CREATED)))
    }

    @Test
    fun noAppForNewEventsDark() = captureNotCreated("dark")

    @Test
    fun noAppForNewEventsLight() = captureNotCreated("light")

    /** The longest title has the least room, beside every button. */
    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun theTitleIsWholeBesideItsButtonsInLargeText() {
        now = "2026-12-28T08:00-03:00"
        showRead()
        repeat(2) { press("Próximo mês") }
        compose.onNodeWithText("Fevereiro de 2027").assertIsDisplayed()
        assertNothingIsCut()
        compose.captureScreen("calendar_long_title_large_text_pt_dark")
    }

    /** A day of the grid takes most of the module, so it must not take the menu of the module away. */
    @Test
    fun aLongPressOnADayOpensTheMenu() = assertDayOpensTheMenu(ModuleSettings(), "December 9, 2026")

    @Test
    fun aLongPressOnADayOfAWeekOpensTheMenu() = assertDayOpensTheMenu(week, "December 30, 2026")

    private fun assertDayOpensTheMenu(settings: ModuleSettings, other: String) {
        showRead(settings = settings)
        day(other).performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
        assertTrue(selected().startsWith("Monday, December 28"))
    }

    @Test
    fun aSwipeOnTheMonthChangesThePage() {
        showRead()
        day("December 9, 2026").performTouchInput { swipeLeft(startX = right, endX = right - 500f) }
        waitFor("The other page") { pageId == "2" }
    }

    /** A day on which both have a time and not, and a task that is in no day. */
    private fun addAMixedDay() {
        calendars.events = listOf(
            allDay(1, "Holiday", "2026-12-28"),
            timed(2, "Dentist", "2026-12-28T09:30-03:00", "2026-12-28T10:00-03:00")
        )
        save(task("Pay", 28, "08:00"), task("Bread", 28), Task("Some day"))
    }

    @Test
    fun tasksAreAmongTheEventsAndOneWithoutADateNever() {
        addAMixedDay()
        showRead(rows = 30)
        assertEquals(listOf("all day Holiday", "Bread", "08:00 Pay", "09:30 Dentist"), list())
        assertEquals(listOf("28", "Holiday", "Bread", "+2"), inside("December 28"))
        assertTrue(selected(), selected().endsWith("4 items"))
        assertEquals("On one day only", 41 - 7, days().count { it.endsWith("no items") })
        assertTrue(!isThere(hasText("Some day")))
        assertNothingIsCut()
    }

    /** Without a tasks module on the page. The task stays in its place, so that a wrong tap can be undone. */
    @Test
    fun aTaskIsFinishedAndReopenedInTheList() = assertTaskIsFinishedAndReopened(ModuleSettings())

    @Test
    fun aTaskIsFinishedAndReopenedInTheListOfAWeek() = assertTaskIsFinishedAndReopened(week)

    private fun assertTaskIsFinishedAndReopened(settings: ModuleSettings) {
        addAMixedDay()
        showRead(rows = 30, settings = settings)
        assertEquals(listOf("all day Holiday", "Bread", "08:00 Pay", "09:30 Dentist"), list())
        assertTrue(selected(), selected().endsWith("4 items"))
        val bread = compose.onNode(isToggleable() and hasText("Bread"))
        assertEquals(Role.Checkbox, bread.fetchSemanticsNode().config[SemanticsProperties.Role])
        val before = list()
        bread.performClick()
        waitFor("It is finished") { isThere(isOn() and hasText("Bread")) }
        assertEquals(before, list())
        assertTrue(savedTasks().single { it.title == "Bread" }.isDone)
        assertEquals(1, savedTasks().count { it.isDone })
        bread.performClick()
        waitFor("It is open again") { !isThere(isOn()) }
        assertTrue(savedTasks().none { it.isDone })
        assertEquals(null, shadowOf(app).nextStartedActivity)
        // As the tasks module does.
        val id = savedTasks().single { it.title == "Pay" }.id
        runWithMainThread { assertTrue(tasks.changeTask(id) { it.copy(isDone = true) }) }
        waitFor("What another module changed") { isThere(isOn() and hasText("Pay")) }
        bread.performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
        assertTrue("The long press finished nothing", !savedTasks().single { it.title == "Bread" }.isDone)
    }

    /** The line that asks for the permission is there, and the tasks too, also where the module is low. */
    private fun captureTasksWithoutEvents(theme: String) {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        addAMixedDay()
        showRead(theme, rows = 19)
        assertEquals("Bread", list().first())
        compose.onNodeWithText(NOT_ALLOWED).assertIsDisplayed()
        assertTrue("${inside("December 28")}", "Bread" in inside("December 28"))
        assertNothingIsCut()
        compose.captureScreen("calendar_tasks_not_allowed_$theme")
        compose.onNodeWithText(NOT_ALLOWED).performClick()
        assertEquals(listOf("calendar"), setUp)
    }

    @Test
    @Config(qualifiers = "+w360dp-h716dp")
    fun tasksWithoutThePermissionDark() = captureTasksWithoutEvents("dark")

    @Test
    @Config(qualifiers = "+w360dp-h716dp")
    fun tasksWithoutThePermissionLight() = captureTasksWithoutEvents("light")

    private fun captureUnreadableTasks(theme: String) {
        tasksFile.writeText("This is not a database. ".repeat(100))
        addTheDrawing()
        showRead(theme, rows = 24)
        waitForText(TASKS_UNREADABLE)
        assertEquals(1, compose.onAllNodes(hasText(TASKS_UNREADABLE)).fetchSemanticsNodes().size)
        assertEquals(listOf("09:30 Dentista", "19:00 Jantar com o grupo"), list())
        assertEquals(listOf("28", "Dentista", "Jantar com o grupo"), inside("December 28"))
        assertNothingIsCut()
        compose.captureScreen("calendar_tasks_error_$theme")
        tapDay("December 29, 2026")
        compose.onNodeWithText(TASKS_UNREADABLE).assertIsDisplayed()
        assertTrue("One line only", !isThere(hasText(NO_EVENTS)))
    }

    @Test
    fun unreadableTasksDark() = captureUnreadableTasks("dark")

    @Test
    fun unreadableTasksLight() = captureUnreadableTasks("light")

    @Test
    fun theClosedLineHasTheNextTask() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
        save(task("Pay", 28, "10:00"))
        show(look = AllClosed.theme)
        waitForText("10:00 Pay")
        compose.captureScreen("calendar_closed_task_dark")
        val id = savedTasks().single().id
        runWithMainThread { assertTrue(tasks.changeTask(id) { it.copy(isDone = true) }) }
        waitForText(NOT_ALLOWED)
    }

    /** Whole events only, and the line of the day says how many are not there. */
    @Test
    fun aDayWithTooManyEventsSaysHowMany() {
        calendars.events = (10..21).map {
            timed(it.toLong(), "Event $it", "2026-12-28T$it:00-03:00", "2026-12-28T$it:30-03:00")
        }
        showRead()
        val shown = events().size
        assertTrue("$shown", shown in 3..11)
        assertEquals("10:00 Event 10", events().first())
        compose.onNodeWithContentDescription("${12 - shown} more items").assertIsDisplayed()
        compose.onNodeWithText("+${12 - shown}").assertIsDisplayed()
        assertNothingIsCut()
        compose.captureScreen("calendar_many_events_dark")
    }

    /** On the default page of the S25, where a month of six weeks of the usual height leaves room for one. */
    @Test
    @Config(qualifiers = "+w360dp-h731dp")
    fun theDaysGetLowerBeforeADayLosesItsEvents() {
        now = "2026-08-12T08:00-03:00"
        calendars.events = (10..12).map {
            timed(it.toLong(), "Event $it", "2026-08-12T$it:00-03:00", "2026-08-12T$it:30-03:00")
        }
        showRead(rows = 19, settings = withoutTitles)
        assertEquals(42, days().size)
        assertEquals("As many as the lowest days leave room for", 2, events().size)
        compose.onNodeWithText("+1").assertIsDisplayed()
        val bounds = day("August 12, 2026").getUnclippedBoundsInRoot()
        assertTrue("$bounds", bounds.bottom - bounds.top in 36.dp..45.dp)
        assertNothingIsCut()
        compose.captureScreen("calendar_low_days_dark")
    }

    /** The texts inside [date], from the top down, with its number first. None when it has only marks. */
    private fun inside(date: String): List<String> = compose
        .onAllNodes(
            hasAnyAncestor(isDay and hasContentDescription(date, substring = true)) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true
        )
        .fetchSemanticsNodes()
        .sortedWith(compareBy({ it.positionInRoot.y.toInt() / 16 }, { it.positionInRoot.x }))
        .map { it.config[SemanticsProperties.Text].single().text }

    private fun heightOf(date: String) = day(date).getUnclippedBoundsInRoot().let { it.bottom - it.top }

    /** August of 2026 has six rows, and as many events here as the drawing. */
    private fun addABusyAugust() {
        fun hour(id: Long, title: String, day: Int, hour: String, color: Long) = timed(
            id,
            title,
            "2026-08-%02dT$hour-03:00".format(day),
            "2026-08-%02dT23:00-03:00".format(day),
            color(color)
        )
        now = "2026-08-12T08:00-03:00"
        calendars.events = listOf(
            allDay(1, "Viagem", "2026-07-30", "2026-08-02", color(GREEN)),
            hour(2, "Reunião", 3, "09:00", BLUE),
            hour(3, "Prova BD", 6, "08:00", RED),
            hour(4, "Estudar", 6, "15:00", GREEN),
            hour(5, "Dentista", 12, "09:30", BLUE),
            hour(6, "Entregar", 12, "14:00", YELLOW),
            hour(7, "Jantar com o grupo", 12, "19:00", ORANGE),
            hour(8, "Cinema", 12, "21:00", PURPLE),
            hour(9, "Curso", 15, "10:00", GREEN),
            allDay(10, "Festival", "2026-08-21", "2026-08-24", color(PURPLE)),
            hour(11, "Prova MDD", 22, "08:00", RED),
            hour(12, "Pagar a conta", 22, "10:00", YELLOW),
            hour(13, "Mudança", 31, "09:00", ORANGE),
            allDay(14, "Feriado", "2026-09-05", "2026-09-05", color(PURPLE))
        )
    }

    /** A busy month of six rows, and then the one of the drawing without titles, whose other pictures have them. */
    private fun captureBusyMonths(name: String, theme: String, look: Theme) {
        var settings by mutableStateOf(ModuleSettings())
        addABusyAugust()
        show(theme, look, rows = 26, settingsNow = { settings })
        compose.waitForCalendar()
        assertEquals(42, days().size)
        assertEquals("12", inside("12 de agosto").first())
        assertTrue("${inside("12 de agosto")}", "Dentista" in inside("12 de agosto"))
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_6_weeks_$theme")
        settings = withoutTitles
        compose.waitForIdle()
        assertEquals(listOf("12"), inside("12 de agosto"))
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_marks_6_weeks_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsDark() = captureBusyMonths("pt", "dark", DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsLight() = captureBusyMonths("pt", "light", DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsInReticulaDark() = captureBusyMonths("reticula_pt", "dark", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsInReticulaLight() = captureBusyMonths("reticula_pt", "light", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsInPersianaDark() = captureBusyMonths("persiana_pt", "dark", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun sixRowsInPersianaLight() = captureBusyMonths("persiana_pt", "light", Persiana)

    private fun captureMarks(name: String, theme: String, look: Theme) {
        addTheDrawingWithTasks()
        showRead(theme, look, settings = withoutTitles)
        assertEquals(listOf("28"), inside("28 de dezembro"))
        assertNothingIsCut()
        compose.captureScreen("calendar_${name}_marks_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksDark() = captureMarks("pt", "dark", DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksLight() = captureMarks("pt", "light", DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksInReticulaDark() = captureMarks("reticula_pt", "dark", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksInReticulaLight() = captureMarks("reticula_pt", "light", Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksInPersianaDark() = captureMarks("persiana_pt", "dark", Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun marksInPersianaLight() = captureMarks("persiana_pt", "light", Persiana)

    /** All-day events first and then by time, two at most, and an event of several days on each of them. */
    @Test
    fun theTitlesAreInTheOrderOfTheListAndOnEachDayOfTheEvent() {
        calendars.events = listOf(
            timed(1, "Late", "2026-12-16T19:00-03:00", "2026-12-16T20:00-03:00"),
            timed(2, null, "2026-12-16T07:05-03:00", "2026-12-16T08:00-03:00"),
            allDay(3, "Trip", "2026-12-15", "2026-12-17"),
            timed(4, "Night", "2026-12-21T22:00-03:00", "2026-12-23T01:00-03:00")
        ) + (10..21).map {
            timed(it.toLong(), "Event $it", "2026-12-09T$it:00-03:00", "2026-12-09T$it:30-03:00")
        }
        showRead(rows = 24)
        assertEquals(listOf("14"), inside("December 14"))
        assertEquals(listOf("15", "Trip"), inside("December 15"))
        assertEquals(listOf("16", "Trip", "No title", "+1"), inside("December 16"))
        assertEquals(listOf("17", "Trip"), inside("December 17"))
        for (day in 21..23) assertEquals(listOf("$day", "Night"), inside("December $day"))
        assertEquals(listOf("9", "Event 10", "Event 11", "+10"), inside("December 9,"))
        assertEquals("Wednesday, December 9, 2026, 12 items", days().single { "December 9," in it })
    }

    /** On the default page of the S25, the titles take less room, so that the list still has an event. */
    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun theTitlesGetLowerOnTheDefaultPage() {
        addTheDrawing()
        showRead(rows = 19)
        assertEquals(listOf("7", "+1", "Prova BD", "Prova Redes"), inside(", 7 de dezembro"))
        assertTrue("${heightOf(", 7 de dezembro")}", heightOf(", 7 de dezembro") in 47.dp..60.dp)
        assertTrue("${events()}", events().isNotEmpty())
        assertNothingIsCut()
        compose.captureScreen("calendar_low_titles_dark")
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun aMonthOfSixRowsStillHasTitlesOnTheDefaultPage() {
        addABusyAugust()
        showRead(rows = 19)
        assertEquals(listOf("12", "+3", "Dentista"), inside("12 de agosto"))
        assertTrue("${events()}", events().isNotEmpty())
        assertNothingIsCut()
        compose.captureScreen("calendar_lowest_titles_dark")
    }

    @Test
    fun theSettingSurvivesARestart() {
        addTheDrawing()
        val file = File(temporary.root, "layout.json")
        val calendar = ModuleInstance("calendar_1", "calendar", size = ModuleSize(21))
        fun <T> withStore(block: suspend (LayoutStore) -> T): T {
            val job = Job()
            val store = LayoutStore(file, { registry() }, CoroutineScope(Dispatchers.IO + job))
            return runWithMainThread { block(store).also { job.cancelAndJoin() } }
        }
        withStore { store ->
            store.update { Layout(pages = listOf(Page("1", modules = listOf(calendar)))) }
            store.update { layout ->
                val page = layout.pages.single()
                layout.copy(pages = listOf(page.copy(modules = page.modules.map { it.copy(settings = withoutTitles) })))
            }
        }
        val saved = withStore { it.layout.first() }
        assertEquals(withoutTitles, saved.pages.single().modules.single().settings)
        show(layout = saved)
        compose.waitForCalendar()
        assertEquals(listOf("28"), inside("December 28"))
    }

    /** Of two calendars, one shows a week. */
    @Test
    fun theViewSurvivesARestartAndIsOnlyOfItsModule() {
        val file = File(temporary.root, "layout.json")
        val calendars = List(2) { ModuleInstance("calendar_${it + 1}", "calendar", size = ModuleSize(18)) }
        fun <T> withStore(block: suspend (LayoutStore) -> T): T {
            val job = Job()
            val store = LayoutStore(file, { registry() }, CoroutineScope(Dispatchers.IO + job))
            return runWithMainThread { block(store).also { job.cancelAndJoin() } }
        }
        withStore { store ->
            store.update { Layout(pages = calendars.mapIndexed { i, it -> Page("${i + 1}", modules = listOf(it)) }) }
            store.update { layout ->
                val (first, second) = layout.pages
                val inWeeks = first.modules.map { it.copy(settings = it.settings.with(CalendarModule.view, "week")) }
                layout.copy(pages = listOf(first.copy(modules = inWeeks), second))
            }
        }
        val saved = withStore { it.layout.first() }
        assertEquals(listOf(week, ModuleSettings()), saved.pages.map { it.modules.single().settings })
        pageId = "1"
        show(layout = saved)
        compose.waitForCalendar()
        assertTrue(isThere(hasContentDescription(NEXT_WEEK)))
        pageId = "2"
        compose.waitForIdle()
        compose.waitForCalendar()
        compose.onNodeWithContentDescription(NEXT).assertIsDisplayed()
    }

    /** The setting stays on, also where there is as much height as a page has. */
    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextShowsTheMarksInPlaceOfTheTitles() {
        addTheDrawing()
        showRead(rows = 30)
        assertEquals(listOf("28"), inside("28 de dezembro"))
        assertNothingIsCut()
    }

    /** The usual steps of the text size up to where a title still has room for a few letters. */
    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 1.3f)
    fun theTitlesStayInTextThatIsALittleLarger() {
        addTheDrawing()
        showRead(rows = 30)
        assertEquals(listOf("7", "Prova BD", "Prova Redes", "+1"), inside(", 7 de dezembro"))
        assertNothingIsCut()
        compose.captureScreen("calendar_larger_text_pt_dark")
    }

    private fun assertMonthIs(look: Theme, left: Dp, right: Dp) {
        showRead(look = look)
        val bounds = days().map { day(it).getUnclippedBoundsInRoot() }
        assertEquals("From $left", left.value, bounds.minOf { it.left }.value, 1f)
        assertEquals("To $right", right.value, bounds.maxOf { it.right }.value, 1f)
        assertTrue("At least as in the drawing", bounds.all { it.bottom - it.top >= 44.dp })
        // And a finger reaches the part in the margin.
        day("December 5, 2026").performTouchInput {
            down(
                centerRight.copy(
                    x =
                        right.value * 2 - bounds[6].left.value * 2 - 4
                )
            )
            up()
        }
        compose.waitForIdle()
        assertTrue(selected().startsWith("Saturday, December 5"))
    }

    @Test
    fun theMonthGoesIntoTheMarginsAsInTheDrawingOfFresta() = assertMonthIs(DefaultTheme, 56.dp, 352.dp)

    @Test
    fun theMonthGoesIntoTheMarginsAsInTheDrawingOfPersiana() = assertMonthIs(Persiana, 20.dp, 338.dp)

    private fun assertWeekIs(look: Theme, left: Dp, right: Dp) {
        showRead(look = look, settings = week)
        val bounds = days().map { day(it).getUnclippedBoundsInRoot() }
        assertEquals("From $left", left.value, bounds.first().left.value, 1f)
        assertEquals("To $right", right.value, bounds.last().right.value, 1f)
        assertTrue("As tall as in the drawing", bounds.all { it.bottom - it.top >= 75.dp })
        assertEquals("All the same", 1, bounds.map { it.top to it.bottom }.distinct().size)
    }

    @Test
    fun theWeekIsInThePlaceOfTheDrawing() = assertWeekIs(DefaultTheme, 56.dp, 352.dp)

    @Test
    fun theWeekOfReticulaIsBetweenTheMargins() = assertWeekIs(Reticula, 24.dp, 336.dp)

    @Test
    fun theWeekOfPersianaGoesAsFarIntoBothMargins() = assertWeekIs(Persiana, 16.dp, 344.dp)

    /** The mark is drawn in the margin too, where a module is cut by default. */
    @Test
    fun theLineOfADayInTheMarginIsNotCut() {
        showRead()
        tapDay("December 27, 2026")
        val bounds = day("December 27, 2026").getUnclippedBoundsInRoot()
        val image = compose.screenImage()
        val y = ((bounds.top + bounds.bottom).value).toInt()
        assertEquals(DefaultTheme.dark.text.toArgb(), image.getPixel((bounds.left.value * 2).toInt() + 2, y))
    }

    /** The layout of the first version has the module on its Day page since before the module existed. */
    @Test
    fun theFirstLayoutShowsTheModuleWithoutEditingAnything() {
        addTheDrawing()
        pageId = "day"
        show(layout = Layout.fromJson(checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()))
        compose.waitForCalendar()
        compose.onNodeWithText("December").assertIsDisplayed()
        assertEquals("09:30 Dentista", events().first())
        compose.captureScreen("calendar_first_layout_dark")
    }

    private companion object {
        const val NEXT = "Next month"
        const val PREVIOUS = "Previous month"
        const val NEXT_WEEK = "Next week"
        const val PREVIOUS_WEEK = "Previous week"
        const val TODAY = "Today"
        const val NO_EVENTS = "No events."
        const val NOT_ALLOWED = "Tap to show your events."
        const val NO_CALENDARS = "No calendar on this phone."
        const val TASKS_UNREADABLE = "Tasks not readable."
        const val UNREADABLE = "Events not readable."
        const val NOT_OPENED = "The event could not be opened."
        const val NOT_CREATED = "No app could create the event."
        const val BLUE = 0xFF3F78E0
        const val PURPLE = 0xFF8C5BD6
        const val RED = 0xFFD0383F
        const val GREEN = 0xFF34A06A
        const val ORANGE = 0xFFE0782D
        const val YELLOW = 0xFFD9A514
    }
}
