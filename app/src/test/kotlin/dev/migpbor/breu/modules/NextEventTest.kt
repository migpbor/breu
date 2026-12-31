package dev.migpbor.breu.modules

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.calendar.FakeCalendars
import dev.migpbor.breu.data.calendar.allDay
import dev.migpbor.breu.data.calendar.millis
import dev.migpbor.breu.data.calendar.timed
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.installKoreader
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.modules.calendar.CalendarModule
import dev.migpbor.breu.modules.calendar.isEvent
import dev.migpbor.breu.modules.calendar.waitForCalendar
import dev.migpbor.breu.modules.reading.CurrentBookModule
import dev.migpbor.breu.modules.tasks.TasksModule
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.brightParts
import java.io.File
import java.util.TimeZone
import kotlin.math.abs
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

/** The bright segment of Fresta beside the next event, alone and with the other modules that say what is bright. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class NextEventTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val originalZone = TimeZone.getDefault()
    private var now = "2026-12-28T08:00-03:00"

    @Before
    fun prepare() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"))
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        FakeCalendars().apply {
            install()
            events = listOf(
                allDay(1, "Holiday", "2026-12-28"),
                timed(2, "Dentist", "2026-12-28T09:30-03:00", "2026-12-28T10:30-03:00"),
                timed(3, "Dinner", "2026-12-28T19:00-03:00", "2026-12-28T21:00-03:00"),
                timed(4, "Party", "2026-12-29T19:00-03:00", "2026-12-29T21:00-03:00")
            )
        }
    }

    @After
    fun restore() = TimeZone.setDefault(originalZone)

    private fun file(name: String) = File(temporary.root, name)

    /** The modules, from the top down, with their rows. */
    private fun show(
        vararg modules: Pair<String, Int>,
        theme: String = "dark",
        settings: ModuleSettings = ModuleSettings()
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        val clock = ClockSource(app) { millis(now) }
        val permissions = PermissionSource(app, file("permissions.json"), UiTestSources.scope())
        val tasks = TasksSource(app, file("tasks.db"), UiTestSources.scope())
        val folders = FoldersSource(app, file("folders.json"), File(STORAGE), UiTestSources.scope())
        val epubs = EpubSource(app, file("cache"), UiTestSources.dispatcher)
        val books = KoreaderBooksSource(app, folders, epubs, UiTestSources.dispatcher)
        if (modules.any { (id, _) -> id == "current_book" }) chooseFolders(folders)
        val registry = ModuleRegistry(
            listOf(
                CalendarModule(CalendarSource(app, UiTestSources.dispatcher), tasks, clock, permissions),
                TasksModule(tasks, clock, ReminderPermissions(app, permissions)),
                CurrentBookModule(folders, books, KoreaderApp(app))
            )
        )
        val placed = modules.map { (id, rows) ->
            ModuleInstance(id, id, settings, size = ModuleSize(rows), heightChosen = true)
        }
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark") {
                NavigationHost(Layout(pages = listOf(Page("1", modules = placed))), registry, null, {}, {}, {}, {})
            }
        }
        compose.waitForCalendar()
    }

    /** With a book that was read to 47%. */
    private fun chooseFolders(folders: FoldersSource) {
        val phone = FakePhone.setUp(temporary.newFolder("storage"))
        val fixtures = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
        fixtures.resolve("Books").copyRecursively(phone.root.resolve("Books"))
        fixtures.resolve("settings.reader.lua").copyTo(phone.root.resolve("koreader/settings.reader.lua"))
        app.installKoreader()
        runWithMainThread {
            val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
            folders.keep(chosen.koreader, FolderUse.Koreader)
            folders.keep(chosen.books.single(), FolderUse.Books)
            assertEquals(DataResult.Ok(Unit), folders.save(chosen))
        }
    }

    /** The minute of the clock, as Android tells it. */
    private fun tick(time: String) {
        now = "2026-12-28T$time-03:00"
        app.sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun event(title: String) = compose.onNode(isEvent and hasText(title))

    /** The rows of pixels beside it. */
    private fun SemanticsNodeInteraction.rows(): IntRange = getUnclippedBoundsInRoot().let {
        (it.top.value * DENSITY).toInt() until (it.bottom.value * DENSITY).toInt()
    }

    private fun bright() = compose.screenImage().brightParts(DENSITY)

    private fun List<IntRange>.areBeside(vararg places: SemanticsNodeInteraction): Boolean {
        val expected = places.map { it.rows() }
        return size == expected.size &&
            zip(expected).all { (part, place) ->
                abs(part.first - place.first) <= 1 && abs(part.last - place.last) <= 1
            }
    }

    /** The only bright part, or none without places. */
    private fun assertBrightBeside(vararg places: SemanticsNodeInteraction) {
        try {
            compose.waitUntil(timeoutMillis = 5_000) {
                shadowOf(Looper.getMainLooper()).idle()
                bright().areBeside(*places)
            }
        } catch (late: ComposeTimeoutException) {
            throw AssertionError("Bright is ${bright()}, and not ${places.map { it.rows() }}", late)
        }
    }

    private fun capture(theme: String) {
        val isDark = theme == "dark"
        show("calendar" to 24, theme = theme)
        if (isDark) assertBrightBeside(event("Dentist"))
        compose.captureScreen("calendar_marked_next_$theme")
        tick("19:30")
        if (isDark) assertBrightBeside(event("Dinner"))
        compose.captureScreen("calendar_marked_now_$theme")
        tick("21:00")
        if (isDark) assertBrightBeside()
        compose.captureScreen("calendar_marked_nothing_left_$theme")
        tick("08:00")
        compose.onNode(hasContentDescription("Tuesday, December 29, 2026", substring = true) and isSelectable())
            .performClick()
        event("Party").assertExists()
        if (isDark) assertBrightBeside()
        compose.captureScreen("calendar_marked_other_day_$theme")
    }

    @Test
    fun theEventsDark() = capture("dark")

    @Test
    fun theEventsLight() = capture("light")

    @Test
    fun theSegmentMovesOnTheMinuteWhenTheEventEnds() = assertSegmentMoves(ModuleSettings())

    @Test
    fun theSegmentMovesInAWeekToo() = assertSegmentMoves(ModuleSettings().with(CalendarModule.view, "week"))

    private fun assertSegmentMoves(settings: ModuleSettings) {
        show("calendar" to 24, settings = settings)
        val isWeek = settings[CalendarModule.view] == "week"
        compose.onNode(hasContentDescription(if (isWeek) "Next week" else "Next month")).assertExists()
        assertBrightBeside(event("Dentist"))
        tick("10:29")
        assertBrightBeside(event("Dentist"))
        tick("10:30")
        assertBrightBeside(event("Dinner"))
        tick("20:59")
        assertBrightBeside(event("Dinner"))
        tick("21:00")
        assertBrightBeside()
    }

    @Test
    fun theFieldOfTheTasksComesFirstWhileTyping() {
        show("calendar" to 21, "tasks" to 9)
        assertBrightBeside(event("Dentist"))
        val field = compose.onNode(hasSetTextAction())
        field.requestFocus()
        compose.waitForIdle()
        val parts = bright()
        assertEquals("$parts", 1, parts.size)
        val middle = field.rows().let { (it.first + it.last) / 2 }
        assertTrue("$parts is not beside $middle", middle in parts.single())
    }

    @Test
    fun theProgressOfTheBookIsThereWithTheSegment() {
        show("current_book" to 9, "calendar" to 21)
        compose.waitUntil(timeoutMillis = 5_000) { bright().size == 2 }
        val (progress, segment) = bright()
        assertEquals("From the top of the page", 0, progress.first)
        assertEquals("47% of the line, rounded", 0.47f, progress.last / LINE, 0.005f)
        assertTrue("$segment", listOf(segment).areBeside(event("Dentist")))
        compose.onNodeWithText("Dentist").assertExists()
        compose.captureScreen("calendar_marked_with_book_dark")
    }

    private companion object {
        /** Of xhdpi. */
        const val DENSITY = 2

        /** The line is as tall as the screen, because a page alone has no dots. */
        const val LINE = 780f * DENSITY
    }
}
