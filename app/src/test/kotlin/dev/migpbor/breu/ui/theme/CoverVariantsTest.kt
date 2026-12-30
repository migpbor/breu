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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.nav.ScreenLayer
import dev.migpbor.breu.screenImage
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** The same part of it that a normal cover shows. */
    @Test
    fun aHalftoneThatFillsItsPlaceLeavesOutTheSidesOfAWideCover() {
        // Red at both sides, with a green square in the middle.
        val wide = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        Canvas(wide).run {
            drawColor(0xFFE05050.toInt())
            drawRect(40f, 0f, 80f, 60f, Paint().apply { color = 0xFF50E050.toInt() })
        }
        fun colors(look: HalftoneLook) = halftoneOf(wide, look).let { image ->
            (0 until 4).map { image.dot(it, 2).second }.distinct()
        }
        assertEquals(2, colors(look({ dark })).size)
        assertEquals(listOf(Color(0xFF50E050)), colors(look({ dark }).copy(fillsPlace = true)))
        // And above and below in a tall one.
        val tall = flat(0xFFE05050, 0xFF50E050, 0xFF50E050, 0xFFE05050)
        val square = halftoneOf(tall, look({ dark }).copy(columns = 4, rows = 2, fillsPlace = true))
        assertEquals(listOf(Color(0xFF50E050)), (0 until 2).map { square.dot(1, it).second }.distinct())
    }

    /** What a list asks to be drawn, which waits until the test lets it. */
    private class Waiting : CoverWork {
        val works = mutableListOf<Pair<() -> Unit, CompletableDeferred<Unit>>>()

        override suspend fun run(work: () -> Unit) {
            val done = CompletableDeferred<Unit>()
            works += work to done
            done.await()
        }

        fun finish() = works.removeAt(0).let { (work, done) ->
            work()
            done.complete(Unit)
        }
    }

    @Test
    fun aListDrawsEachHalftoneOnceAndOutsideTheMainThread() {
        val drawn = mutableListOf<HalftoneLook>()
        val dots = HalftoneCover(
            Halftones { cover, look ->
                drawn += look
                halftoneOf(cover, look)
            }
        )
        val registry = BuiltInSlots.copy(cover = listOf(PlainCover, dots))
        val cover = flat(0xFF2E9E8F)
        val waiting = Waiting()
        var width by mutableStateOf(80.dp)
        var shown by mutableStateOf(true)
        compose.setContent {
            BreuTheme(theme = Reticula, registry = registry) {
                BreuScreen(Modifier.fillMaxSize()) {
                    // The same book below two tags.
                    Row {
                        if (shown) repeat(2) { BreuCoverInList(cover, null, waiting, Modifier.size(width, 120.dp)) }
                    }
                }
            }
        }

        fun colors(): Set<Int> {
            val image = compose.screenImage()
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            image.recycle()
            return pixels.toSet()
        }
        val ink = 0xFF2E9E8F.toInt()
        assertEquals("Nothing is drawn by the list itself", emptyList<HalftoneLook>(), drawn)
        assertTrue("Its place is there", colors().size > 1 && ink !in colors())
        compose.runOnIdle { waiting.finish() }
        assertTrue(ink in colors())
        assertEquals("Both have it", 0, waiting.works.size)
        assertEquals(1, drawn.size)

        shown = false
        compose.waitForIdle()
        assertFalse(ink in colors())
        shown = true
        assertTrue("There at once", ink in colors())
        assertEquals(0 to 1, waiting.works.size to drawn.size)

        // Another size needs another one, and shows it too.
        width = 100.dp
        assertFalse(ink in colors())
        compose.runOnIdle { waiting.finish() }
        assertTrue(ink in colors())
        assertEquals(2, drawn.size)
    }

    /** [leave] and [comeBack] change whether the page is on screen. */
    private fun assertDrawnOnlyOnScreen(
        page: @Composable (content: @Composable () -> Unit) -> Unit,
        leave: () -> Unit,
        comeBack: () -> Unit
    ) {
        val drawn = mutableListOf<HalftoneLook>()
        val dots = HalftoneCover(
            Halftones { cover, look ->
                drawn += look
                halftoneOf(cover, look)
            }
        )
        val covers = listOf(flat(0xFF2E9E8F), flat(0xFFB03A2E))
        val waiting = Waiting()
        var dark by mutableStateOf(true)
        compose.setContent {
            BreuTheme(
                darkTheme = dark,
                theme = Reticula,
                registry = BuiltInSlots.copy(cover = listOf(PlainCover, dots))
            ) {
                page { Row { covers.forEach { BreuCoverInList(it, null, waiting, Modifier.size(80.dp, 120.dp)) } } }
            }
        }
        compose.waitForIdle()
        assertEquals("The second waits for the first", 1, waiting.works.size)

        compose.runOnIdle(leave)
        compose.runOnIdle { waiting.finish() }
        compose.waitForIdle()
        assertEquals("The one that waited is not drawn", 0, waiting.works.size)
        dark = false
        compose.waitForIdle()
        assertEquals("Nor are those of another look", 0, waiting.works.size)

        drawn.clear()
        compose.runOnIdle(comeBack)
        repeat(covers.size) { compose.runOnIdle { waiting.finish() } }
        compose.waitForIdle()
        assertEquals(0, waiting.works.size)
        assertEquals("Each once, on paper", List(2) { Reticula.paper.background }, drawn.map { it.background })
    }

    @Test
    fun aPageThatIsLeftDrawsNoMoreHalftones() {
        var onScreen by mutableStateOf(true)
        assertDrawnOnlyOnScreen(
            page = { ScreenLayer(onScreen, visible = { true }, content = it) },
            leave = { onScreen = false },
            comeBack = { onScreen = true }
        )
    }

    @Test
    fun noHalftoneIsDrawnWhileBreuIsLeft() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        assertDrawnOnlyOnScreen(
            page = { CompositionLocalProvider(LocalLifecycleOwner provides owner, content = it) },
            leave = { owner.lifecycle.currentState = Lifecycle.State.CREATED },
            comeBack = { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        )
    }

    /** In the size of the covers and in the one of the list, with a book that has none and one that is still read. */
    private fun captureInList(variant: CoverVariant, theme: String) {
        compose.setContent {
            BreuTheme(
                darkTheme = theme == "dark",
                theme = Reticula.copy(slots = Reticula.slots.copy(cover = variant.id))
            ) {
                BreuScreen(Modifier.fillMaxSize()) {
                    val space = BreuTheme.spacing.medium
                    val now = CoverWork { it() }
                    val cover = flat(0xFFF5EFE0, 0xFFB03A2E)
                    Column(Modifier.padding(space), verticalArrangement = Arrangement.spacedBy(space)) {
                        for (size in listOf(DpSize(92.dp, 138.dp), DpSize(38.dp, 57.dp))) {
                            Row(horizontalArrangement = Arrangement.spacedBy(space)) {
                                BreuCoverInList(cover, null, now, Modifier.size(size))
                                if (size.width > 60.dp) {
                                    BreuCoverInList(null, "Memórias póstumas", now, Modifier.size(size))
                                } else {
                                    BreuCoverInList(cover, null, now, Modifier.size(size), inGray)
                                }
                                BreuCoverInList(null, null, now, Modifier.size(size))
                            }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_cover_${variant.id}_in_list_$theme")
    }

    @Test fun plainInListDark() = captureInList(PlainCover, "dark")

    @Test fun plainInListLight() = captureInList(PlainCover, "light")

    @Test fun dotsInListDark() = captureInList(DotsCover, "dark")

    @Test fun dotsInListLight() = captureInList(DotsCover, "light")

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
