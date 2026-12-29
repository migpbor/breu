package dev.migpbor.breu

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The launcher draws the theme of the saved layout. Only Persiana has closed modules, so they tell it from Fresta. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SavedThemeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val file = File(app.filesDir, "layout.json")
    private val closedClock = hasText("Clock") and hasStateDescription("Closed")

    private fun closedClocks() = compose.onAllNodes(closedClock).fetchSemanticsNodes().size

    private fun waitForPersiana() = compose.waitUntil("Persiana is shown", timeoutMillis = 5_000) {
        compose.waitForIdle()
        closedClocks() == 1
    }

    /** Every module is open, so the one in the middle of the page shows its content. */
    private fun waitForFresta() = compose.waitUntil("Fresta is shown", timeoutMillis = 5_000) {
        compose.waitForIdle()
        closedClocks() == 0 &&
            compose.onAllNodes(
                hasText("KOReader is not installed. Get it at koreader.rocks.")
            ).fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodes(hasContentDescription("Page 2 of 3")).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theSavedThemeIsShownAndFollowsAChange() {
        file.writeText(DefaultLayout.copy(themeId = "persiana").toJson())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForPersiana()
            assertTrue(runWithMainThread { app.layoutStore.update { it.copy(themeId = "fresta") } })
            waitForFresta()
        }
        assertEquals(DefaultLayout, Layout.fromJson(file.readText()))
    }

    @Test
    fun anUnknownThemeShowsFresta() {
        val saved = DefaultLayout.copy(themeId = "from_the_future").toJson()
        file.writeText(saved)
        ActivityScenario.launch(MainActivity::class.java).use { waitForFresta() }
        assertEquals(saved, file.readText())
    }

    @Test
    fun aDamagedThemeShowsFrestaWithEveryPage() {
        file.writeText(DefaultLayout.toJson().replace("\"fresta\"", "{\"id\":7}"))
        ActivityScenario.launch(MainActivity::class.java).use { waitForFresta() }
        assertFalse(File(app.filesDir, "layout.json.corrupt").exists())
    }
}
