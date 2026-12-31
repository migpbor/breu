package dev.migpbor.breu.modules.apps

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.focus.PauseLength
import dev.migpbor.breu.data.focus.PausedApp
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PauseScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var paused by mutableStateOf(PausedApp(App("com.feed", "com.feed.Main", "Feed"), PauseLength.Medium))
    private var opened = 0
    private var closed = 0

    private fun show(theme: String = "dark", name: String = "Feed") {
        paused = paused.copy(app = paused.app.copy(label = name))
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark") {
                PauseScreen(paused, onOpen = { opened++ }, onClose = { closed++ })
            }
        }
    }

    private fun endPause() {
        paused = paused.copy(isReady = true)
        compose.waitForIdle()
    }

    @Test
    fun goingBackIsReadyAtOnceAndOpeningOnlyAfterThePause() {
        show()
        compose.onNodeWithText("Open").assertIsNotEnabled().performClick()
        assertEquals(0, opened)
        compose.onNodeWithText("Go back").assertIsEnabled().performClick()
        assertEquals(1, closed)
        endPause()
        compose.onNodeWithText("Open").assertIsEnabled().performClick()
        assertEquals(1, opened)
    }

    /** The screen says it as it comes, the button until the end, and its change is read because it is a live region. */
    @Test
    fun screenReadersSayTheWaitAndItsEnd() {
        show()
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Feed: wait 10 seconds to open it")
        ).assertExists()
        val isLive = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        val open = compose.onNodeWithText("Open")
        open.assert(isLive).assert(hasStateDescription("Wait 10 seconds"))
        endPause()
        open.assert(isLive).assert(hasStateDescription("Can be opened now"))
    }

    private fun capture(name: String, theme: String, app: String = "Feed", open: String = "Open") {
        show(theme, app)
        compose.captureScreen("pause_${name}_waiting_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark", marksOne = true)
        endPause()
        compose.captureScreen("pause_${name}_ready_$theme")
        // Whatever the size of the text, it can be reached.
        compose.onNodeWithText(open).performScrollTo().assertIsDisplayed()
    }

    @Test fun dark() = capture("en", "dark")

    @Test fun light() = capture("en", "light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun aLongNameInLargeTextDark() = capture("long_large_text_pt", "dark", LONG_NAME, open = "Abrir")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun aLongNameInLargeTextLight() = capture("long_large_text_pt", "light", LONG_NAME, open = "Abrir")

    private companion object {
        const val LONG_NAME = "Notícias, vídeos e conversas da Cidade Universitária"
    }
}
