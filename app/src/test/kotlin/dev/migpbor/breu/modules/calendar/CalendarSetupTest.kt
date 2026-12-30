package dev.migpbor.breu.modules.calendar

import android.Manifest
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.setup.QUESTION
import dev.migpbor.breu.core.setup.endQuestion
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installNewApp
import dev.migpbor.breu.data.calendar.FakeCalendars
import dev.migpbor.breu.data.calendar.allDay
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The permission from the quiet line of the module, in the whole launcher. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class CalendarSetupTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private lateinit var activity: MainActivity

    @Before
    fun addAnEvent() {
        val calendars = FakeCalendars()
        calendars.events = listOf(allDay(1, "Holiday", "${LocalDate.now()}"))
        calendars.install()
    }

    private fun launch(theme: ThemeStyle = ThemeStyle.Dark, test: () -> Unit) {
        val module = ModuleInstance("calendar_1", "calendar", size = ModuleSize(21))
        val layout = Layout(theme = theme, pages = listOf(Page("1", modules = listOf(module))))
        File(app.filesDir, "layout.json").writeText(layout.toJson())
        ActivityScenario.launch(MainActivity::class.java).use {
            it.onActivity { opened -> activity = opened }
            test()
        }
    }

    private fun text(@StringRes id: Int) = app.getString(id)

    private fun waitForText(text: String) = compose.waitUntil(text, timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(@StringRes id: Int) {
        waitForText(text(id))
        compose.onNodeWithText(text(id)).performClick()
        compose.waitForIdle()
    }

    private fun answer(granted: Boolean) {
        compose.waitUntil("The question", timeoutMillis = 5_000) {
            compose.waitForIdle()
            shadowOf(activity).peekNextStartedActivityForResult() != null
        }
        val request = shadowOf(activity).nextStartedActivityForResult
        assertEquals(QUESTION, request.intent.action)
        val permission = Manifest.permission.READ_CALENDAR
        assertEquals(listOf(permission), shadowOf(activity).lastRequestedPermission.requestedPermissions.toList())
        if (granted) shadowOf(app).grantPermissions(permission) else shadowOf(app).denyPermissions(permission)
        compose.runOnUiThread { activity.endQuestion(permission, request.requestCode, granted) }
    }

    @Test
    fun allowingItBringsTheEvents() = launch {
        waitForText(text(R.string.calendar_not_allowed_tap))
        assertEquals("Nothing is asked before", null, shadowOf(activity).lastRequestedPermission)
        tap(R.string.calendar_not_allowed_tap)
        tap(R.string.allow)
        answer(granted = true)
        waitForText("Holiday")
        assertEquals(0, compose.onAllNodes(hasText(text(R.string.calendar_not_allowed_tap))).fetchSemanticsNodes().size)
    }

    @Test
    fun refusingItLeavesTheLineAndTheMonth() = launch {
        tap(R.string.calendar_not_allowed_tap)
        tap(R.string.allow)
        answer(granted = false)
        waitForText(text(R.string.calendar_not_allowed_tap))
        compose.onNodeWithContentDescription(text(R.string.next_month)).performClick()
        waitForText(text(R.string.go_to_today))
    }

    @Test
    fun notNowGoesBackWithoutAsking() = launch {
        tap(R.string.calendar_not_allowed_tap)
        tap(R.string.not_now)
        waitForText(text(R.string.calendar_not_allowed_tap))
        assertEquals(null, shadowOf(activity).lastRequestedPermission)
    }

    /** Android hides from screen readers what is all below something else, as the invisible letters at the edge are. */
    @Test
    fun theLettersLeaveTheLastDayOfTheWeekToScreenReaders() {
        installNewApp(App("com.mapas", "com.mapas.Main", "Mapas"))
        launch {
            waitForText(text(R.string.calendar_not_allowed_tap))
            val letters = hasContentDescription(text(R.string.letters_on_edge))
            compose.waitUntil("The letters", timeoutMillis = 5_000) {
                compose.waitForIdle()
                compose.onAllNodes(letters).fetchSemanticsNodes().isNotEmpty()
            }
            // As with the back gesture of Android, whose area the letters reach past.
            compose.runOnUiThread {
                val insets = WindowInsetsCompat.Builder()
                    .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(60, 0, 60, 0))
                    .build()
                activity.window.decorView.dispatchApplyWindowInsets(checkNotNull(insets.toWindowInsets()))
            }
            compose.waitForIdle()
            val left = compose.onNode(letters).fetchSemanticsNode().boundsInRoot.left
            val days = compose.onAllNodes(hasContentDescription("Saturday, ", substring = true)).fetchSemanticsNodes()
            assertTrue(days.size >= 4)
            assertTrue(days.all { it.boundsInRoot.left + it.boundsInRoot.width / 2 <= left })
        }
    }

    private fun capture(theme: ThemeStyle) = launch(theme) {
        tap(R.string.calendar_not_allowed_tap)
        waitForText(text(R.string.calendar_access_why))
        compose.captureScreen("calendar_setup_${theme.name.lowercase()}")
    }

    @Test
    fun setupDark() = capture(ThemeStyle.Dark)

    @Test
    fun setupLight() = capture(ThemeStyle.Light)
}
