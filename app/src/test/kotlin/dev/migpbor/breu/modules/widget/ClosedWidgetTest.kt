package dev.migpbor.breu.modules.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.widgets.Widget
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.ArrangedModule
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.PageArrangementVariant
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

/** The slot on a page that closes it, on top of the real source and a fake of the system's widget service. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [FakeWidgetHost::class])
class ClosedWidgetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val source = WidgetSource(app, UiTestSources.dispatcher)
    private val module = WidgetModule(source)

    /** Which slots are open. */
    private var open by mutableStateOf(emptySet<String>())

    private class Chosen(private val open: Set<String>) : PageArrangementVariant {
        override val id = "chosen"

        override fun open(modules: List<ArrangedModule>, opened: String?) = open
    }

    @Before
    fun setUp() {
        // The page of the test before may be closed only after the fake was reset.
        FakeWidgetHost.reset()
        shadowOf(AppWidgetManager.getInstance(app)).setAllowedToBindAppWidgets(true)
    }

    /** Reserves the widget of a new app, as the setup does. */
    private fun add(name: String, packageName: String = "com.example"): Int {
        installWidget(packageName, "App", name, Color.GRAY)
        val id = (source.reserve() as DataResult.Ok).value
        assertEquals(DataResult.Ok(true), source.bind(id, Widget("$packageName/$packageName.Widget", name, "App")))
        return id
    }

    private fun slot(id: String, widget: Int?) =
        ModuleInstance(id, module.id, ModuleSettings().with(WidgetSetup.widgetId, widget?.toString()))

    private fun show(vararg slots: ModuleInstance, theme: String = "dark", look: Theme = DefaultTheme) {
        compose.setContent {
            // A new one each time, because a page only asks an arrangement again when it changes.
            val chosen = remember(open) { Chosen(open) }
            BreuTheme(
                darkTheme = theme == "dark",
                theme = look.copy(id = chosen.id, slots = look.slots.copy(pageArrangement = chosen.id)),
                registry = AllClosed.registry.copy(pageArrangement = AllClosed.registry.pageArrangement + chosen)
            ) {
                NavigationHost(
                    layout = Layout(pages = listOf(Page("1", modules = slots.toList()))),
                    registry = ModuleRegistry(listOf(module)),
                    pageId = null,
                    onPageChange = {},
                    onEdit = {},
                    onSetUp = {},
                    onSearch = {}
                )
            }
        }
        compose.waitForIdle()
    }

    private fun open(vararg slots: String) {
        open = slots.toSet()
        compose.waitForIdle()
    }

    private fun View.texts(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        else -> emptyList()
    }

    private fun widgets() = compose.activity.window.decorView.texts()

    private fun shown() = widgets().map { it.text.toString() }

    @Test
    fun aClosedWidgetStopsListeningAndOpensAgainAsTheSameOne() {
        val id = add("Inbox")
        open("a")
        show(slot("a", id))
        assertEquals(listOf("Inbox"), shown())
        assertTrue(FakeWidgetHost.listening)

        open()
        assertEquals(emptyList<String>(), shown())
        assertFalse(FakeWidgetHost.listening)
        assertEquals("The view is let go", 1, FakeWidgetHost.clears)
        compose.onNodeWithText("Inbox").assertIsDisplayed()

        open("a")
        assertEquals(listOf("Inbox"), shown())
        assertTrue(FakeWidgetHost.listening)
        assertEquals("No other widget was reserved", setOf(id), FakeWidgetHost.ids.toSet())
    }

    @Test
    fun aWidgetThatStartsClosedNeverListens() {
        show(slot("a", add("Inbox")))
        compose.onNodeWithText("Inbox").assertIsDisplayed()
        assertFalse(FakeWidgetHost.wasListening)
        assertEquals(emptyList<String>(), shown())
    }

    /** The system has one listener for all, and goes on sending what changes in the closed one too. */
    @Test
    fun aClosedWidgetIgnoresUpdatesWhileAnotherOneIsOpen() {
        val first = add("Inbox")
        val second = add("Forecast", "com.weather")
        open("a", "b")
        show(slot("a", first), slot("b", second))
        val closed = widgets().single { it.text == "Inbox" }
        val host = checkNotNull(FakeWidgetHost.views[first])
        open("b")
        assertTrue(FakeWidgetHost.listening)
        assertEquals(listOf("Forecast"), shown())

        val update = RemoteViews(app.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, "Changed")
        }
        compose.runOnUiThread {
            host.updateAppWidget(update)
            checkNotNull(FakeWidgetHost.views[second]).updateAppWidget(update)
        }
        assertEquals("Inbox", closed.text.toString())
        assertEquals(listOf("Changed"), shown())

        // Opening it again asks the system for what it shows now.
        FakeWidgetHost.content["com.example"] = update
        open("a", "b")
        assertEquals(listOf("Changed", "Changed"), shown())
    }

    /** It does not listen, so it finds out when the launcher comes back. */
    @Test
    fun aClosedWidgetWhoseAppIsGoneSaysSo() {
        val id = add("Inbox")
        show(slot("a", id))
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.runOnUiThread { removeWidgetApp(id) }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithText("Widget unavailable. Tap to choose another.").assertIsDisplayed()
    }

    /** Open, closed, unavailable and not chosen yet. A widget keeps its own colors in a slat. */
    private fun capturePersiana(theme: String) {
        val gone = add("Forecast", "com.weather")
        val slots = arrayOf(slot("a", add("Inbox")), slot("b", gone), slot("c", null))
        removeWidgetApp(gone)
        open("a")
        show(*slots, theme = theme, look = Persiana)
        for ((id, name) in listOf("a" to "widget", "b" to "widget_unavailable", "c" to "widget_empty")) {
            open(id)
            compose.captureScreen("persiana_${name}_$theme")
        }
    }

    @Test
    fun persianaDark() = capturePersiana("dark")

    @Test
    fun persianaLight() = capturePersiana("light")

    /**
     * Two widgets without a background, one with white text and one with black text, each open and then closed. Breu
     * cannot know which one is of the version of the theme, so both are on every page.
     */
    private fun captureTransparent(theme: String) {
        val white = add("White text")
        val black = add("Black text", "com.black")
        for ((packageName, color) in listOf("com.example" to Color.WHITE, "com.black" to Color.BLACK)) {
            checkNotNull(FakeWidgetHost.content[packageName]).apply {
                setTextColor(android.R.id.text1, color)
                setInt(android.R.id.text1, "setBackgroundColor", Color.TRANSPARENT)
            }
        }
        open("white")
        show(slot("white", white), slot("black", black), theme = theme, look = Persiana)
        for (id in listOf("white", "black")) {
            open(id)
            compose.captureScreen("persiana_widget_transparent_${id}_$theme")
        }
    }

    @Test
    fun transparentInPersianaDark() = captureTransparent("dark")

    @Test
    fun transparentInPersianaLight() = captureTransparent("light")

    /** The app is there only when the name of the widget does not say it. */
    @Test
    fun aClosedWidgetSaysItsNameAndTheAppOnlyWhenItHelps() {
        installWidget("com.music", "Spotify", "Spotify player", Color.GRAY)
        val id = (source.reserve() as DataResult.Ok).value
        source.bind(id, Widget("com.music/com.music.Widget", "Spotify player", "Spotify"))
        show(slot("a", add("Inbox")), slot("b", id))
        compose.onNodeWithText("Inbox").assertIsDisplayed()
        compose.onNodeWithText("App").assertIsDisplayed()
        compose.onNodeWithText("Spotify player").assertIsDisplayed()
        compose.onNodeWithText("Spotify").assertDoesNotExist()
        compose.onNodeWithText("Widget").assertDoesNotExist()
    }

    /** Breu does not know its colors, and one without a background was made for the ones of the page. */
    @Test
    fun anOpenWidgetKeepsTheColorsOfThePage() {
        val id = add("Inbox")
        FakeWidgetHost.content.getValue("com.example")
            .setInt(android.R.id.text1, "setBackgroundColor", Color.TRANSPARENT)
        open("a")
        show(slot("a", id), slot("b", null), look = Persiana)
        fun ground() = compose.screenImage().getPixel(10, 40)
        assertEquals(Color.BLACK, ground())
        open("b")
        assertEquals(Color.BLACK, ground())
    }

    @Test
    fun aWidgetWithoutANameHasTheOneOfItsApp() {
        show(slot("a", add("")))
        compose.onNodeWithText("App").assertIsDisplayed()
    }

    private fun captureUnreadable(theme: String) {
        val id = add("Inbox")
        // The system knows the widget, but fails when it is asked for its name.
        ReflectionHelpers.setField(AppWidgetManager.getInstance(app).getAppWidgetInfo(id), "providerInfo", null)
        show(slot("a", id), theme = theme)
        compose.onNodeWithText("The widget could not be shown. Tap to choose another.").assertIsDisplayed()
        compose.captureScreen("widget_closed_unreadable_$theme")
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    /** A widget, one with a long name, a slot without a widget and one whose app is gone. */
    private fun capture(theme: String) {
        val named = add("Inbox")
        val long = add("Everything that is on my calendar this week and the next one", "com.calendar")
        val gone = 99
        show(slot("a", named), slot("b", long), slot("c", null), slot("d", gone), theme = theme)
        // Only where there is no widget to name.
        compose.onAllNodesWithText("Widget").assertCountEquals(2)
        compose.onNodeWithText("Inbox").assertIsDisplayed()
        compose.onNodeWithText("Tap to choose a widget.").assertIsDisplayed()
        compose.onNodeWithText("Widget unavailable. Tap to choose another.").assertIsDisplayed()
        compose.captureScreen("widget_closed_$theme")
    }

    @Test
    fun closedDark() = capture("dark")

    @Test
    fun closedLight() = capture("light")
}
