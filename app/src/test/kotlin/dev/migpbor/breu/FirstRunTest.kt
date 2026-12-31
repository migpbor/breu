package dev.migpbor.breu

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import java.io.File
import kotlinx.coroutines.flow.first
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

/** The setup of a new install, in the real app. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class FirstRunTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<UiTestApplication>()
    private val layoutFile = File(app.filesDir, "layout.json")

    @Before
    fun nothingWasEverSaved() {
        assertTrue(app.firstRunFile.delete())
        assertEquals(emptyList<String>(), app.filesDir.list().orEmpty().toList())
    }

    private fun start(block: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use(block)

    private fun savedLayout() = runWithMainThread { app.layoutStore.layout.first() }

    private fun waitFor(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun isThere(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitForThemes() = waitFor(THEMES) { isThere(THEMES) }

    private fun waitForNavigation() = waitFor(NAVIGATION) { isThere(NAVIGATION) && !isThere(THEMES) }

    private fun waitForPages() = waitFor("The start page") {
        compose.onAllNodesWithContentDescription("Page 2 of 3").fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertNoSetup() = listOf(THEMES, NAVIGATION, "Skip").forEach { assertFalse(it, isThere(it)) }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
    }

    private fun choose(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun block(file: File) = File(file.path + ".tmp").also {
        assertTrue(it.mkdirs())
        File(it, "blocker").writeText("")
    }

    @Test
    fun skippingAtOnceGivesTheDefaultLayoutAndNeverAsksAgain() {
        start {
            waitForThemes()
            compose.onNodeWithText("Dark").assertIsSelected()
            compose.onNodeWithText("Fresta").performScrollTo().assertIsSelected()
            tap("Skip")
            waitForPages()
            assertNoSetup()
        }
        assertEquals(DefaultLayout, Layout.fromJson(layoutFile.readText()))
        start {
            waitForPages()
            assertNoSetup()
        }
    }

    @Test
    fun goingThroughWithoutChoosingChangesNothing() {
        start {
            waitForThemes()
            tap("Next")
            waitForNavigation()
            compose.onNodeWithText("Swipeable pages").assertIsSelected()
            compose.onNodeWithText("Skip").assertIsDisplayed()
            tap("Done")
            waitForPages()
        }
        assertEquals(DefaultLayout, Layout.fromJson(layoutFile.readText()))
    }

    @Test
    fun skippingKeepsWhatWasChosenSoFar() {
        start {
            waitForThemes()
            choose("Paper")
            choose("Persiana")
            tap("Next")
            waitForNavigation()
            tap("Bottom tabs")
            waitFor("The choice") { savedLayout().navigation == NavigationStyle.Tabs }
            compose.onNodeWithText("Bottom tabs").assertIsSelected()
            tap("Skip")
            waitFor("The tabs") { isThere("Everyday") && !isThere(NAVIGATION) }
        }
        val chosen = DefaultLayout.copy(
            theme = ThemeStyle.Light,
            themeId = "persiana",
            navigation = NavigationStyle.Tabs
        )
        assertEquals(chosen, Layout.fromJson(layoutFile.readText()))
    }

    @Test
    fun backLeadsToTheStepBeforeAndHomeLeavesTheSetupOpen() {
        start { scenario ->
            val back = { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            waitForThemes()
            tap("Next")
            waitForNavigation()
            back()
            waitForThemes()
            back()
            scenario.onActivity {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, home)
            }
            compose.waitForIdle()
            compose.onNodeWithText(THEMES).assertIsDisplayed()
        }
    }

    /** The files are what a start finds after Android closed Breu. `FirstRunSourceTest` writes them the same way. */
    @Test
    fun aRestartInTheMiddleGoesOnWhereItStopped() {
        val chosen = DefaultLayout.copy(themeId = "reticula")
        layoutFile.writeText(chosen.toJson())
        app.firstRunFile.writeText("""{"step":"Navigation","isOver":false}""")
        start { scenario ->
            waitForNavigation()
            scenario.recreate()
            waitForNavigation()
            tap("Done")
            waitForPages()
        }
        assertEquals(chosen, Layout.fromJson(layoutFile.readText()))
        assertEquals("""{"step":null,"isOver":true}""", app.firstRunFile.readText())
    }

    @Test
    fun anUpdateWithoutASavedLayoutShowsNoSetup() {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply {
            firstInstallTime = 1_000
            lastUpdateTime = 2_000
        }
        File(app.filesDir, "profileInstalled").writeText("")
        start {
            // The screen may give the modules other sizes.
            val before = EarlierDefaultLayout.pages.map { page -> page.id to page.modules.map { it.id } }
            assertEquals(before, savedLayout().pages.map { page -> page.id to page.modules.map { it.id } })
            waitFor("The page of before") {
                compose.onAllNodesWithContentDescription(
                    "Page 1 of",
                    substring = true
                ).fetchSemanticsNodes().isNotEmpty()
            }
            assertNoSetup()
        }
        assertFalse(app.firstRunFile.exists())
    }

    /** The file of the setup itself must not make a new install look like an old one. */
    @Test
    fun anUpdateBeforeTheFirstStartIsStillANewInstall() {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply {
            firstInstallTime = 1_000
            lastUpdateTime = 2_000
        }
        start {
            waitForThemes()
            assertEquals(DefaultLayout, savedLayout())
        }
    }

    @Test
    fun aSavedLayoutShowsNoSetup() {
        layoutFile.writeText(DefaultLayout.toJson())
        start {
            waitForPages()
            assertNoSetup()
        }
        assertFalse(app.firstRunFile.exists())
        assertEquals(DefaultLayout.toJson(), layoutFile.readText())
    }

    @Test
    fun aDamagedLayoutShowsNoSetupAndEndsOneThatWasOpen() {
        layoutFile.writeText("{")
        app.firstRunFile.writeText("""{"step":"Navigation"}""")
        start {
            waitForPages()
            assertNoSetup()
        }
        assertEquals("""{"step":null,"isOver":true}""", app.firstRunFile.readText())
    }

    @Test
    fun aChoiceThatIsNotSavedSaysSoAndTheSetupGoesOn() {
        start {
            waitForThemes()
            waitFor("The first layout") { layoutFile.exists() }
            val blocked = listOf(layoutFile, app.firstRunFile).map(::block)
            choose("Paper")
            waitFor(NOT_SAVED) { isThere(NOT_SAVED) }
            compose.onNodeWithText("Dark").performScrollTo().assertIsSelected()
            tap("Next")
            waitForNavigation()
            tap("Skip")
            waitForPages()
            blocked.forEach { assertTrue(it.deleteRecursively()) }
        }
        assertEquals(DefaultLayout, Layout.fromJson(layoutFile.readText()))
    }

    private companion object {
        const val THEMES = "Choose a theme"
        const val NAVIGATION = "Choose how to change pages"
        const val NOT_SAVED = "The change could not be saved. Try again."
    }
}
