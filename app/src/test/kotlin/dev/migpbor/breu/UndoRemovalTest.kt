package dev.migpbor.breu

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.removingModule
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.modules.widget.FakeWidgetHost
import dev.migpbor.breu.modules.widget.installWidget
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
import org.robolectric.annotation.GraphicsMode

/** Removing and undoing in the whole launcher, from edit mode, the pages and the folders. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [FakeWidgetHost::class])
class UndoRemovalTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val apps = listOf("Agenda", "Mail", "Notes").map { App("com.$it", "com.$it.Main", it) }
    private var widget = 0
    private var old = 0

    /** Reserves a widget of the app Mail, as a setup of before did. */
    private fun reserve(): Int {
        val id = AppWidgetHost(app, 1).allocateAppWidgetId()
        val manager = AppWidgetManager.getInstance(app)
        shadowOf(manager).setAllowedToBindAppWidgets(true)
        assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName("com.mail", "com.mail.Widget")))
        return id
    }

    private fun slot(id: String, widget: Int) = ModuleInstance(
        id,
        "widget",
        ModuleSettings().with(SetupAnswer("widget_id"), widget.toString()),
        ModuleSize(9),
        heightChosen = true
    )

    private fun layout(): Layout {
        val rows = mapOf("clock" to 6, "current_book" to 9, "recent_books" to 6)
        val reading = rows.map { (id, rows) -> ModuleInstance("${id}_1", id, size = ModuleSize(rows)) }
        val stack = listOf("favorites", "clock").map {
            ModuleInstance("${it}_2", it, size = ModuleSize(12), stack = "stack_1", shown = it == "clock")
        }
        return Layout(
            pages = listOf(
                Page("home", modules = listOf(slot("a", widget)) + stack),
                Page("reading", modules = reading),
                Page("empty", name = "Empty")
            )
        )
    }

    /** Before the activity starts. Android stopped the Breu of before right after a widget was removed. */
    @get:Rule(order = 0)
    val saved = object : ExternalResource() {
        override fun before() {
            apps.forEach { installApp(it, ColorDrawable(Color.RED)) }
            installWidget("com.mail", "Mail", "Inbox", Color.RED)
            widget = reserve()
            old = reserve()
            val pins = apps.joinToString {
                """{"packageName":"${it.packageName}","activityName":"${it.activityName}"}"""
            }
            File(app.filesDir, "favorites.json").writeText(
                """{"version":2,"entries":[{"type":"folder","id":"work","name":"Work","apps":[$pins]},""" +
                    pins.split(", ").joinToString { """{"type":"app","pin":$it}""" } + "]}"
            )
            val before = layout()
            val last = before.pages.last()
            val withOld = before.copy(pages = before.pages - last + last.copy(modules = listOf(slot("old", old))))
            File(app.filesDir, "layout.json").writeText(withOld.removingModule("old", "before").toJson())
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    private fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun isThere(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitUntil(text) { isThere(text) }

    private fun tap(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun tapButton(description: String) {
        waitUntil(description) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()
    }

    private fun passTime(seconds: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)
        compose.waitForIdle()
    }

    /** From the free end of the page. Returns the layout, once nothing is left from before. */
    private fun edit(): Layout {
        waitUntil("The old removal has ended") { savedLayout().removed == null }
        val before = savedLayout()
        compose.onNodeWithContentDescription("Page 1 of 3").performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        waitUntil("The editor") { compose.isEditorOpen("Page 1") }
        return before
    }

    private fun undo(before: Layout) {
        tap("Undo")
        waitUntil("Everything is back") { savedLayout() == before }
        assertTrue("The line is gone", !isThere("Undo"))
    }

    private fun texts(view: View): List<String> = when {
        !view.isShown -> emptyList()
        view is TextView -> listOf(view.text.toString())
        view is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun waitForWidget(text: String) =
        waitUntil("The widget shows $text") { text in texts(compose.activity.window.decorView) }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Android pauses the launcher to give it the intent. */
    private fun pressHome() {
        val scenario = compose.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        compose.runOnUiThread {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(compose.activity, home)
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun leave(name: String, leave: () -> Unit) {
        val before = edit()
        tapButton("Remove Widget")
        waitForText("Removed: Widget")
        leave()
        assertTrue(name, !compose.isEditorOpen("Page 1"))
        undo(before)
        waitForWidget("Inbox")
    }

    @Test
    fun aWidgetComesBackAndStillUpdatesAfterLeavingTheEditor() {
        waitForWidget("Inbox")
        leave("Back", ::pressBack)
        leave("Home", ::pressHome)
        // The time of the undone removals passes, and frees nothing.
        passTime(10)
        assertTrue(widget in FakeWidgetHost.ids)
        assertTrue(FakeWidgetHost.listening)
        val news = RemoteViews(app.packageName, android.R.layout.simple_list_item_1)
        news.setTextViewText(android.R.id.text1, "One new message")
        compose.runOnUiThread { FakeWidgetHost.views.getValue(widget).updateAppWidget(news) }
        waitForWidget("One new message")
    }

    @Test
    fun aWidgetIsReleasedOnlyWhenTheTimePassesAlsoAfterBreuWasLeft() {
        edit()
        tapButton("Remove Widget")
        waitForText("Undo")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        passTime(4)
        assertTrue("There was still time", widget in FakeWidgetHost.ids)
        passTime(3)
        waitUntil("It is released") { widget !in FakeWidgetHost.ids && savedLayout().removed == null }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitUntil("The editor") { compose.isEditorOpen("Page 1") }
        assertTrue(!isThere("Undo"))
    }

    /** The file has the removal of a Breu that Android stopped before its time passed. */
    @Test
    fun aNewStartReleasesTheWidgetThatTheOneBeforeKept() {
        waitUntil("It is released") { old !in FakeWidgetHost.ids }
        waitUntil("It is forgotten") { savedLayout().removed == null }
        assertTrue("The other one stays", widget in FakeWidgetHost.ids)
        assertTrue(!isThere("Undo"))
    }

    @Test
    fun turningThePhoneKeepsTheLine() {
        val before = edit()
        tapButton("Remove Widget")
        waitForText("Undo")
        compose.activityRule.scenario.recreate()
        undo(before)
        passTime(10)
        assertTrue(widget in FakeWidgetHost.ids)
    }

    @Test
    fun aModuleOfAStackComesBackToIt() {
        val before = edit()
        tap("Clock and Favorites".takeIf(::isThere) ?: "Favorites and Clock")
        tapButton("Remove Clock")
        waitForText("Removed: Clock")
        assertNull(savedLayout().pages[0].modules.last().stack)
        undo(before)
    }

    @Test
    fun aDeletedPageComesBackWithItsModules() {
        val before = edit()
        compose.onNodeWithText("Pages").performScrollTo()
        tap("Pages")
        tap("Reading".takeIf(::isThere) ?: "Page 2")
        tap("Delete page")
        waitForText("3 modules go with it.")
        tap("Delete page")
        waitForText("Page deleted")
        assertEquals(listOf("home", "empty"), savedLayout().pages.map { it.id })
        undo(before)
    }

    private fun capture(name: String, theme: ThemeStyle, menu: List<String>) {
        val (edit, remove, removed) = menu
        waitUntil("The old removal has ended") { savedLayout().removed == null }
        runWithMainThread { app.layoutStore.update { it.copy(theme = theme, start = "reading") } }
        pressHome()
        compose.onNodeWithContentDescription("2", substring = true).performTouchInput { longClick() }
        compose.onNodeWithText(edit).performClick()
        tapButton(remove)
        waitForText(removed)
        compose.onNodeWithText(removed).assertIsDisplayed()
        compose.captureScreen("edit_undo${name}_${if (theme == ThemeStyle.Dark) "dark" else "light"}")
    }

    private val english = listOf("Edit page", "Remove Recent books", "Removed: Recent books")
    private val portuguese = listOf("Editar página", "Remover Livros recentes", "Removido: Livros recentes")

    @Test
    fun lineDark() = capture("", ThemeStyle.Dark, english)

    @Test
    fun lineLight() = capture("", ThemeStyle.Light, english)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun lineWithLargeTextDark() = capture("_large_text_pt", ThemeStyle.Dark, portuguese)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun lineWithLargeTextLight() = capture("_large_text_pt", ThemeStyle.Light, portuguese)
}
