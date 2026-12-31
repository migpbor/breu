package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.data.DataResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeDataTest {
    /** Valid and different from the default one, so that a fallback can be told apart from it. */
    private val other =
        DefaultTheme.copy(
            id = "other",
            name = "Outro",
            corners = Corners(buttons = Corner.Radius(4.5.dp), other = Corner.Full),
            spacing = DefaultTheme.spacing.copy(medium = 12.dp)
        )

    private fun Theme.withBody(change: TypeToken.() -> TypeToken) = copy(type = type.copy(body = type.body.change()))

    private fun Theme.withMedium(size: Dp) = copy(spacing = spacing.copy(medium = size))

    private fun Theme.withCorner(size: Dp) = copy(corners = corners.copy(other = Corner.Radius(size)))

    /** Checks both ways in: a theme that is already in memory, and one that is read, which says that it is not valid. */
    private fun assertShowsDefault(what: String, theme: Theme) {
        assertEquals(what, DefaultTheme, theme.orDefault())
        assertEquals("$what, read from JSON", DataResult.Invalid, themeFromJson(theme.toJson()))
    }

    @Test
    fun aThemeIsTheSameAfterItIsWrittenAndRead() = (BuiltInThemes + other).forEach { theme ->
        assertEquals(DataResult.Ok(theme), themeFromJson(theme.toJson()))
    }

    @Test
    fun theBuiltInThemesAreValidAndHaveTheirOwnId() {
        BuiltInThemes.forEach { assertTrue(it.id, it.isValid()) }
        assertEquals(BuiltInThemes.size, BuiltInThemes.distinctBy { it.id }.size)
        BuiltInThemes.forEach { assertEquals(it, themeWithId(it.id)) }
        assertNotEquals(DefaultTheme, other.orDefault())
    }

    @Test
    fun aColorThatIsNotGrayGivesTheDefaultTheme() {
        val almostGray = Color(0xFFB3B3B4)
        val changes =
            listOf<Grays.() -> Grays>(
                {
                    copy(
                        background = background.copy(
                            blue = background.blue + if (background.blue >
                                0.5f
                            ) {
                                -0.1f
                            } else {
                                0.1f
                            }
                        )
                    )
                },
                { copy(text = text.copy(red = if (text.red > 0.5f) 0.9f else 0f)) },
                { copy(mutedText = mutedText.copy(green = mutedText.green + 0.02f)) },
                { copy(raised = raised.copy(red = raised.red + 0.02f)) },
                { copy(raisedMore = raisedMore.copy(red = raisedMore.red + 0.02f)) },
                { copy(outline = outline.copy(red = outline.red + 0.02f)) },
                { copy(faintOutline = faintOutline.copy(red = faintOutline.red + 0.02f)) }
            )
        changes.forEachIndexed { index, change ->
            assertShowsDefault("Dark color $index", other.copy(dark = other.dark.change()))
            assertShowsDefault("Paper color $index", other.copy(paper = other.paper.change()))
        }
        assertShowsDefault("Almost gray", other.copy(dark = other.dark.copy(mutedText = almostGray)))
    }

    @Test
    fun textBelowTheContrastGivesTheDefaultTheme() {
        // On black this gray has just enough, but not on the raised grays.
        assertShowsDefault("Dark", other.copy(dark = other.dark.copy(mutedText = Color(0xFF757575))))
        assertShowsDefault("Paper", other.copy(paper = other.paper.copy(mutedText = Color(0xFF777777))))
        assertShowsDefault("Paper text", other.copy(paper = other.paper.copy(text = Color(0xFF999999))))
        assertShowsDefault("Raised", other.copy(dark = other.dark.copy(raisedMore = Color(0xFF555555))))
    }

    @Test
    fun theContrastLimitIsExact() {
        fun onBlack(gray: Color) = other.copy(
            dark = other.dark.copy(raised = Color.Black, raisedMore = Color.Black, mutedText = gray)
        )
        val enough = onBlack(Color(0xFF757575))
        assertEquals(enough, enough.orDefault())
        assertShowsDefault("Just below", onBlack(Color(0xFF747474)))
    }

    @Test
    fun aMarkBelowTheContrastGivesTheDefaultTheme() {
        assertShowsDefault("Outline", other.copy(dark = other.dark.copy(outline = Color(0xFF555555))))
        assertShowsDefault("Faint outline", other.copy(paper = other.paper.copy(faintOutline = Color(0xFFAAAAAA))))
    }

    @Test
    fun aSizeOutOfLimitsGivesTheDefaultTheme() {
        assertShowsDefault("Tiny text", other.withBody { copy(size = 2f, lineHeight = 3f) })
        assertShowsDefault("Huge text", other.withBody { copy(size = 200f, lineHeight = 220f) })
        assertShowsDefault("Lines on top of each other", other.withBody { copy(lineHeight = 8f) })
        assertShowsDefault("Lines far apart", other.withBody { copy(lineHeight = 90f) })
        assertShowsDefault("A weight that the fonts do not have", other.withBody { copy(weight = 1000) })
        assertShowsDefault("No space", other.withMedium(0.dp))
        assertShowsDefault("Negative space", other.withMedium((-8).dp))
        assertShowsDefault("Huge space", other.withMedium(400.dp))
        assertShowsDefault("No line", other.copy(spacing = other.spacing.copy(line = 0.dp)))
        assertShowsDefault("Negative corner", other.withCorner((-1).dp))
        assertShowsDefault("Huge corner", other.withCorner(100.dp))
    }

    @Test
    fun aSizeThatIsNotANumberGivesTheDefaultTheme() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach {
            assertEquals(DefaultTheme, other.withBody { copy(size = it) }.orDefault())
            assertEquals(DefaultTheme, other.withBody { copy(lineHeight = it) }.orDefault())
            assertEquals(DefaultTheme, other.withMedium(it.dp).orDefault())
            assertEquals(DefaultTheme, other.withCorner(it.dp).orDefault())
        }
    }

    @Test
    fun anUnknownThemeGivesTheDefaultTheme() = listOf("", "unknown", "Fresta").forEach {
        assertEquals(DefaultTheme, themeWithId(it))
    }

    @Test
    fun damagedDataIsInvalid() {
        val json = other.toJson()
        val damaged =
            mapOf(
                "Empty" to "",
                "Not JSON" to "not a theme",
                "Null" to "null",
                "Another type" to "[]",
                "Nothing inside" to "{}",
                "Cut" to json.dropLast(json.length / 2),
                "A part missing" to json.replace("\"spacing\"", "\"spaces\""),
                "A color without its number sign" to json.replace("#B3B3B3", "B3B3B3"),
                "A short color" to json.replace("#B3B3B3", "#B3B"),
                "A size that is text" to json.replace("\"size\":16.0", "\"size\":\"large\""),
                "A size that is too large for a number" to json.replace("\"size\":16.0", "\"size\":1e999"),
                "An unknown corner" to json.replace("\"full\"", "\"wavy\"")
            )
        damaged.forEach { (what, text) ->
            assertNotEquals("$what changes nothing", json, text)
            assertEquals(what, DataResult.Invalid, themeFromJson(text))
        }
    }

    @Test
    fun partsFromANewerVersionAreLeftOut() {
        val newer = other.toJson().replaceFirst("{", "{\"sound\":{\"volume\":3},")
        assertEquals(DataResult.Ok(other), themeFromJson(newer))
    }
}
