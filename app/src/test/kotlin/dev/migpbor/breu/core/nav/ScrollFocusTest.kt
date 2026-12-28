package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.pageContent
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The focus of a list of 60 rows of 48 dp in a page of 600 dp, frame by frame. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h600dp-mdpi")
class ScrollFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private val scroll = LazyListState()
    private lateinit var focus: ScrollFocus

    /** How often each row was composed and drawn, and its name was. */
    private val composed = IntArray(ROWS)
    private val drawn = IntArray(ROWS)
    private val namesDrawn = IntArray(ROWS)
    private var pageDrawn = 0

    private val closeness = mutableMapOf<Int, () -> Float>()

    private fun closenessOf(row: Int) = closeness.getValue(row)()

    private fun show(motion: Motion = Motion.Subtle) {
        compose.setContent {
            BreuTheme {
                CompositionLocalProvider(LocalMotion provides motion) {
                    BreuPageBackground(Modifier.fillMaxSize()) {
                        focus = rememberScrollFocus(scroll)
                        LazyColumn(
                            state = scroll,
                            modifier = Modifier
                                .padding(start = 60.dp)
                                .pageContent(60.dp)
                                .drawBehind { pageDrawn++ }
                                .followsScroll(focus)
                                .fillMaxSize()
                                .testTag("list")
                        ) {
                            items(ROWS) { row ->
                                SideEffect { composed[row]++ }
                                val closeness = focus.closenessTo(row)
                                SideEffect { this@ScrollFocusTest.closeness[row] = closeness }
                                BasicText(
                                    "Row $row",
                                    Modifier
                                        .fillMaxWidth()
                                        .height(ROW.dp)
                                        .drawBehind { drawn[row]++ }
                                        .largerInFocus(1.5f, { NAME }, 0.dp, upwards = false, closeness)
                                        .drawBehind { namesDrawn[row]++ }
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The middle of the bright part. */
    private fun place() = checkNotNull(focus.mark).let { (it.start + it.endInclusive) / 2 }

    private fun placeOf(row: Int) = scroll.layoutInfo.visibleItemsInfo.first { it.index == row }.offset + ROW / 2f

    private fun assertRests() {
        assertEquals("On the row in focus", placeOf(focus.index), place(), 0.5f)
        assertEquals(1f, closenessOf(focus.index), 0f)
    }

    /** Every frame until nothing moves. */
    private fun eachFrame(frames: Int, check: () -> Unit) = repeat(frames) {
        compose.mainClock.advanceTimeByFrame()
        compose.runOnUiThread(check)
    }

    private fun assertOnScreen() {
        val mark = checkNotNull(focus.mark)
        assertTrue("$mark", mark.start in 0f..600f && mark.endInclusive in 0f..600f)
        assertTrue("$mark is as good as gone", mark.endInclusive - mark.start >= ROW * 0.7f)
    }

    @Test
    fun aDragAndAFlingKeepItOnScreenInEveryFrameAndItEndsOnARow() {
        show()
        compose.mainClock.autoAdvance = false
        val list = compose.onNodeWithTag("list")
        val seen = mutableSetOf(focus.index)
        list.performTouchInput { down(Offset(100f, 550f)) }
        repeat(60) {
            list.performTouchInput { moveBy(Offset(0f, -8f)) }
            compose.runOnUiThread {
                assertOnScreen()
                seen += focus.index
            }
        }
        list.performTouchInput { up() }
        assertEquals("None is skipped", (0..seen.max()).toSet(), seen.toSet())
        assertTrue(seen.max() > 5)

        list.performTouchInput { swipeWithVelocity(Offset(100f, 550f), Offset(100f, 100f), endVelocity = 6000f) }
        eachFrame(300, ::assertOnScreen)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertRests()
    }

    /** The list jumps by a few rows, so that the focus changes once. */
    private fun changeOnce(): List<Float> {
        assertRests()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { scroll.dispatchRawDelta(200f) }
        val places = mutableListOf<Float>()
        eachFrame(12) { places += abs(place() - placeOf(focus.index)) }
        return places
    }

    @Test
    fun itMovesInAtMost120Milliseconds() {
        show()
        val away = changeOnce()
        val moving = away.takeWhile { it > 0.5f }
        assertTrue("It moves, and does not jump: $away", moving.size >= 3)
        assertTrue("$away", moving.size * 16 <= 120)
        assertTrue("Always closer: $away", moving.zipWithNext().all { (one, next) -> next <= one })
        assertRests()
    }

    @Test
    fun withoutMotionItIsThereAtOnce() {
        show(Motion.None)
        assertTrue(changeOnce().all { it < 0.5f })
    }

    @Test
    fun onlyTheNameInFocusIsLargerAndNothingElseMoves() {
        show()
        fun height(row: Int) = compose.onNodeWithText("Row $row").fetchSemanticsNode().boundsInRoot.height
        compose.runOnIdle { scroll.dispatchRawDelta(200f) }
        compose.waitForIdle()
        val row = focus.index
        val rows = scroll.layoutInfo.visibleItemsInfo
        assertTrue(rows.all { it.size == ROW })
        assertTrue(rows.zipWithNext().all { (one, next) -> next.offset - one.offset == ROW })
        assertEquals(1f to 0f, closenessOf(row) to closenessOf(row + 1))
        rows.filter { it.offset >= ROW && it.offset + ROW * 2 < 600 }.forEach {
            assertEquals("Row ${it.index}", if (it.index == row) ROW * 1.5f else ROW * 1f, height(it.index), 0.5f)
        }
    }

    /** Its own layers change, and the page, the rows and the names keep what they drew. */
    @Test
    fun theFocusMovesWithoutDrawingOrComposingAnyRowAgain() {
        show()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { scroll.dispatchRawDelta(200f) }
        compose.mainClock.advanceTimeByFrame()
        val before = listOf(composed.toList(), drawn.toList(), namesDrawn.toList(), listOf(pageDrawn))
        val from = place()
        eachFrame(12) {}
        assertTrue("It moved", place() != from)
        assertEquals(before, listOf(composed.toList(), drawn.toList(), namesDrawn.toList(), listOf(pageDrawn)))
    }

    @Test
    fun nothingRunsWhileTheListIsStill() {
        var reads = 0
        val stops = List(3) { Stop(it, it * ROW, ROW) }
        val still = ScrollFocus(
            mutableStateOf({
                reads++
                ListInView(stops, bottom = 600, count = 3)
            })
        )
        compose.setContent {
            LaunchedEffect(Unit) { still.follow(Motion.Subtle) }
            BasicText("Row", Modifier.drawBehind { still.mark })
        }
        compose.waitForIdle()
        val before = reads
        compose.mainClock.autoAdvance = false
        eachFrame(120) {}
        assertEquals(before, reads)
        compose.mainClock.autoAdvance = true
        // It waits for no frame, or this would never end.
        compose.waitForIdle()
    }

    private companion object {
        const val ROWS = 60
        const val ROW = 48

        /** Leaves room to get larger. */
        const val NAME = 100f
    }
}
