package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Three pages with one module each, 360 dp wide at two pixels per dp. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PageMotionTest {
    @get:Rule
    val compose = createComposeRule()

    /** The modules that are reading now, and how often each one began to. */
    private val reading = mutableSetOf<String>()
    private val reads = mutableListOf<String>()
    private var draws = 0

    /** What every read waits for. */
    private var answer = CompletableDeferred(Unit)

    /** What the reads of one module wait for instead. */
    private val ownAnswers = mutableMapOf<String, CompletableDeferred<Unit>>()

    private inner class ReadingModule(override val id: String) : BreuModule {
        override val name = R.string.clock
        override val description = R.string.clock
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6), default = ModuleSize(6))
        override val permissions = emptySet<String>()
        private val content = LastKnown<String>(
            flow {
                reads += id
                reading += id
                try {
                    (ownAnswers[id] ?: answer).await()
                    emit("Text of $id")
                    awaitCancellation()
                } finally {
                    reading -= id
                }
            }
        )

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) {
            val text = content.value() ?: return Loading(modifier)
            Text(text, modifier.fillMaxHeight().drawBehind { draws++ })
        }
    }

    private val registry = ModuleRegistry(listOf("one", "two", "three", "below").map(::ReadingModule))
    private val layout = Layout(
        pages = listOf("one", "two", "three").map { Page(it, modules = listOf(ModuleInstance(it, it))) }
    )
    private var pageId by mutableStateOf<String?>(null)
    private var motion by mutableStateOf(Motion.Subtle)
    private lateinit var touch: ViewConfiguration
    private var frames = 0

    private fun show(layout: Layout = this.layout, direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            val view = LocalView.current
            touch = LocalViewConfiguration.current
            DisposableEffect(view) {
                view.viewTreeObserver.addOnDrawListener { frames++ }
                onDispose {}
            }
            CompositionLocalProvider(LocalMotion provides motion, LocalLayoutDirection provides direction) {
                BreuTheme { NavigationHost(layout, registry, pageId, { pageId = it }, {}, {}, {}) }
            }
        }
        compose.waitForIdle()
    }

    private fun left(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().left.value

    /** The finger goes down in the middle, at [y] of the height, and moves by [x] pixels without being lifted. */
    private fun drag(x: Float, y: Float = 0.6f) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * y))
            repeat(10) { moveBy(Offset(x / 10, 0f)) }
        }
        compose.waitForIdle()
    }

    private fun lift() {
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun thePageAndTheNextOneMoveWithTheFinger() {
        show()
        val start = left("Text of one")
        drag(-200f)
        // Two pixels per dp, without what the finger moves before it counts as a swipe.
        val moved = (200 - touch.touchSlop) / 2
        assertEquals(start - moved, left("Text of one"), 1f)
        assertEquals(start - moved + 360, left("Text of two"), 1f)

        compose.onRoot().performTouchInput { moveBy(Offset(-100f, 0f)) }
        assertEquals(start - moved - 50, left("Text of one"), 1f)
        assertEquals("Only lifting the finger changes the page", null, pageId)
        lift()
        assertEquals("two", pageId)
        assertEquals(start, left("Text of two"), 0f)
        compose.onNodeWithText("Text of one").assertDoesNotExist()
    }

    @Test
    fun aSwipeThatIsTooShortGoesBack() {
        show()
        val start = left("Text of one")
        drag(-60f)
        assertTrue(left("Text of one") < start)
        lift()
        assertEquals(null to start, pageId to left("Text of one"))
        compose.onNodeWithText("Text of two").assertDoesNotExist()

        // Also when the finger went far and came back.
        drag(-300f)
        compose.onRoot().performTouchInput { repeat(10) { moveBy(Offset(28f, 0f)) } }
        lift()
        assertEquals(null to start, pageId to left("Text of one"))
    }

    @Test
    fun aCancelledSwipeGoesBack() {
        show()
        val start = left("Text of one")
        drag(-300f)
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        assertEquals(null to start, pageId to left("Text of one"))
    }

    @Test
    fun nothingMovesPastTheFirstPage() {
        show()
        val start = left("Text of one")
        drag(300f)
        assertEquals(start, left("Text of one"), 0f)
        lift()
        assertEquals(null, pageId)
    }

    @Test
    fun theFingerMovesThePageTheOtherWayInRightToLeftLanguages() {
        show(direction = LayoutDirection.Rtl)
        val start = left("Text of one")
        drag(200f)
        assertTrue(left("Text of one") > start)
        assertTrue(left("Text of two") < start)
        lift()
        assertEquals("two", pageId)
    }

    @Test
    fun thePageSettlesInAtMost200Milliseconds() {
        show()
        val start = left("Text of one")
        drag(-100f)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(64)
        assertTrue("It is still on its way", left("Text of two") > start)
        compose.mainClock.advanceTimeBy(136)
        assertEquals(start, left("Text of two"), 0f)
    }

    @Test
    fun aQuickSecondSwipeCountsToo() {
        show()
        compose.mainClock.autoAdvance = false
        repeat(2) {
            compose.onRoot().performTouchInput {
                down(center)
                repeat(5) { moveBy(Offset(-40f, 0f)) }
                up()
            }
            compose.mainClock.advanceTimeBy(48)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("three", pageId)
        compose.onNodeWithText("Text of three").assertIsDisplayed()
    }

    /** The finger is lifted further on than its last move, as in a fast swipe, so the page did not follow it yet. */
    private fun liftAfter(x: Float) {
        compose.onRoot().performTouchInput {
            updatePointerBy(0, Offset(x, 0f))
            up()
        }
    }

    @Test
    fun aSwipeThatTurnsSidewaysOnlyAsItIsLiftedSettlesOnTheNextPage() {
        show()
        val start = left("Text of one")
        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-40f, -50f))
        }
        compose.waitForIdle()
        assertEquals("It went further up so far", start, left("Text of one"), 0f)

        compose.mainClock.autoAdvance = false
        liftAfter(-200f)
        compose.mainClock.advanceTimeBy(64)
        assertTrue("It is on its way", left("Text of two") in start + 1..start + 359)
        compose.mainClock.advanceTimeBy(136)
        assertEquals("two" to start, pageId to left("Text of two"))
        compose.onNodeWithText("Text of one").assertDoesNotExist()
    }

    /** Towards the next module of the stack first, and then past where it began, where the stack has no module. */
    @Test
    fun aSwipeOnAStackThatTurnsAroundAsItIsLiftedSettlesOnThePage() {
        val stacked = listOf("one", "two").map { ModuleInstance(it, it, size = ModuleSize(6), stack = "stack") }
        show(Layout(pages = listOf(layout.pages.last(), Page("stack", modules = stacked))))
        val start = left("Text of three")
        pageId = "stack"
        compose.waitForIdle()
        drag(-40f, y = 0.1f)
        assertEquals(start, left("Text of one"), 0f)
        liftAfter(300f)
        compose.waitForIdle()
        assertEquals("three" to start, pageId to left("Text of three"))
        compose.onNodeWithText("Text of one").assertDoesNotExist()
    }

    /** The first of the modules of a stack is above one that is alone. The stack ends at 0.2 of the height. */
    @Test
    fun aSwipeOnAStackMovesThePageOnlyAfterTheLastModule() {
        val stacked = listOf("one", "two").map { ModuleInstance(it, it, size = ModuleSize(6), stack = "stack") }
        val page = Page("stack", modules = stacked + ModuleInstance("below", "below", size = ModuleSize(6)))
        show(Layout(pages = listOf(page, layout.pages.last())))
        val start = left("Text of below")
        drag(-300f, y = 0.1f)
        assertEquals(start, left("Text of below"), 0f)
        lift()
        compose.onNodeWithText("Text of two").assertIsDisplayed()
        assertEquals(null, pageId)

        drag(-300f, y = 0.1f)
        assertTrue(left("Text of below") < start)
        lift()
        assertEquals("three", pageId)
    }

    @Test
    fun withoutMotionThePageWaitsForTheFingerAndChangesAtOnce() {
        motion = Motion.None
        show()
        val start = left("Text of one")
        drag(-300f)
        assertEquals(start, left("Text of one"), 0f)
        compose.onNodeWithText("Text of two").assertDoesNotExist()

        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { up() }
        // On every frame a page is exactly in its place. One that moves would still be on its way after the last.
        repeat(5) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Text of", substring = true)).fetchSemanticsNodes().forEach {
                assertEquals(start * 2, it.boundsInRoot.left, 0f)
            }
        }
        assertEquals("two" to start, pageId to left("Text of two"))
        compose.onNodeWithText("Text of one").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        assertEquals(start, left("Text of two"), 0f)
    }

    @Test
    fun aPageBesideTheOneOnScreenIsReadyAndReadsNothing() {
        show()
        assertEquals(listOf("one"), reads)
        drag(-200f)
        assertEquals("The one that comes in reads", setOf("one", "two"), reading)
        lift()
        assertEquals(setOf("two"), reading)
        assertEquals("Never the one after it", listOf("one", "two"), reads)
    }

    /** What was read before is on the page while the new answer is on its way. */
    @Test
    fun aPageThatComesBackIsWholeAtOnce() {
        show()
        pageId = "two"
        compose.waitForIdle()
        answer = CompletableDeferred()
        drag(200f)
        compose.onNodeWithText("Text of one").assertIsDisplayed()
        assertEquals(listOf("one", "two", "one"), reads)
    }

    @Test
    fun aModuleKeepsItsPlaceWhileItIsReadForTheFirstTime() {
        val page = Page("page", modules = listOf("one", "below").map { ModuleInstance(it, it, size = ModuleSize(6)) })
        val slow = CompletableDeferred<Unit>()
        ownAnswers["one"] = slow
        show(Layout(pages = listOf(page)))
        fun top() = compose.onNodeWithText("Text of below").getUnclippedBoundsInRoot().top.value
        compose.onNodeWithText("Text of one").assertDoesNotExist()
        val whileLoading = top()
        // Two lines of ten in 780 dp, with a gap of 16 dp after each.
        assertEquals((780 + 16) / 10f * 2, whileLoading, 1f)

        compose.runOnIdle { slow.complete(Unit) }
        compose.onNodeWithText("Text of one").assertIsDisplayed()
        assertEquals(whileLoading, top(), 0f)
    }

    @Test
    fun nothingIsDrawnWhileNobodyTouchesTheScreen() {
        show()
        drag(-300f)
        lift()
        val before = Triple(draws, frames, reads.size)
        assertTrue("The page was drawn", draws > 0 && frames > 0)
        compose.mainClock.advanceTimeBy(60_000)
        compose.waitForIdle()
        assertEquals(before, Triple(draws, frames, reads.size))
    }
}
