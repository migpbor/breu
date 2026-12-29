package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher.Companion.expectValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.nav.ActionButton
import dev.migpbor.breu.core.nav.ButtonTouch
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.screenImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class ReticulaTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Book(val fraction: Double, val finished: Boolean, val full: Int, val compact: Int) {
        fun dots(size: ProgressSize) = if (size == ProgressSize.Full) full else compact
    }

    private val books = listOf(
        Book(0.0, finished = false, full = 0, compact = 0),
        Book(0.01, finished = false, full = 1, compact = 1),
        Book(0.47, finished = false, full = 47, compact = 4),
        Book(0.99, finished = false, full = 99, compact = 9),
        Book(1.0, finished = false, full = 100, compact = 10),
        Book(0.8, finished = true, full = 100, compact = 10)
    )

    private fun show(theme: String = "dark", look: Theme = Reticula, content: @Composable ColumnScope.() -> Unit) =
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = look) {
                BreuPageBackground(Modifier.fillMaxSize()) {
                    val margin = BreuTheme.spacing.medium
                    Column(
                        modifier = Modifier.fillMaxSize().padding(margin).pageContent(margin),
                        verticalArrangement = Arrangement.spacedBy(margin),
                        content = content
                    )
                }
            }
        }

    @Test
    fun aDotIsFilledWhenItsWholeShareWasRead() {
        books.filterNot { it.finished || it.fraction == 1.0 }.forEach { book ->
            assertEquals("$book", book.full, filledDots(book.fraction.toFloat(), finished = false, count = 100))
            assertEquals("$book", book.compact, filledDots(book.fraction.toFloat(), finished = false, count = 10))
        }
        // No percentage loses a dot because of how a number is kept.
        (1..99).forEach { percent ->
            val fraction = (percent / 100.0).toFloat()
            assertEquals("$percent%", percent, filledDots(fraction, finished = false, count = 100))
            assertEquals("$percent%", maxOf(percent / 10, 1), filledDots(fraction, finished = false, count = 10))
        }
        listOf(10, 100).forEach { count ->
            assertEquals(1, filledDots(0.0001f, finished = false, count))
            assertEquals(count - 1, filledDots(0.9999f, finished = false, count))
            assertEquals(count, filledDots(0f, finished = true, count))
        }
    }

    /** Counts them on the screen, where each must also be apart from the others. */
    private fun assertDots(theme: String) {
        var book by mutableStateOf(books.first())
        var size by mutableStateOf(ProgressSize.Full)
        var width by mutableStateOf(328.dp)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Reticula) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Box {
                        BreuProgress(book.fraction, book.finished, size, Modifier.width(width))
                    }
                }
            }
        }
        val grays = if (theme == "dark") Reticula.dark else Reticula.paper
        // The whole page, a usual column beside a cover and the narrowest one that the current book allows.
        for (shown in listOf(328.dp, 152.dp, 120.dp)) {
            for (progress in ProgressSize.entries) {
                for (next in books) {
                    width = shown
                    size = progress
                    book = next
                    compose.waitForIdle()
                    val dots = compose.screenImage().use { it.shapes(grays.background.toArgb()) }
                    val case = "$next, $progress, $shown, $theme"
                    assertEquals(case, if (progress == ProgressSize.Full) 100 else 10, dots.size)
                    assertEquals(case, next.dots(progress), dots.count { it == grays.text.toArgb() })
                    dots.distinct().forEach {
                        assertTrue(case, contrast(Color(it), grays.background) >= 3f)
                    }
                    if (dots.distinct().size > 1) {
                        val (one, other) = dots.distinct().also { assertEquals(case, 2, it.size) }.map(::Color)
                        assertTrue(case, contrast(one, other) >= 3f)
                    }
                }
            }
        }
    }

    private fun <T> Bitmap.use(read: (Bitmap) -> T): T = read(this).also { recycle() }

    @Test
    fun theScreenShowsTheDotsOfEachProgressDark() = assertDots("dark")

    @Test
    fun theScreenShowsTheDotsOfEachProgressLight() = assertDots("light")

    @Test
    fun aProgressIsReadOnceAndNeverDotByDot() {
        show {
            ProgressSize.entries.forEach { size ->
                BreuProgress(0.47, finished = false, size, Modifier.testTag("started $size"))
                BreuProgress(0.8, finished = true, size, Modifier.testTag("finished $size"))
                // As in the modules, whose text says it.
                BreuProgress(0.47, finished = false, size, Modifier.testTag("silent $size"), description = null)
            }
        }
        ProgressSize.entries.forEach { size ->
            fun node(tag: String) = compose.onNodeWithTag("$tag $size", useUnmergedTree = true)
            fun assertSays(tag: String, fraction: Float, text: String) = node(tag)
                .assert(expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(fraction, 0f..1f)))
                .assert(expectValue(SemanticsProperties.StateDescription, text))
            assertSays("started", 0.47f, "47% read")
            assertSays("finished", 1f, "Read")
            assertEquals(
                listOf(SemanticsProperties.TestTag),
                node("silent").fetchSemanticsNode().config.map { it.key }
            )
            listOf("started", "finished", "silent").forEach {
                assertEquals(it, 0, node(it).fetchSemanticsNode().children.size)
            }
        }
    }

    @Test
    fun oneOfSeveralLooksDifferentFromOnOrOff() {
        var state by mutableStateOf(false to CheckboxKind.OnOff)
        show { BreuCheckbox(state.first, state.second) }
        val states = CheckboxKind.entries.flatMap { kind -> listOf(false, true).map { it to kind } }
        val looks = states.map {
            state = it
            compose.waitForIdle()
            compose.screenImage()
        }
        looks.forEachIndexed { index, look ->
            looks.drop(index + 1).forEach { assertTrue("${states[index]}", !look.sameAs(it)) }
        }
    }

    @Test
    fun buttonsAreFullyRoundedAndEveryOtherCornerIsRounded() {
        lateinit var shapes: BreuShapes
        show { shapes = BreuTheme.shapes }
        compose.waitForIdle()
        assertEquals(BreuShapes(button = CircleShape, other = RoundedCornerShape(12.dp)), shapes)
    }

    /** Between modules only: not above the first one, nor for one that hides itself. */
    @Test
    fun aDottedDividerIsBetweenTheModulesOfAPage() {
        var modules by mutableStateOf(listOf(40, 0, 40, 40))
        show(look = LinedReticula) {
            modules.forEach { height -> BreuModuleFrame { Box(Modifier.fillMaxWidth().height(height.dp)) } }
        }
        for ((heights, dividers) in listOf(listOf(40, 0, 40, 40) to 2, listOf(40) to 0, listOf(40, 0) to 0)) {
            modules = heights
            compose.waitForIdle()
            assertEquals("$heights", dividers, compose.screenImage().use { it.dottedDividers() })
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

    private fun captureProgress(size: ProgressSize, theme: String) {
        show(theme) {
            books.forEach { (fraction, finished) ->
                val mark = if (finished) ", finished" else ""
                Labeled("${(fraction * 100).toInt()}%$mark: ${bookProgressText(fraction, finished)}") {
                    BreuProgress(
                        fraction,
                        finished,
                        size,
                        if (size == ProgressSize.Beside) Modifier.height(48.dp) else Modifier
                    )
                }
            }
        }
        compose.captureScreen("slot_progress_dots_${size.name.lowercase()}_$theme")
    }

    @Test fun fullProgressDark() = captureProgress(ProgressSize.Full, "dark")

    @Test fun fullProgressLight() = captureProgress(ProgressSize.Full, "light")

    @Test fun progressBesideACoverDark() = captureProgress(ProgressSize.Beside, "dark")

    @Test fun progressBesideACoverLight() = captureProgress(ProgressSize.Beside, "light")

    @Test fun compactProgressDark() = captureProgress(ProgressSize.Compact, "dark")

    @Test fun compactProgressLight() = captureProgress(ProgressSize.Compact, "light")

    private fun captureCheckbox(theme: String) {
        show(theme) {
            CheckboxKind.entries.forEach { kind ->
                listOf(false, true).forEach { checked -> Labeled("$kind, $checked") { BreuCheckbox(checked, kind) } }
            }
        }
        compose.captureScreen("slot_checkbox_dot_$theme")
    }

    @Test fun checkboxDark() = captureCheckbox("dark")

    @Test fun checkboxLight() = captureCheckbox("light")

    private fun captureDivider(theme: String) {
        show(theme) {
            Text("Above", style = BreuTheme.typography.body)
            BreuDivider()
            Text("Below", style = BreuTheme.typography.body)
        }
        compose.captureScreen("slot_divider_dots_$theme")
    }

    @Test fun dividerDark() = captureDivider("dark")

    @Test fun dividerLight() = captureDivider("light")

    private fun captureModuleFrame(theme: String) {
        show(theme, LinedReticula) {
            BreuModuleFrame { Text("A module", Modifier.fillMaxWidth(), style = BreuTheme.typography.body) }
            BreuModuleFrame { Text("The next module", Modifier.fillMaxWidth(), style = BreuTheme.typography.body) }
            Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
                listOf("Half", "The other half").forEach { name ->
                    Box(Modifier.weight(1f)) {
                        BreuModuleFrame { Text(name, Modifier.fillMaxWidth(), style = BreuTheme.typography.body) }
                    }
                }
            }
        }
        compose.captureScreen("slot_module_frame_dots_$theme")
    }

    @Test fun moduleFrameDark() = captureModuleFrame("dark")

    @Test fun moduleFrameLight() = captureModuleFrame("light")

    private fun captureCorners(theme: String) {
        show(theme) {
            BreuButton(onClick = {}) { Text("Button") }
            BreuTextButton(onClick = {}) { Text("Text button") }
            BreuButtonLabel("Button label")
            BreuPanel { Text("Panel", Modifier.padding(BreuTheme.spacing.medium), style = BreuTheme.typography.body) }
            Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
                IndexLetter("B", Modifier.size(80.dp))
                ActionButton(ShortcutButton(), remember { ButtonTouch() }, onAction = {}, onLongPress = {})
            }
        }
        compose.captureScreen("reticula_corners_$theme")
    }

    @Test fun cornersDark() = captureCorners("dark")

    @Test fun cornersLight() = captureCorners("light")
}
