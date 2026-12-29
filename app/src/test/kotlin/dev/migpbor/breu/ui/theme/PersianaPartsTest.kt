package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.screenImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The progress, the checkbox, the page indicator and the app marker of Persiana, on the page and in the open slat. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class PersianaPartsTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Book(val fraction: Double, val finished: Boolean, val thick: Int)

    private val books = listOf(
        Book(0.0, finished = false, thick = 0),
        Book(0.01, finished = false, thick = 1),
        Book(0.47, finished = false, thick = 4),
        // The one of the drawing.
        Book(0.51, finished = false, thick = 5),
        Book(0.99, finished = false, thick = 9),
        Book(1.0, finished = false, thick = 10),
        Book(0.8, finished = true, thick = 10)
    )

    /** In pixels, of which a dp has two. */
    private data class Bar(val left: Int, val top: Int, val width: Int, val height: Int, val color: Int)

    /** Every bar on [ground], from the top and then from the left. Fails when a shape is not a bar of a single color. */
    private fun Bitmap.bars(ground: Int): List<Bar> {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        val seen = BooleanArray(pixels.size)
        val bars = mutableListOf<Bar>()
        for (start in pixels.indices) {
            if (pixels[start] == ground || seen[start]) continue
            val color = pixels[start]
            val left = start % width
            val top = start / width
            val right = (left until width).takeWhile { pixels[top * width + it] == color }.last()
            val bottom = (top until height).takeWhile { pixels[it * width + left] == color }.last()
            for (y in top..bottom) {
                for (x in left..right) {
                    assertEquals("Not a bar at $x, $y", color, pixels[y * width + x])
                    seen[y * width + x] = true
                }
            }
            bars += Bar(left, top, right - left + 1, bottom - top + 1, color)
        }
        return bars
    }

    private val part = mutableStateOf<@Composable () -> Unit>({})

    /** A screen with only [part], or an open slat as large as the screen with it. */
    private fun show(theme: String, inOpenSlat: Boolean) = compose.setContent {
        BreuTheme(darkTheme = theme == "dark", theme = Persiana) {
            BreuScreen(Modifier.fillMaxSize()) {
                BreuModuleFrame(if (inOpenSlat) ModuleState.Open else ModuleState.NeverCloses) {
                    Box(Modifier.fillMaxSize()) { part.value() }
                }
            }
        }
    }

    private fun grays(theme: String, inOpenSlat: Boolean) =
        if ((theme == "dark") != inOpenSlat) Persiana.dark else Persiana.paper

    private fun Grays.barsOf(content: @Composable () -> Unit): List<Bar> {
        part.value = content
        compose.waitForIdle()
        val image = compose.screenImage()
        return image.bars(background.toArgb()).also { image.recycle() }
    }

    private fun Grays.assertBars(case: String, bars: List<Bar>, thick: List<Boolean>) {
        assertEquals(case, thick.size, bars.size)
        assertEquals(case, thick.map { if (it) text.toArgb() else faintOutline.toArgb() }, bars.map { it.color })
        // Also without the grays.
        val (thicker, thinner) = bars.zip(thick).partition { it.second }
        if (thicker.isNotEmpty() && thinner.isNotEmpty()) {
            assertTrue(case, thicker.minOf { it.first.height } >= 2 * thinner.maxOf { it.first.height })
        }
    }

    private fun assertProgress(theme: String, inOpenSlat: Boolean) {
        show(theme, inOpenSlat)
        val grays = grays(theme, inOpenSlat)
        // The height of the drawing, and the lowest ones in the current book and beside a cover.
        val places = listOf(ProgressSize.Full to 62, ProgressSize.Full to 24, ProgressSize.Full to 20) +
            listOf(ProgressSize.Beside to 111, ProgressSize.Beside to 48, ProgressSize.Compact to 62)
        for ((size, height) in places) {
            for (book in books) {
                val case = "$book, $size, $height dp, $theme, in open slat: $inOpenSlat"
                val bars = grays.barsOf {
                    Box(Modifier.heightIn(max = height.dp)) { BreuProgress(book.fraction, book.finished, size) }
                }
                grays.assertBars(case, bars, List(10) { it < book.thick })
                if (size != ProgressSize.Compact) {
                    assertEquals(case, bars.first().top + height * 2, bars.last().run { top + this.height })
                    val gaps = bars.zipWithNext { one, next -> next.top - one.top - one.height }
                    assertTrue("$case: $gaps", gaps.min() >= 1 && gaps.max() - gaps.min() <= 1)
                }
            }
        }
    }

    @Test fun theScreenShowsTheLinesOfEachProgressDark() = assertProgress("dark", inOpenSlat = false)

    @Test fun theScreenShowsTheLinesOfEachProgressLight() = assertProgress("light", inOpenSlat = false)

    @Test fun theOpenSlatShowsTheLinesOfEachProgressDark() = assertProgress("dark", inOpenSlat = true)

    @Test fun theOpenSlatShowsTheLinesOfEachProgressLight() = assertProgress("light", inOpenSlat = true)

    /** The measures of docs/design/persiana/home.html. */
    @Test
    fun thePartsHaveTheMeasuresOfTheDrawing() {
        show("dark", inOpenSlat = false)
        val grays = grays("dark", inOpenSlat = false)
        fun assertMeasures(sizes: List<Pair<Int, Int>>, bars: List<Bar>) =
            assertEquals(sizes.map { (width, height) -> width * 2 to height * 2 }, bars.map { it.width to it.height })
        val lines = grays.barsOf {
            BreuProgress(0.51, finished = false, ProgressSize.Full, Modifier.padding(horizontal = 24.dp))
        }
        assertMeasures(List(5) { 312 to 4 } + List(5) { 312 to 1 }, lines)
        val pages = grays.barsOf {
            BreuPageIndicator(3, 1, null, PageIndicatorSize.Page, Modifier.padding(horizontal = 24.dp))
        }
        // The current one is found first, as it begins higher.
        assertMeasures(listOf(100 to 14, 100 to 2, 100 to 2), pages)
        assertEquals(listOf(24, 130, 236), pages.map { it.left / 2 }.sorted())
        assertMeasures(listOf(18 to 4), grays.barsOf { BreuAppMarker(Color.White) })
    }

    @Test
    fun everyStateOfACheckboxHasItsOwnShape() {
        show("dark", inOpenSlat = false)
        val grays = grays("dark", inOpenSlat = false)
        val states = CheckboxKind.entries.flatMap { kind -> listOf(false, true).map { it to kind } }
        val bars = states.map { (checked, kind) -> grays.barsOf { BreuCheckbox(checked, kind) }.single() }
        assertEquals("All in one color", setOf(grays.text.toArgb()), bars.map { it.color }.toSet())
        assertEquals(listOf(32 to 4, 32 to 16, 4 to 32, 16 to 32), bars.map { it.width to it.height })
    }

    @Test
    fun thePageIndicatorShowsTheCurrentOneAmongAnyNumber() {
        show("dark", inOpenSlat = false)
        val grays = grays("dark", inOpenSlat = false)
        for (size in PageIndicatorSize.entries) {
            for (count in listOf(1, 2, 3, 12, 40)) {
                for (current in setOf(0, count / 2, count - 1)) {
                    val bars = grays.barsOf { BreuPageIndicator(count, current, null, size) }.sortedBy { it.left }
                    grays.assertBars("$size, $current of $count", bars, List(count) { it == current })
                }
            }
        }
        listOf(true, false).forEach { current ->
            grays.assertBars("Tab, $current", grays.barsOf { BreuTabMark(current) }, listOf(current))
        }
    }

    @Test
    fun screenReadersNeverFindTheBars() {
        show("dark", inOpenSlat = false)
        part.value = {
            Column {
                ProgressSize.entries.forEach { size ->
                    val place = Modifier.heightIn(max = 48.dp).testTag("$size")
                    BreuProgress(0.47, finished = false, size, place, description = null)
                }
                PageIndicatorSize.entries.forEach { BreuPageIndicator(3, 1, null, it, Modifier.testTag("$it")) }
            }
        }
        (ProgressSize.entries + PageIndicatorSize.entries).forEach { size ->
            val node = compose.onNodeWithTag("$size", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(listOf(SemanticsProperties.TestTag), node.config.map { it.key })
            assertEquals(0, node.children.size)
        }
    }

    @Composable
    private fun Labeled(label: String, content: @Composable () -> Unit) = Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = BreuTheme.typography.bodySmall)
        Box(Modifier.weight(1f)) { content() }
    }

    /** The same [states] on the page and, below that, in the open slat. */
    private fun capture(name: String, theme: String, states: @Composable () -> Unit) {
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Persiana) {
                BreuScreen(Modifier.fillMaxSize()) {
                    BreuPageEdges(PageMargins(24.dp, 24.dp)) {
                        Column {
                            listOf(ModuleState.NeverCloses, ModuleState.Open).forEach { state ->
                                BreuModuleFrame(state) {
                                    Column(
                                        modifier = Modifier.padding(vertical = BreuTheme.spacing.medium),
                                        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
                                    ) { states() }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.captureScreen("slot_${name}_$theme")
    }

    private fun captureProgress(size: ProgressSize, theme: String) =
        capture("progress_slats_${size.name.lowercase()}", theme) {
            books.filterNot { it.fraction == 0.51 }.forEach { (fraction, finished) ->
                val mark = if (finished) ", finished" else ""
                Labeled("${(fraction * 100).toInt()}%$mark: ${bookProgressText(fraction, finished)}") {
                    val place = if (size == ProgressSize.Beside) Modifier.height(64.dp) else Modifier
                    BreuProgress(fraction, finished, size, place)
                }
            }
        }

    @Test
    @Config(qualifiers = "+h1040dp")
    fun fullProgressDark() = captureProgress(ProgressSize.Full, "dark")

    @Test
    @Config(qualifiers = "+h1040dp")
    fun fullProgressLight() = captureProgress(ProgressSize.Full, "light")

    @Test
    @Config(qualifiers = "+h1040dp")
    fun progressBesideACoverDark() = captureProgress(ProgressSize.Beside, "dark")

    @Test
    @Config(qualifiers = "+h1040dp")
    fun progressBesideACoverLight() = captureProgress(ProgressSize.Beside, "light")

    @Test
    @Config(qualifiers = "+h560dp")
    fun compactProgressDark() = captureProgress(ProgressSize.Compact, "dark")

    @Test
    @Config(qualifiers = "+h560dp")
    fun compactProgressLight() = captureProgress(ProgressSize.Compact, "light")

    private fun captureCheckbox(theme: String) = capture("checkbox_bar", theme) {
        CheckboxKind.entries.forEach { kind ->
            listOf(false, true).forEach { checked -> Labeled("$kind, $checked") { BreuCheckbox(checked, kind) } }
        }
    }

    @Test fun checkboxDark() = captureCheckbox("dark")

    @Test fun checkboxLight() = captureCheckbox("light")

    private fun capturePageIndicator(theme: String) = capture("page_indicator_bars", theme) {
        PageIndicatorSize.entries.forEach { size ->
            repeat(3) { current ->
                Labeled("$size, ${current + 1} of 3") { BreuPageIndicator(3, current, description = null, size) }
            }
        }
        listOf(true, false).forEach { current -> Labeled("Tab, $current") { BreuTabMark(current) } }
    }

    @Test
    @Config(qualifiers = "+h680dp")
    fun pageIndicatorDark() = capturePageIndicator("dark")

    @Test
    @Config(qualifiers = "+h680dp")
    fun pageIndicatorLight() = capturePageIndicator("light")

    private fun captureAppMarker(theme: String) = capture("app_marker_persiana", theme) {
        val icons = listOf("Green" to Color(0xFF3DDC6A), "Very dark" to Color(0xFF000040), "No color" to null)
        icons.forEach { (name, color) ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BreuAppMarker(color)
                Text(name, style = BreuTheme.typography.body)
            }
        }
    }

    @Test fun appMarkerDark() = captureAppMarker("dark")

    @Test fun appMarkerLight() = captureAppMarker("light")
}
