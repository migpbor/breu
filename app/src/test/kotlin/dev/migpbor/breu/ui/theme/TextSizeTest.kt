package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Popup
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Text has its real size only with the native graphics. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextSizeTest {
    @get:Rule
    val compose = createComposeRule()

    private var size by mutableStateOf(TextSize.Normal)
    private var look by mutableStateOf<Theme>(DefaultTheme)
    private var type = DefaultTheme.type.toTypography()
    private var material = Typography()
    private var textScale = 0f

    private fun show() = compose.setContent {
        BreuTheme(theme = look, textSize = size) {
            type = BreuTheme.typography
            material = MaterialTheme.typography
            textScale = BreuTheme.textScale
            Column {
                Text(ON_PAGE, style = BreuTheme.typography.body)
                // Each choice is made while no such window is open.
                key(size) { Popup { Text(IN_POPUP, style = BreuTheme.typography.body) } }
            }
        }
    }

    @Test
    fun everySizeMultipliesTheOnesOfEachThemeAndNothingElse() {
        show()
        for (theme in BuiltInThemes) {
            for (choice in TextSize.entries) {
                look = theme
                size = choice
                compose.waitForIdle()
                val case = "${theme.id} $choice"
                val whole = theme.type.toTypography()
                val sizes = whole.styles().flatMap { listOf(it.fontSize, it.lineHeight) }
                assertEquals(
                    case,
                    sizes.map { it * choice.factor },
                    type.styles().flatMap { listOf(it.fontSize, it.lineHeight) }
                )
                assertEquals(case, whole.styles().map { it.fontFamily }, type.styles().map { it.fontFamily })
                assertEquals(case, type.body.fontSize, material.bodyLarge.fontSize)
            }
        }
    }

    private fun BreuTypography.styles() =
        with(toMaterial()) { listOf(displayLarge, titleLarge, bodyLarge, bodySmall) } +
            listOf(clock, moduleTitle, bookTitle, listTitle, appName) +
            listOf(favoriteName, detail, dayTitle, weekDay, strongWeekDay)

    @Test
    fun theNormalSizeIsTheOneOfTheTheme() =
        assertEquals(DefaultTheme.type.toTypography(), DefaultTheme.type.toTypography(TextSize.Normal.factor))

    private fun assertGrowsWithEachChoice() {
        show()
        fun height(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().size.height
        val heights = TextSize.entries.map { choice ->
            size = choice
            compose.waitForIdle()
            assertEquals("$choice in a window over the page", height(ON_PAGE), height(IN_POPUP))
            height(ON_PAGE) to textScale
        }
        assertEquals(heights.distinct().sortedBy { it.first }, heights)
        assertEquals(heights.distinct().sortedBy { it.second }, heights)
    }

    @Test
    fun aChoiceCountsAtOnceAlsoInAPopup() = assertGrowsWithEachChoice()

    /** Together with the size of the phone, which alone gives the normal one. */
    @Test
    @Config(fontScale = 2f)
    fun aChoiceWorksTogetherWithTheTextSizeOfThePhone() {
        assertGrowsWithEachChoice()
        size = TextSize.Normal
        compose.waitForIdle()
        assertTrue("$textScale", textScale > TextSize.VeryLarge.factor)
    }

    private companion object {
        const val ON_PAGE = "page"
        const val IN_POPUP = "popup"
    }
}
