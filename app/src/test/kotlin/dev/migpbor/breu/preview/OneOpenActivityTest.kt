package dev.migpbor.breu.preview

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.runWithMainThread
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole launcher with one open module at a time, on the default layout. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class OneOpenActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()

    private fun savedFile() = File(app.filesDir, "layout.json").readText()

    private fun waitForOpen(name: String) = compose.waitUntil("$name is open", timeoutMillis = 5_000) {
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription(name) and hasStateDescription("Open"))
            .fetchSemanticsNodes().size == 1
    }

    private fun openTheClock() {
        waitForOpen("Current book")
        compose.onNode(hasText("Clock") and hasStateDescription("Closed")).performClick()
        waitForOpen("Clock")
    }

    @Test
    fun homeBringsTheStartBackAndNothingIsSaved() {
        ActivityScenario.launch(OneOpenActivity::class.java).use { scenario ->
            waitForOpen("Current book")
            val before = savedFile()
            openTheClock()
            scenario.onActivity {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, home)
            }
            waitForOpen("Current book")
            assertEquals(before, savedFile())
            assertEquals(DefaultLayout, runWithMainThread { app.layoutStore.layout.first() })
        }
    }

    /** Turning the phone builds the screen again with its state, and a restart without it. */
    @Test
    fun aRestartBringsTheStartBackAndTurningThePhoneDoesNot() {
        ActivityScenario.launch(OneOpenActivity::class.java).use { scenario ->
            openTheClock()
            scenario.recreate()
            waitForOpen("Clock")
        }
        val before = savedFile()
        ActivityScenario.launch(OneOpenActivity::class.java).use { waitForOpen("Current book") }
        assertEquals(before, savedFile())
    }

    @Test
    fun theThemePreviewOpensIt() {
        ActivityScenario.launch(ThemePreviewActivity::class.java).use {
            compose.onNodeWithText("Launcher with one open module at a time").performClick()
            val started = shadowOf(app as Application).nextStartedActivity
            assertEquals(OneOpenActivity::class.java.name, started.component?.className)
        }
    }

    @Test
    fun theThemePreviewOpensPersiana() {
        ActivityScenario.launch(ThemePreviewActivity::class.java).use {
            compose.onNodeWithText("Launcher in Persiana").performClick()
            val started = shadowOf(app as Application).nextStartedActivity
            assertEquals(PersianaActivity::class.java.name, started.component?.className)
        }
        ActivityScenario.launch(PersianaActivity::class.java).use { openTheClock() }
    }

    @Test
    fun theThemePreviewOpensReticula() {
        ActivityScenario.launch(ThemePreviewActivity::class.java).use {
            compose.onNodeWithText("Launcher in Reticula").performClick()
            val started = shadowOf(app as Application).nextStartedActivity
            assertEquals(ReticulaActivity::class.java.name, started.component?.className)
        }
        ActivityScenario.launch(ReticulaActivity::class.java).use {
            // Every module is open.
            compose.waitUntil("The page is shown", timeoutMillis = 5_000) {
                compose.waitForIdle()
                compose.onAllNodes(
                    hasText("KOReader is not installed. Get it at koreader.rocks.")
                ).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
