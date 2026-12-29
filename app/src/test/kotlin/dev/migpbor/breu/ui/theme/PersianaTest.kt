package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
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
class PersianaTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Colors(val text: Color, val muted: Color, val current: Color, val ground: Color)

    @Composable
    private fun colors() = with(MaterialTheme.colorScheme) {
        Colors(onBackground, onSurfaceVariant, LocalContentColor.current, background)
    }

    /** The colors that a module gets, on the page and inside an open slat. */
    private fun assertContrast(theme: String) {
        lateinit var page: Colors
        lateinit var slat: Colors
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Persiana) {
                BreuScreen(Modifier.fillMaxSize()) {
                    page = colors()
                    BreuModuleFrame(ModuleState.Open) { slat = colors() }
                }
            }
        }
        compose.waitForIdle()
        for ((place, colors) in listOf("page" to page, "open slat" to slat)) {
            for (ink in listOf(colors.text, colors.muted, colors.current)) {
                val contrast = contrast(ink, colors.ground)
                assertTrue("$theme $place: $ink on ${colors.ground} is $contrast", contrast >= 4.5f)
            }
        }
        assertEquals("An open slat is of the other version", theme != "dark", slat.ground == Color.Black)
        assertEquals("What draws on its own follows the text", slat.text, slat.current)
    }

    @Test
    fun theInvertedColorsHaveEnoughContrastDark() = assertContrast("dark")

    @Test
    fun theInvertedColorsHaveEnoughContrastLight() = assertContrast("light")

    private fun captureFrames(theme: String) {
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Persiana) {
                BreuScreen(Modifier.fillMaxSize()) {
                    BreuPageEdges(PageMargins(24.dp, 24.dp)) {
                        Column {
                            BreuModuleFrame(ModuleState.Closed) {
                                BreuClosedLine("Clock", "09:41", wide = WideLine("09:41", "Mon, Dec 28", large = true))
                            }
                            BreuModuleFrame(ModuleState.Open) {
                                Column {
                                    Text("Open", style = BreuTheme.typography.sectionTitle)
                                    BreuDivider()
                                    Text("Quiet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            BreuModuleFrame(ModuleState.Closed) { BreuClosedLine("Recent books", "2 books") }
                            BreuModuleFrame(ModuleState.Closed) { BreuClosedLine("Only a name", null) }
                            BreuModuleFrame(ModuleState.Closed) {
                                BreuClosedLine("A name that is long", "A summary that is much too long for one line")
                            }
                            BreuModuleFrame(ModuleState.NeverCloses) { Text("Never closes") }
                        }
                    }
                }
            }
        }
        compose.captureScreen("module_frame_slat_$theme")
    }

    @Test
    fun screenReadersHearTheDateOfTheClosedClockAndNothingTwice() {
        compose.setContent {
            BreuTheme(theme = Persiana) {
                Column {
                    BreuClosedLine("Clock", "09:41", wide = WideLine("09:41", "Mon, Dec 28", large = true))
                    BreuClosedLine("Current book", "47% read, Helena", wide = WideLine("Helena", "47%"))
                }
            }
        }
        val spoken = compose.onAllNodes(hasStateDescription("Closed")).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].map { it.text } }
        val expected = listOf(listOf("Clock", "09:41", "Mon, Dec 28"), listOf("Current book", "47% read, Helena"))
        assertEquals(expected, spoken)
    }

    @Test
    fun framesDark() = captureFrames("dark")

    @Test
    fun framesLight() = captureFrames("light")

    @Test
    @Config(fontScale = 2f)
    fun framesInLargeText() = captureFrames("large_text_light")
}
