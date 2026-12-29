package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.screenImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h700dp-xhdpi")
class DotNumbersTest {
    @get:Rule
    val compose = createComposeRule()

    private var shown by mutableStateOf<@Composable () -> Unit>({})

    private fun show(theme: String = "dark", look: Theme = Reticula) = compose.setContent {
        BreuTheme(darkTheme = theme == "dark", theme = look) {
            BreuScreen(Modifier.fillMaxSize()) {
                Box(Modifier.padding(BreuTheme.spacing.large)) { shown() }
            }
        }
    }

    /** The dots that are in the color of the text at the middle of each part of [place], as rows of # and dots. */
    private fun Bitmap.read(place: Rect, columns: Int, rows: Int, ink: Int): List<String> {
        val step = place.height / rows
        return List(rows) { row ->
            (0 until columns).joinToString("") { column ->
                val x = place.left + (column + 0.5f) * step
                val y = place.top + (row + 0.5f) * step
                if (getPixel(x.toInt(), y.toInt()) == ink) "#" else "."
            }
        }
    }

    private fun Glyph.rows() = List(7) { y ->
        (0 until columns).joinToString("") { x -> if (x to y in dots) "#" else "." }
    }

    /** The one whose dots are these, whatever the test expects to find. */
    private fun charOf(rows: List<String>): Char = "0123456789%".singleOrNull { glyphOf(it)?.rows() == rows } ?: '?'

    @Test
    fun everyDigitHasItsOwnFormInEveryScriptAndALetterHasNone() {
        val forms = "0123456789%".map { checkNotNull(glyphOf(it)).rows() }
        assertEquals(forms, forms.distinct())
        assertEquals("०१२३४५६७८९".map { glyphOf(it)?.rows() }, forms.dropLast(1))
        assertNull(glyphOf('R'))
    }

    private fun assertPercentagesAreRead(theme: String) {
        show(theme)
        val ink = (if (theme == "dark") Reticula.dark else Reticula.paper).text.toArgb()
        for (number in listOf("0%", "1%", "50%", "99%", "100%", "23%", "46%", "78%")) {
            shown = { BreuNumber(number, spoken = "$number read") }
            val place = compose.onNodeWithText("$number read").fetchSemanticsNode().boundsInRoot
            val columns = number.length * 6 - 1
            assertEquals("Nothing is cut", place.height / 7 * columns, place.width, 2f)
            val dots = compose.screenImage().read(place, columns, rows = 7, ink)
            val read = number.indices.map { index -> charOf(dots.map { it.substring(index * 6, index * 6 + 5) }) }
            assertEquals(number, read.joinToString(""))
        }
    }

    @Test fun percentagesAreReadDark() = assertPercentagesAreRead("dark")

    @Test fun percentagesAreReadLight() = assertPercentagesAreRead("light")

    private fun assertTimesAreRead(theme: String) {
        show(theme)
        val ink = (if (theme == "dark") Reticula.dark else Reticula.paper).text.toArgb()
        // The width of the page and of half of it.
        for (width in listOf(312.dp, 148.dp)) {
            for (time in listOf("01:23", "14:56", "17:48", "19:30")) {
                shown = { BreuTime(time, Modifier.width(width)) }
                val place = compose.onNodeWithText(time).fetchSemanticsNode().boundsInRoot
                val dots = compose.screenImage().read(place, columns = 26, rows = 11, ink).drop(1)
                val starts = listOf(0, 6, 14, 20)
                val read = starts.map { start -> charOf(dots.take(7).map { it.substring(start, start + 5) }) }
                assertEquals("$width", time.filter { it != ':' }, read.joinToString(""))
                assertEquals("..#.#..", dots.take(7).joinToString("") { it.substring(12, 13) })
                assertTrue("Nothing is bright below", dots.drop(7).none { '#' in it })
            }
        }
    }

    @Test fun timesAreReadDark() = assertTimesAreRead("dark")

    @Test fun timesAreReadLight() = assertTimesAreRead("light")

    private fun grid(time: String, period: String = "", width: Float = 312f, height: Float = Float.POSITIVE_INFINITY) =
        time.indexOf(period).let {
            val place = if (period.isEmpty()) IntRange.EMPTY else it until it + period.length
            TimeGrid(time, place, periodWidth = if (period.isEmpty()) 0f else 1.5f, width, height)
        }

    private fun TimeGrid.bright() =
        (0 until rows).flatMap { row -> (0 until columns).filter { isBright(it, row) }.map { it to row } }

    @Test
    fun theDigitsKeepTheirSizeAtTenAndNeverCoverTheDayPeriod() {
        assertEquals(12f, grid("21:47").pitch)
        assertEquals(grid("21:47").pitch, grid("9:47").pitch)
        for ((one, two, period) in listOf(
            Triple("9:47 PM", "10:47 PM", "PM"),
            Triple("오후 9:47", "오후 10:47", "오후")
        )) {
            val grids = listOf(grid(one, period), grid(two, period))
            assertEquals(grids[0].pitch, grids[1].pitch)
            grids.forEach { grid ->
                val dots = grid.bright()
                assertTrue(dots.isNotEmpty() && dots.none { (column, row) -> grid.isPeriod(column, row) })
                assertTrue((grid.periodColumn + 1.5f * 2.2f) * grid.pitch <= 312f)
            }
            assertEquals("As many dots as in the 24 hours", grid("10:47").bright().size, grids[1].bright().size)
        }
    }

    @Test
    fun theMarkIsTheOneOfTheLanguageAndTheDigitsOfAnyScriptAreDrawn() {
        assertEquals(grid("21:47").bright(), grid("٢١:٤٧").bright())
        assertTrue(grid("21:47").bright() != grid("21.47").bright())
        assertEquals(grid("21:47").bright(), grid("21 h 47").bright())
    }

    /** The rows below the digits go first, and then the digits themselves get smaller. */
    @Test
    fun aLowPlaceHasFewerRowsAndThenSmallerDigits() {
        assertEquals(listOf(11, 10, 8, 7), listOf(132f, 131f, 96f, 84f).map { grid("21:47", height = it).rows })
        assertEquals(listOf(12f, 12f, 6f), listOf(132f, 84f, 42f).map { grid("21:47", height = it).pitch })
        assertEquals("The grid still has the whole width", 52, grid("21:47", height = 42f).columns)
    }

    @Test
    fun aWordInThePlaceOfAPercentageIsText() {
        show()
        shown = { BreuNumber("Read", spoken = "Read") }
        val dark = Reticula.dark.text.toArgb()
        compose.onAllNodesWithText("Read", useUnmergedTree = true).assertCountEquals(1)
        val place = compose.onNodeWithText("Read").fetchSemanticsNode()
        assertEquals("Read", place.config[SemanticsProperties.Text].single().text)
        val image = compose.screenImage()
        val bright = (place.boundsInRoot.left.toInt() until place.boundsInRoot.right.toInt()).any { x ->
            (place.boundsInRoot.top.toInt() until place.boundsInRoot.bottom.toInt()).any {
                image.getPixel(x, it) == dark
            }
        }
        assertTrue(bright)
    }

    private fun capture(variant: NumbersVariant, theme: String) {
        show(theme, Reticula.copy(slots = Reticula.slots.copy(numbers = variant.id)))
        shown = {
            Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
                BreuTime("21:47")
                BreuTime("9:47 PM", dayPeriod = 5..6)
                BreuTime("10:35", Modifier.width(148.dp))
                listOf("1%", "50%", "99%", "100%", "Read").forEach { BreuNumber(it, it) }
            }
        }
        compose.captureScreen("slot_numbers_${variant.id}_$theme")
    }

    @Test fun textDark() = capture(TextNumbers, "dark")

    @Test fun textLight() = capture(TextNumbers, "light")

    @Test fun dotsDark() = capture(DotNumbers, "dark")

    @Test fun dotsLight() = capture(DotNumbers, "light")
}
