package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** An empty page, and screens with only their name. The screen is 1560 pixels tall. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class LauncherScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private var current by mutableStateOf<LauncherScreen>(LauncherScreen.Pages(indexOpen = false))
    private val lifecycles = mutableMapOf<String, Lifecycle>()
    private var search: LayoutCoordinates? = null
    private val searchTop
        get() = compose.runOnUiThread { checkNotNull(search).positionInRoot().y }

    private fun show(motion: Motion) {
        compose.setContent {
            CompositionLocalProvider(LocalMotion provides motion) {
                BreuTheme {
                    val pull = rememberSearchPull(isOpen = current == LauncherScreen.Search)
                    LauncherScreens(current, pull) { screen ->
                        val lifecycle = LocalLifecycleOwner.current.lifecycle
                        val name = nameOf(screen)
                        DisposableEffect(Unit) {
                            lifecycles[name] = lifecycle
                            onDispose { lifecycles -= name }
                        }
                        if (screen is LauncherScreen.Pages) {
                            NavigationHost(
                                Layout(pages = listOf(Page("page"))),
                                ModuleRegistry(emptyList()),
                                null,
                                {},
                                {},
                                {},
                                { current = LauncherScreen.Search },
                                searchPull = pull
                            )
                        } else {
                            Box(Modifier.fillMaxSize().onGloballyPositioned { search = it }) {
                                Text(name)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun nameOf(screen: LauncherScreen) = screen.kind.substringAfterLast('$')

    private fun pullUp(by: Float) {
        compose.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -by / 10)) }
        }
        compose.waitForIdle()
    }

    private fun lift() {
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun isThere(name: String) = name in lifecycles

    private fun works(name: String) = lifecycles[name]?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true

    /** Also while the clock of the test stands still. */
    private fun goTo(screen: LauncherScreen) = compose.runOnUiThread {
        current = screen
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun theSearchFollowsASwipeUp() {
        show(Motion.Subtle)
        pullUp(300f)
        val first = searchTop
        assertTrue("$first", first in 1260f..1300f)
        compose.onRoot().performTouchInput { moveBy(Offset(0f, -100f)) }
        compose.waitForIdle()
        assertEquals(first - 100, searchTop, 0f)
        assertTrue("The page still works", works("Pages"))

        lift()
        assertEquals(LauncherScreen.Search, current)
        assertEquals(0f, searchTop)
        compose.onNodeWithText("Search").assertIsDisplayed()
        assertFalse("The page rests below it", works("Pages"))
    }

    @Test
    fun aSwipeUpThatIsTooShortLeavesThePage() {
        show(Motion.Subtle)
        pullUp(60f)
        assertTrue(isThere("Search"))
        lift()
        assertFalse(isThere("Search"))
        assertEquals(LauncherScreen.Pages(indexOpen = false), current)
        assertTrue(works("Pages"))
    }

    /** As Back does while it is still on its way up. */
    @Test
    fun aSearchThatClosesOnItsWayIsGoneAtOnce() {
        show(Motion.Subtle)
        pullUp(300f)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(48)
        goTo(LauncherScreen.Pages(indexOpen = false))
        compose.mainClock.advanceTimeBy(48)
        assertFalse(isThere("Search"))
        assertTrue(works("Pages"))
    }

    @Test
    fun withoutMotionTheSearchWaitsForTheFinger() {
        show(Motion.None)
        pullUp(300f)
        assertFalse(isThere("Search"))
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { up() }
        // The first frame hands the swipe over, and the next one has the whole search.
        repeat(2) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodesWithText("Search").fetchSemanticsNodes()
        }
        compose.onNodeWithText("Search").assertExists()
        assertEquals(0f, searchTop)
    }

    /** Edit mode replaces the pages, so they are there only until the end of the fade. */
    @Test
    fun aScreenFadesInOverThePagesInAtMost120Milliseconds() {
        show(Motion.Subtle)
        compose.mainClock.autoAdvance = false
        goTo(LauncherScreen.Edit)
        compose.mainClock.advanceTimeBy(64)
        assertTrue("The page is below", isThere("Pages"))
        assertFalse("It no longer works", works("Pages"))
        compose.mainClock.advanceTimeBy(80)
        assertFalse(isThere("Pages"))
        compose.onNodeWithText("Edit").assertExists()

        goTo(LauncherScreen.Pages(indexOpen = false))
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        assertFalse("The page is back at once", isThere("Edit"))
        assertTrue(works("Pages"))
    }

    @Test
    fun withoutMotionAScreenIsThereAtOnce() {
        show(Motion.None)
        compose.mainClock.autoAdvance = false
        goTo(LauncherScreen.Edit)
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        assertFalse(isThere("Pages"))
        compose.onNodeWithText("Edit").assertExists()
    }

    @Test
    fun thePagesStayReadyBelowTheSettings() {
        show(Motion.Subtle)
        val pages = lifecycles["Pages"]
        goTo(LauncherScreen.Settings)
        compose.waitForIdle()
        assertEquals("Ready, and at rest", Lifecycle.State.CREATED, lifecycles["Pages"]?.currentState)
        goTo(LauncherScreen.Pages(indexOpen = false))
        compose.waitForIdle()
        assertTrue("The same pages", pages === lifecycles["Pages"] && works("Pages"))
    }
}
