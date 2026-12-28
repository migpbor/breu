package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MarkContrastTest {
    private val levels = 0..255 step 15
    private val colors = levels.flatMap { r -> levels.flatMap { g -> levels.map { b -> Color(r, g, b) } } }
    private val pages = BuiltInThemes.flatMap { listOf(it.dark.background, it.paper.background) }.distinct()
    private val inGray = ColorPolicy(inColor = emptySet())

    private fun Color.channels() = toArgb().let { listOf(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }

    private fun Color.hue() = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }[0]

    @Test
    fun everyColorReachesTheContrastOnEveryPageAndKeepsItsHue() {
        assertEquals("Dark and paper", 2, pages.size)
        for (page in pages) {
            for (color in colors) {
                val seen = color.seenOn(page)
                val case = "$color on $page is $seen"
                assertTrue(case, contrast(seen, page) >= 3f)
                if (contrast(color, page) >= 3f) assertEquals(case, color, seen)
                val (before, after) = listOf(color, seen).map { it.channels().max() - it.channels().min() }
                if (before == 0) {
                    assertEquals(case, 0, after)
                } else {
                    // A channel is a whole number, which moves the hue more the less colorful the color is.
                    val away = abs(color.hue() - seen.hue()).let { min(it, 360 - it) }
                    assertTrue("$case, $away degrees away", after > 0 && away <= 60f / after + 0.1f)
                }
            }
        }
    }

    @Test
    fun theGrayscaleOptionReachesTheContrastWithoutColor() {
        for (page in pages) {
            for (color in colors) {
                val seen = inGray.flatColor(ColorContent.AppMarker, color).seenOn(page)
                assertTrue("$color on $page is $seen", contrast(seen, page) >= 3f)
                assertEquals("$color on $page is $seen", 1, seen.channels().distinct().size)
            }
        }
    }

    /** A color that has to change stops close to the limit, and does not go to white or black. */
    @Test
    fun aColorChangesNoMoreThanItMust() {
        for (page in pages) {
            for (color in colors.filter { contrast(it, page) < 3f }) {
                val seen = color.seenOn(page)
                assertTrue("$color on $page is $seen", contrast(seen, page) < 3.15f)
            }
        }
    }
}
