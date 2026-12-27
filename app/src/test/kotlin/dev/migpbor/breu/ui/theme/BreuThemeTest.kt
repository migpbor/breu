package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class BreuThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "notnight")
    fun isDarkByDefaultEvenWhenTheSystemIsLight() {
        var background = Color.Unspecified
        compose.setContent { BreuTheme { background = MaterialTheme.colorScheme.background } }
        compose.runOnIdle { assertEquals(Color.Black, background) }
    }

    /** What a screen reads from the theme around it. */
    private data class Read(
        val background: Color,
        val spacing: Spacing,
        val shapes: BreuShapes,
        val bodySize: TextUnit,
        val materialBodySize: TextUnit
    )

    private fun read(theme: Theme, darkTheme: Boolean = true): Read {
        lateinit var read: Read
        compose.setContent {
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                read = Read(
                    MaterialTheme.colorScheme.background,
                    BreuTheme.spacing,
                    BreuTheme.shapes,
                    BreuTheme.typography.body.fontSize,
                    MaterialTheme.typography.bodyLarge.fontSize
                )
            }
        }
        compose.waitForIdle()
        return read
    }

    private val other =
        DefaultTheme.copy(
            id = "other",
            paper = DefaultTheme.paper.copy(background = Color.White),
            corners = Corners(buttons = Corner.Radius(0.dp), other = Corner.Radius(8.dp)),
            spacing = DefaultTheme.spacing.copy(medium = 12.dp),
            type = DefaultTheme.type.copy(body = TypeToken(size = 18f, lineHeight = 26f, weight = 500))
        )

    @Test
    fun everyTokenComesFromTheCurrentTheme() {
        val expected =
            Read(
                background = Color.White,
                spacing = other.spacing,
                shapes = BreuShapes(button = RoundedCornerShape(0.dp), other = RoundedCornerShape(8.dp)),
                bodySize = 18.sp,
                materialBodySize = 18.sp
            )
        assertEquals(expected, read(other, darkTheme = false))
    }

    @Test
    fun aThemeThatIsNotValidIsReplacedWhole() {
        val red = other.copy(paper = other.paper.copy(outline = Color.Red))
        val expected =
            Read(
                background = DefaultTheme.paper.background,
                spacing = DefaultTheme.spacing,
                shapes = BreuShapes(button = CircleShape, other = RoundedCornerShape(0.dp)),
                bodySize = 16.sp,
                materialBodySize = 16.sp
            )
        assertEquals(expected, read(red, darkTheme = false))
    }
}
