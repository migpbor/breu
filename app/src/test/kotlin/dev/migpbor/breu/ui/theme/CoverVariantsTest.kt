package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class CoverVariantsTest {
    @get:Rule
    val compose = createComposeRule()

    private val inGray = ColorPolicy(inColor = emptySet())

    private fun flat(vararg colors: Long) = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).also { image ->
        val canvas = Canvas(image)
        colors.forEachIndexed { index, color ->
            val part = 60f / colors.size
            canvas.drawRect(0f, index * part, 40f, (index + 1) * part, Paint().apply { this.color = color.toInt() })
        }
    }

    private fun look(theme: Theme.() -> Grays, inColor: Boolean = true) =
        HalftoneLook(columns = 4, rows = 6, pitch = 12, background = Reticula.theme().background, inColor = inColor)

    /** How many pixels the dot of a part has, and the color of its middle. */
    private fun Bitmap.dot(column: Int, row: Int): Pair<Int, Color> {
        val pixels = IntArray(12 * 12).also { getPixels(it, 0, 12, column * 12, row * 12, 12, 12) }
        return pixels.count { it ushr 24 > 127 } to Color(pixels[6 * 12 + 6])
    }

    @Test
    fun aDotIsLargerTheFurtherItsPartIsFromThePage() {
        val cover = flat(0xFF000000, 0xFF404040, 0xFF808080, 0xFFFFFFFF)
        val rows = listOf(0, 2, 3, 5)
        val onDark = halftoneOf(cover, look({ dark })).let { image -> rows.map { image.dot(1, it).first } }
        val onPaper = halftoneOf(cover, look({ paper })).let { image -> rows.map { image.dot(1, it).first } }
        assertEquals(onDark.sorted(), onDark)
        assertEquals(4, onDark.distinct().size)
        assertEquals(onPaper.sortedDescending(), onPaper)
        assertEquals(4, onPaper.distinct().size)
        assertTrue("Every part has a dot", (onDark + onPaper).all { it > 0 })
    }

    @Test
    fun theDotsKeepTheColorOfTheCoverUnlessItIsInGray() {
        val cover = flat(0xFF2E9E8F)
        val inColor = halftoneOf(cover, look({ dark })).dot(1, 1).second
        assertEquals(Color(0xFF2E9E8F), inColor)
        val gray = halftoneOf(cover, look({ dark }, inColor = false)).dot(1, 1).second
        assertTrue("$gray", gray.red == gray.green && gray.green == gray.blue)
    }

    /** A black cover on a black page and a white one on paper. */
    @Test
    fun aCoverInTheColorOfThePageIsStillSeen() {
        for ((color, theme) in listOf(0xFF000000 to Reticula.dark, 0xFFFFFFFF to Reticula.paper)) {
            val look = HalftoneLook(4, 6, 12, theme.background, inColor = true)
            val dot = halftoneOf(flat(color), look).dot(1, 1).second
            assertTrue("$dot", contrast(dot, theme.background) >= 3f)
        }
    }

    @Test
    fun aHalftoneIsDrawnOnceForEachCoverAndLookAndOnlyTheLastOnesAreKept() {
        val drawn = mutableListOf<HalftoneLook>()
        val halftones = Halftones { cover, look ->
            drawn += look
            halftoneOf(cover, look)
        }
        val cover = flat(0xFF2E9E8F)
        val look = look({ dark })
        val first = halftones.of(cover, look)
        assertSame(first, halftones.of(cover, look.copy()))
        assertEquals(1, drawn.size)
        halftones.of(flat(0xFF2E9E8F), look)
        assertEquals("Another cover", 2, drawn.size)
        val others = (5..8).map { look.copy(columns = it) }
        others.take(3).forEach { halftones.of(cover, it) }
        assertSame("Used again, so it is not the oldest one", first, halftones.of(cover, look))
        halftones.of(cover, others.last())
        assertEquals(6, drawn.size)
        assertSame(first, halftones.of(cover, look))
        halftones.of(cover, others.first())
        assertEquals("The oldest one is gone", 7, drawn.size)
    }

    @Test
    fun theUserCanHaveNormalCoversInAThemeThatDrawsThemInDots() {
        var theme by mutableStateOf(Reticula)
        var inDots by mutableStateOf(true)
        lateinit var drawn: CoverVariant
        compose.setContent { BreuTheme(theme = theme, coversInDots = inDots) { drawn = BreuTheme.slots.cover } }
        fun shown() = compose.runOnIdle { drawn }
        assertEquals(DotsCover, shown())
        inDots = false
        assertEquals(PlainCover, shown())
        theme = DefaultTheme
        assertEquals(PlainCover, shown())
        inDots = true
        assertEquals("Fresta has no dots", PlainCover, shown())
        assertEquals(listOf(false, true, false), BuiltInThemes.map { it.redrawsCovers })
    }

    private fun capture(variant: CoverVariant, theme: String) {
        compose.setContent {
            BreuTheme(
                darkTheme = theme == "dark",
                theme = Reticula.copy(slots = Reticula.slots.copy(cover = variant.id))
            ) {
                BreuScreen(Modifier.fillMaxSize()) {
                    val space = BreuTheme.spacing.medium
                    val covers = listOf(
                        flat(0xFFF5EFE0, 0xFFB03A2E),
                        flat(0xFF10131C, 0xFF3E5C8A, 0xFF10131C),
                        null
                    )
                    Column(Modifier.padding(space), verticalArrangement = Arrangement.spacedBy(space)) {
                        listOf(ColorPolicy(), inGray).forEach { policy ->
                            Row(horizontalArrangement = Arrangement.spacedBy(space)) {
                                covers.forEach { BreuCover(it, Modifier.size(96.dp, 144.dp), policy) }
                            }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_cover_${variant.id}_$theme")
    }

    @Test fun plainDark() = capture(PlainCover, "dark")

    @Test fun plainLight() = capture(PlainCover, "light")

    @Test fun dotsDark() = capture(DotsCover, "dark")

    @Test fun dotsLight() = capture(DotsCover, "light")
}
