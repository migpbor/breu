package dev.migpbor.breu.modules.clock

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import java.time.Duration
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The module on a real page, on top of the real source and the system's messages. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class ClockModuleTest {
    @get:Rule(order = 0)
    val timeZone =
        object : ExternalResource() {
            private val original = TimeZone.getDefault()

            override fun before() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            override fun after() = TimeZone.setDefault(original)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var now = Instant.parse("2026-12-26T21:41:00Z").toEpochMilli()

    /** How many times the module read the time. */
    private var reads = 0
    private var darkTheme by mutableStateOf(true)
    private var closed by mutableStateOf(false)
    private var settings by mutableStateOf(ModuleSettings())
    private var pageId by mutableStateOf<String?>(null)

    private fun show(context: Context = this.context, layout: Layout? = null) {
        val source = ClockSource(context) {
            reads++
            now
        }
        val registry = ModuleRegistry(listOf(ClockModule(source)))
        compose.setContent {
            val pages = listOf(Page("1", modules = listOf(ModuleInstance("clock_1", "clock", settings))), Page("2"))
            BreuTheme(
                darkTheme = darkTheme,
                theme = if (closed) AllClosed.theme else DefaultTheme,
                registry = AllClosed.registry
            ) {
                NavigationHost(layout ?: Layout(pages = pages), registry, pageId, { pageId = it }, {}, {}, {})
            }
        }
    }

    private fun send(action: String, change: Intent.() -> Unit = {}) {
        context.sendBroadcast(Intent(action).apply(change))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    /** What the phone's settings do. */
    private fun choose24Hours(on: Boolean) {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, if (on) "24" else "12")
        send(Intent.ACTION_TIME_CHANGED)
    }

    /** Newer versions of Android put a narrow space before AM and PM. */
    private fun assertTime(expected: String) {
        val shown = compose.onNodeWithText(expected.substringBefore(' '), substring = true)
        shown.assertIsDisplayed()
        val text = shown.fetchSemanticsNode().config[SemanticsProperties.Text]
        // The closed line has the name first.
        assertEquals(if (closed) 2 else 1, text.size)
        assertEquals(expected, text.last().text.replace('\u202f', ' '))
    }

    private fun listeners() =
        shadowOf(context).registeredReceivers.count { it.intentFilter.hasAction(Intent.ACTION_TIME_TICK) }

    private fun capture(language: String, theme: String) {
        darkTheme = theme == "dark"
        show()
        for (hours in listOf(12, 24)) {
            choose24Hours(hours == 24)
            for (date in listOf(true, false)) {
                settings = ModuleSettings().with(ClockModule.showDate, date)
                compose.captureScreen("clock_${hours}h_${if (date) "date" else "no_date"}_${language}_$theme")
            }
        }
    }

    @Test
    fun englishDark() = capture("en", "dark")

    @Test
    fun englishLight() = capture("en", "light")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun portugueseDark() = capture("pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun portugueseLight() = capture("pt", "light")

    private fun captureLargeText(theme: String) {
        darkTheme = theme == "dark"
        show()
        choose24Hours(false)
        compose.captureScreen("clock_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextDark() = captureLargeText("dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextLight() = captureLargeText("light")

    private val failing = object : ContextWrapper(context) {
        override fun registerReceiver(receiver: BroadcastReceiver?, filter: IntentFilter?): Intent? =
            throw SecurityException("Not allowed")
    }

    private fun captureUnreadable(theme: String) {
        darkTheme = theme == "dark"
        show(failing)
        compose.onNodeWithText("The time could not be read.").assertIsDisplayed()
        compose.captureScreen("clock_error_$theme")
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    private fun captureClosed(name: String, theme: String, context: Context = this.context) {
        darkTheme = theme == "dark"
        closed = true
        show(context)
        compose.captureScreen("clock_closed${name}_$theme")
    }

    @Test
    fun closedDark() = captureClosed("", "dark")

    @Test
    fun closedLight() = captureClosed("", "light")

    @Test
    fun closedAndUnreadableDark() = captureClosed("_error", "dark", failing)

    @Test
    fun closedAndUnreadableLight() = captureClosed("_error", "light", failing)

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun closedWithLargeTextDark() = captureClosed("_large_text_pt", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun closedWithLargeTextLight() = captureClosed("_large_text_pt", "light")

    @Test
    fun theClosedLineFollowsTheTimeAndTheHourFormat() {
        closed = true
        show()
        assertTime("9:41 PM")
        compose.onNodeWithText("Saturday, December 26").assertDoesNotExist()
        now += MINUTE
        send(Intent.ACTION_TIME_TICK)
        assertTime("9:42 PM")
        choose24Hours(true)
        assertTime("21:42")
        assertEquals(1, listeners())
    }

    @Test
    fun theDateCanBeHidden() {
        show()
        compose.onNodeWithText("Saturday, December 26").assertIsDisplayed()
        settings = settings.with(ClockModule.showDate, false)
        compose.onNodeWithText("Saturday, December 26").assertDoesNotExist()
        assertTime("9:41 PM")
    }

    /** The smallest clock, with the lowest rows a page can have. The date would shrink if the time took its place. */
    @Test
    @Config(qualifiers = "w360dp-h692dp")
    fun theDateKeepsItsSizeInTheSmallestClock() {
        show()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Saturday, December 26").fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertEquals(16.sp, layouts.single().layoutInput.style.fontSize)
        println(
            layouts.single().run {
                listOf(size, multiParagraph.width, multiParagraph.height, layoutInput.constraints)
            }
        )
        // Compose reports the width that was allowed, not the one that was used, so the line itself is checked.
        val layout = layouts.single()
        assertFalse(layout.didOverflowHeight)
        assertFalse(layout.isLineEllipsized(0))
        assertEquals(1, layout.lineCount)
        assertTrue(layout.getLineRight(0) <= layout.size.width)
    }

    @Test
    fun aTapDoesNothing() {
        show()
        compose.onNodeWithText("9:41", substring = true).assertHasNoClickAction()
    }

    @Test
    fun changesOnTheMinute() {
        show()
        assertTime("9:41 PM")
        now += MINUTE
        send(Intent.ACTION_TIME_TICK)
        assertTime("9:42 PM")
    }

    @Test
    fun midnightChangesTheDate() {
        now = Instant.parse("2026-12-26T23:59:00Z").toEpochMilli()
        show()
        compose.onNodeWithText("Saturday, December 26").assertIsDisplayed()
        now += MINUTE
        send(Intent.ACTION_TIME_TICK)
        assertTime("12:00 AM")
        compose.onNodeWithText("Sunday, December 27").assertIsDisplayed()
    }

    @Test
    fun changesAtOnceWithTheTime() {
        show()
        now = Instant.parse("2027-01-01T08:05:00Z").toEpochMilli()
        send(Intent.ACTION_TIME_CHANGED)
        assertTime("8:05 AM")
        compose.onNodeWithText("Friday, January 1").assertIsDisplayed()
    }

    @Test
    fun changesAtOnceWithTheHourFormat() {
        show()
        choose24Hours(true)
        assertTime("21:41")
        choose24Hours(false)
        assertTime("9:41 PM")
    }

    @Test
    fun changesAtOnceWithTheTimeZone() {
        show()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        send(Intent.ACTION_TIMEZONE_CHANGED)
        assertTime("6:41 AM")
        compose.onNodeWithText("Sunday, December 27").assertIsDisplayed()
    }

    /** The message can come before the app has its new default. */
    @Test
    fun theTimeZoneInTheMessageComesFirst() {
        show()
        send(Intent.ACTION_TIMEZONE_CHANGED) { putExtra("time-zone", "Asia/Tokyo") }
        assertTime("6:41 AM")
    }

    /** The time passes and the system says so, but the module must not notice. */
    private fun assertNothingHappens() {
        assertEquals(0, listeners())
        val before = reads
        now += MINUTE
        send(Intent.ACTION_TIME_TICK)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        assertEquals(before, reads)
    }

    @Test
    fun nothingListensOrTicksAfterThePageIsLeft() {
        show()
        assertEquals(1, listeners())
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("9:41", substring = true).assertDoesNotExist()
        assertNothingHappens()

        compose.onRoot().performTouchInput { swipeRight() }
        assertTime("9:42 PM")
        assertEquals(1, listeners())
    }

    @Test
    fun nothingListensOrTicksWhileTheLauncherIsNotOnScreen() {
        show()
        assertEquals(1, listeners())
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertNothingHappens()

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertTime("9:42 PM")
        assertEquals(1, listeners())
    }

    @Test
    fun theVersionOneLayoutShowsTheClock() {
        val saved = checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()
        show(layout = Layout.fromJson(saved))
        assertTime("9:41 PM")
        compose.onNodeWithText("Saturday, December 26").assertIsDisplayed()
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
