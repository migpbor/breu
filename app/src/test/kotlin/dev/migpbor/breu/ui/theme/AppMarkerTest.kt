package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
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

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h400dp-xhdpi")
class AppMarkerTest {
    @get:Rule
    val compose = createComposeRule()

    private val inGray = ColorPolicy(inColor = emptySet())

    /** The main colors of some icons. The last one is only black and white. */
    private val icons = listOf(
        "Green" to Color(0xFF3DDC6A),
        "Very dark" to Color(0xFF000040),
        "Very light" to Color(0xFFFFF9C4),
        "Gray" to Color(0xFF808080),
        "Very dark gray" to Color(0xFF101010),
        "Very light gray" to Color(0xFFF8F8F8),
        "No color" to null
    )

    /** Every variant in color and in gray, on true black and on paper. */
    private fun capture(theme: String) {
        var shown by mutableStateOf(BuiltInSlots.appMarker.first().id)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", appMarker = shown) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.padding(BreuTheme.spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
                    ) {
                        icons.forEach { (name, color) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BreuAppMarker(color)
                                Text(name, Modifier.weight(1f), style = BreuTheme.typography.body)
                                BreuAppMarker(color, colorPolicy = inGray)
                                Text("In gray", Modifier.weight(1f), style = BreuTheme.typography.body)
                            }
                        }
                    }
                }
            }
        }
        BuiltInSlots.appMarker.forEach {
            shown = it.id
            compose.captureScreen("slot_app_marker_${it.id}_$theme")
        }
    }

    @Test fun everyMarkerDark() = capture("dark")

    @Test fun everyMarkerLight() = capture("light")

    /** The colors on the screen, from most to least pixels, without the background. */
    private fun colors(background: Color): List<Color> {
        val image = compose.screenImage()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        image.recycle()
        val counts = pixels.filter { it != background.toArgb() }.groupingBy { it }.eachCount()
        return counts.entries.sortedByDescending { it.value }.map { Color(it.key) }
    }

    private fun assertSeen(darkTheme: Boolean) {
        var color by mutableStateOf<Color?>(null)
        var policy by mutableStateOf(ColorPolicy())
        var marker by mutableStateOf(SlitMarker.id)
        compose.setContent {
            BreuTheme(darkTheme = darkTheme, appMarker = marker) {
                BreuScreen(Modifier.fillMaxSize()) { Box { BreuAppMarker(color, colorPolicy = policy) } }
            }
        }
        val background = if (darkTheme) DefaultTheme.dark.background else DefaultTheme.paper.background
        for (variant in BuiltInSlots.appMarker) {
            for ((name, next) in icons) {
                for (shown in listOf(ColorPolicy(), inGray)) {
                    marker = variant.id
                    color = next
                    policy = shown
                    compose.waitForIdle()
                    val fill = colors(background).first()
                    val case = "${variant.id}, $name, $shown"
                    assertTrue("$case: $fill", contrast(fill, background) >= 3f)
                    if (shown == inGray) assertTrue(case, fill.red == fill.green && fill.green == fill.blue)
                }
            }
        }
        color = Color.Transparent
        compose.waitForIdle()
        assertEquals("Nothing until the color is known", emptyList<Color>(), colors(background))
    }

    @Test fun everyMarkerIsSeenDark() = assertSeen(darkTheme = true)

    @Test fun everyMarkerIsSeenLight() = assertSeen(darkTheme = false)

    /** A border would be a second color. Only the smooth edges of the shapes that are not upright have more. */
    @Test
    fun noMarkerHasABorderAndAllThatCanBeChosenTakeTheSamePlace() {
        var marker by mutableStateOf(SlitMarker.id)
        compose.setContent {
            BreuTheme(appMarker = marker) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Box { BreuAppMarker(Color.Green, Modifier.testTag("marker")) }
                }
            }
        }
        for (variant in BuiltInSlots.appMarker) {
            marker = variant.id
            // The ones that only Persiana and Reticula have are as wide as in their drawings.
            val width = when (variant) {
                LyingSlitMarker -> 18.dp
                LargeDotMarker -> 20.dp
                else -> 14.dp
            }
            compose.onNodeWithTag("marker").assertWidthIsEqualTo(width).assertHeightIsEqualTo(20.dp)
            val colors = colors(Color.Black)
            assertEquals(variant.id, Color.Green, colors.first())
            colors.forEach { assertTrue("${variant.id}: $it", it.red == 0f && it.blue == 0f) }
            if (variant in listOf(SlitMarker, LyingSlitMarker, SquareMarker)) assertEquals(variant.id, 1, colors.size)
        }
    }

    /** Its place stays the same, so the name beside it does too. */
    @Test
    fun onlyTheLargeDotGetsLargerForTheAppInFocus() {
        var marker by mutableStateOf(SlitMarker.id)
        var closeness by mutableStateOf(0f)
        compose.setContent {
            BreuTheme(appMarker = marker) {
                BreuScreen(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(BreuTheme.spacing.medium)) {
                        BreuAppMarker(Color.Green, Modifier.testTag("marker"), inFocus = { closeness })
                    }
                }
            }
        }
        fun drawnWidth(): Int {
            compose.waitForIdle()
            val image = compose.screenImage()
            val columns = (0 until image.width).filter { x ->
                (0 until image.height).any { y -> image.getPixel(x, y) != Color.Black.toArgb() }
            }
            image.recycle()
            return columns.last() - columns.first() + 1
        }
        for (variant in BuiltInSlots.appMarker) {
            marker = variant.id
            val widths = listOf(0f, 0.5f, 1f).map {
                closeness = it
                drawnWidth()
            }
            if (variant == LargeDotMarker) {
                assertEquals("14, 20 and 26 dp", listOf(28, 40, 52), widths)
                compose.onNodeWithTag("marker").assertWidthIsEqualTo(20.dp).assertHeightIsEqualTo(20.dp)
            } else {
                assertEquals(variant.id, 1, widths.distinct().size)
            }
        }
    }

    @Test
    fun theThemeChoosesTheMarkerUntilTheUserDoes() {
        var theme by mutableStateOf(DefaultTheme)
        var chosen by mutableStateOf<String?>(null)
        lateinit var drawn: AppMarkerVariant
        compose.setContent { BreuTheme(theme = theme, appMarker = chosen) { drawn = BreuTheme.slots.appMarker } }
        fun assertDraws(marker: AppMarkerVariant) {
            compose.waitForIdle()
            assertEquals(marker, drawn)
        }
        assertDraws(SlitMarker)
        theme = Reticula
        assertDraws(LargeDotMarker)
        chosen = BeamMarker.id
        assertDraws(BeamMarker)
        theme = DefaultTheme
        assertDraws(BeamMarker)
        chosen = "from_the_future"
        assertDraws(SlitMarker)
    }
}
