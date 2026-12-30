package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.screenImage
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class LettersVariantsTest {
    @get:Rule
    val compose = createComposeRule()

    private val letters = listOf("#") + ('A'..'Z').map { it.toString() }

    private fun place(count: Int, chosen: Int, spacing: Dp = 24.dp) =
        LettersPlace(letters.take(count), chosen, spacing, right = true, reach = 24.dp)

    /** With 25 dp for each letter, as the drawing has. */
    @Test
    fun withRoomTheLettersAreWhereTheDrawingHasThem() {
        val circles = LetterCircles(place(24, chosen = 12, spacing = 25.dp), height = 780.dp, line = 16.dp, 1f)
        val chosen = circles.near.single { it.index == 12 }
        val drawn = circles.near.associate {
            it.index - 12 to listOf(it.center - chosen.center, it.size, it.fromEdge).map(Dp::value)
        }
        assertEquals(
            mapOf(
                -3 to listOf(-119f, 18f, 22f),
                -2 to listOf(-92f, 26f, 36f),
                -1 to listOf(-55f, 40f, 58f),
                0 to listOf(0f, 68f, 76f),
                1 to listOf(55f, 40f, 58f),
                2 to listOf(92f, 26f, 36f),
                3 to listOf(119f, 18f, 22f)
            ),
            drawn.toSortedMap()
        )
        assertEquals("The finger is on it", 390f + 0.5f * 25, chosen.center.value, 0.01f)
        assertEquals((0..8).toList() + (16..23), circles.far.map { it.index }.sorted())
        assertEquals("Q", 140.5f, (circles.far.single { it.index == 16 }.center - chosen.center).value, 0.01f)
    }

    /** Whatever the number of letters, the one under the finger, the height and the size of the text. */
    @Test
    fun everythingIsWholeOnTheScreenAndNothingIsOverAnother() {
        for (height in listOf(260.dp, 340.dp, 500.dp, 680.dp, 740.dp)) {
            for (textScale in listOf(0.85f, 1f, 1.3f, 2f)) {
                val line = 16.dp * textScale
                for (count in 1..letters.size) {
                    for (chosen in 0 until count) {
                        val case = "$height, $textScale, $chosen of $count"
                        val spacing = minOf(height / count, 24.dp)
                        val circles = LetterCircles(place(count, chosen, spacing), height, line, textScale)
                        val shown =
                            circles.near.map { Triple(it.index, it.center - it.size / 2, it.center + it.size / 2) } +
                                circles.far.map { Triple(it.index, it.center - line / 2, it.center + line / 2) }
                        assertEquals(case, minOf(chosen, 3) + minOf(count - 1 - chosen, 3) + 1, circles.near.size)
                        val inOrder = shown.sortedBy { it.first }
                        assertEquals(case, inOrder.map { it.first }.distinct(), inOrder.map { it.first })
                        assertTrue("$case: $inOrder", inOrder.first().second.value >= -0.01f)
                        assertTrue("$case: $inOrder", inOrder.last().third.value <= height.value + 0.01f)
                        inOrder.zipWithNext { one, next ->
                            assertTrue("$case: $one, $next", one.third.value <= next.second.value + 0.01f)
                        }
                    }
                }
            }
        }
    }

    /** On the screens that people use, so that the circle stays beside the finger. */
    @Test
    fun theCircleIsNeverFarFromTheFinger() {
        for (chosen in letters.indices) {
            val circle = LetterCircles(place(27, chosen), 680.dp, 16.dp, 1f).near.single { it.index == chosen }
            val finger = 16.dp + 24.dp * (chosen + 0.5f)
            assertTrue("$chosen", abs((circle.center - finger).value) < circle.size.value / 2)
        }
    }

    @Test
    fun everyLetterHasAFormOfItsOwnInDots() {
        val forms = letters.associateWith { checkNotNull(letterGlyphOf(it)) }
        assertEquals(letters.size, forms.values.map { it.dots.toSet() }.distinct().size)
        forms.forEach { (letter, form) ->
            assertEquals(letter, 5, form.columns)
            assertEquals(letter, 0..6, form.dots.minOf { it.second }..form.dots.maxOf { it.second })
            assertTrue(letter, form.dots.all { it.first in 0..4 })
        }
        assertNull(letterGlyphOf("Ж"))
    }

    /** Read back from the screen, and by a screen reader as a heading. */
    private fun assertLetters(theme: String) {
        var letter by mutableStateOf("#")
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Reticula) {
                BreuScreen(Modifier.fillMaxSize()) { Box { BreuLetterInFocus(letter, spoken = "Letter $letter") } }
            }
        }
        val ink = (if (theme == "dark") Reticula.dark else Reticula.paper).text.toArgb()
        for (next in letters) {
            letter = next
            compose.waitForIdle()
            val image = compose.screenImage()
            // 14 dp from one dot to the next, and the letter begins in the second row.
            val dots = (0 until 7).flatMap { y -> (0 until 13).map { it to y } }
                .filter { (x, y) -> image.getPixel(14 + x * 28, 14 + (y + 1) * 28) == ink }
            image.recycle()
            assertEquals(next, letterGlyphOf(next)?.dots?.toSet(), dots.toSet())
            val node = compose.onNodeWithContentDescription("Letter $next").assert(isHeading()).fetchSemanticsNode()
            assertFalse(SemanticsProperties.Text in node.config)
        }
    }

    @Test fun theDotsOfEachLetterDark() = assertLetters("dark")

    @Test fun theDotsOfEachLetterLight() = assertLetters("light")

    /** At rest above a list, and with the finger there. The last picture has a letter of another script. */
    private fun capture(variant: LettersVariant, theme: String) {
        var shown by mutableStateOf(letters.drop(1))
        var chosen by mutableStateOf(0)
        var right by mutableStateOf(true)
        compose.setContent {
            BreuTheme(
                darkTheme = theme == "dark",
                theme = Reticula.copy(slots = Reticula.slots.copy(letters = variant.id))
            ) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Box {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            BreuLetterInFocus(shown[chosen], spoken = shown[chosen], besideLeftEdge = !right)
                        }
                        BreuLetters(
                            LettersPlace(shown, chosen, spacing = 24.dp, right, reach = 24.dp),
                            openSlat = { null },
                            Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        for ((name, index) in listOf("first" to 0, "middle" to 12, "last" to 25)) {
            chosen = index
            compose.captureScreen("slot_letters_${variant.id}_${name}_$theme")
        }
        right = false
        compose.captureScreen("slot_letters_${variant.id}_left_$theme")
        shown = listOf("Д", "Ж", "Я")
        chosen = 1
        compose.onNodeWithTag("letter beside the finger").assertExists()
        compose.captureScreen("slot_letters_${variant.id}_other_script_$theme")
    }

    @Test fun textDark() = capture(TextLetters, "dark")

    @Test fun textLight() = capture(TextLetters, "light")

    @Test fun dotsDark() = capture(DotLetters, "dark")

    @Test fun dotsLight() = capture(DotLetters, "light")

    @Test
    @Config(qualifiers = "w320dp-h400dp", fontScale = 2f)
    fun dotsOnASmallScreenWithLargeText() {
        compose.setContent {
            BreuTheme(theme = Reticula) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Box {
                        BreuLetterInFocus("M", spoken = "M")
                        BreuLetters(
                            LettersPlace(letters, chosen = 13, spacing = 400.dp / 27, right = true, reach = 24.dp),
                            openSlat = { null },
                            Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        compose.captureScreen("slot_letters_dots_small_screen_large_text_dark")
    }
}
