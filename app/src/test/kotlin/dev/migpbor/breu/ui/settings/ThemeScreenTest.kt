package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.themes.SavedTheme
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.themeWithId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h840dp-xhdpi")
class ThemeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var themeId by mutableStateOf("fresta")
    private var style by mutableStateOf(ThemeStyle.Dark)
    private var coversInDots by mutableStateOf(true)
    private var custom by mutableStateOf(emptyList<SavedTheme<Theme>>())

    private fun saved(id: String, name: String, from: String = "fresta") =
        SavedTheme(id, DataResult.Ok(themeWithId(from).copy(id = id, name = name)))

    /** As the launcher does, the screen itself is in the chosen theme. */
    private fun show(themeId: String = "fresta", style: ThemeStyle = ThemeStyle.Dark) {
        this.themeId = themeId
        this.style = style
        compose.setContent {
            BreuTheme(
                darkTheme = this.style == ThemeStyle.Dark,
                theme = custom.firstNotNullOfOrNull { saved ->
                    (saved.theme as? DataResult.Ok)?.value?.takeIf { it.id == this.themeId }
                } ?: themeWithId(this.themeId),
                coversInDots = coversInDots
            ) {
                ThemeScreen(
                    themeId = this.themeId,
                    onThemeChange = { this.themeId = it },
                    customThemes = custom,
                    onCopy = { theme, name ->
                        custom += SavedTheme("copy", DataResult.Ok(theme.copy(id = "copy", name = name)))
                    },
                    onRename = { id, name ->
                        custom = custom.map { if (it.id == id) saved(id, name) else it }
                    },
                    onDelete = { id -> custom = custom.filterNot { it.id == id } },
                    coversInDots = coversInDots,
                    onCoversInDotsChange = { coversInDots = it },
                    style = this.style,
                    onStyleChange = { this.style = it },
                    saveFailures = 0,
                    onClose = {}
                )
            }
        }
    }

    /** What a screen reader says of each choice: its role, its texts and whether it is chosen. */
    private fun spoken() = compose.onAllNodes(isSelectable()).fetchSemanticsNodes().map { node ->
        assertEquals(Role.RadioButton, node.config.getOrNull(SemanticsProperties.Role))
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        texts to node.config.getOrNull(SemanticsProperties.Selected)
    }

    @Test
    fun screenReadersReadTheNameTheChoiceAndTheBatteryNote() {
        show("persiana", ThemeStyle.Light)
        val note = "Can use more battery."
        assertEquals(
            listOf(
                listOf("Dark") to false,
                listOf("Paper", note) to true,
                listOf("Fresta") to false,
                listOf("Reticula") to false,
                listOf("Persiana", note) to true
            ),
            spoken()
        )
        // Nothing of the previews is read.
        compose.onAllNodes(hasText("Dom Casmurro", substring = true)).assertCountEquals(0)
    }

    @Test
    fun aTapChoosesEachThemeAndVersionByItself() {
        show()
        for ((name, id) in listOf("Reticula" to "reticula", "Persiana" to "persiana", "Fresta" to "fresta")) {
            for ((version, expected) in listOf("Paper" to ThemeStyle.Light, "Dark" to ThemeStyle.Dark)) {
                compose.onNodeWithText(name).performScrollTo().performClick()
                compose.onNodeWithText(version).performScrollTo().performClick()
                assertEquals(id to expected, themeId to style)
                compose.onAllNodes(isSelected()).assertCountEquals(2)
            }
        }
    }

    @Test
    fun onlyAThemeThatDrawsCoversInDotsHasTheirSettingAndItsPreviewFollowsIt() {
        show()
        for ((name, settings) in listOf("Fresta" to 0, "Persiana" to 0, "Reticula" to 1)) {
            compose.onNodeWithText(name).performScrollTo().performClick()
            compose.onAllNodesWithText("Covers in dots").assertCountEquals(settings)
        }
        val setting = compose.onNodeWithText("Covers in dots").performScrollTo().assertIsOn()
        val inDots = compose.screenImage()
        setting.performClick().assertIsOff()
        assertEquals(false, coversInDots)
        // More than the mark of the setting itself, which is over the last theme.
        val asTheyAre = compose.screenImage()
        val preview = compose.onNodeWithText("Reticula").fetchSemanticsNode().boundsInRoot
        val changed = (preview.top.toInt() until preview.bottom.toInt()).any { y ->
            (0 until inDots.width).any { x -> inDots.getPixel(x, y) != asTheyAre.getPixel(x, y) }
        }
        assertTrue(changed)
    }

    @Test
    fun anUnknownThemeIsShownAsFresta() {
        show("from_the_future")
        assertEquals(listOf("Dark", "Fresta"), spoken().filter { it.second == true }.map { it.first.first() })
        assertEquals("It stays saved until the user chooses", "from_the_future", themeId)
    }

    private fun capture(name: String, style: ThemeStyle, themeId: String = "fresta") {
        show(themeId, style)
        compose.captureScreen("themes_${name}_${if (style == ThemeStyle.Dark) "dark" else "light"}")
        if (themeId == "fresta") compose.assertHasTheFrame(darkTheme = style == ThemeStyle.Dark)
    }

    private val names
        get() = custom.map { (it.theme as? DataResult.Ok)?.value?.name }

    private fun tap(description: String) =
        compose.onNodeWithContentDescription(description).performScrollTo().performClick()

    @Test
    fun aCopyIsMadeOnlyAfterItHasAName() {
        show()
        for (builtIn in listOf("Fresta", "Reticula", "Persiana")) {
            compose.onAllNodes(hasContentDescription("Rename $builtIn")).assertCountEquals(0)
            compose.onAllNodes(hasContentDescription("Delete $builtIn")).assertCountEquals(0)
        }
        tap("Copy Persiana")
        assertEquals("Nothing yet", emptyList<String>(), names)
        compose.onNodeWithText("Copy of Persiana").assertExists()
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf("Copy of Persiana"), names)
        assertEquals("It is not chosen by itself", "fresta", themeId)
        assertEquals("As the original", listOf("Copy of Persiana", "Can use more battery."), spoken().last().first)

        tap("Copy Persiana")
        compose.onNodeWithText("Copy of Persiana 2").assertExists()
        compose.onNodeWithContentDescription("Name of the theme").performTextClearance()
        compose.onNodeWithText("Done").performClick()
        assertEquals("Without a name nothing is made", listOf("Copy of Persiana"), names)
    }

    @Test
    fun aThemeOfTheUserIsRenamedAndDeletedAfterAQuestion() {
        custom = listOf(saved("a", "Night"))
        show("a")
        tap("Rename Night")
        compose.onNodeWithContentDescription("Name of the theme").performTextClearance()
        compose.waitForIdle()
        assertEquals("Never without a name", listOf("Night"), names)
        compose.onNodeWithContentDescription("Name of the theme").performTextInput("Late")
        compose.onNodeWithText("Done").performClick()
        assertEquals(listOf("Late"), names)

        tap("Delete Late")
        compose.onNodeWithText("Fresta takes its place", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(listOf("Late"), names)
        tap("Delete Late")
        compose.onNodeWithText("Delete theme").performClick()
        assertEquals(emptyList<String>(), names)
        assertEquals(listOf("Fresta"), spoken().drop(2).filter { it.second == true }.map { it.first.first() })
    }

    @Test
    fun aDamagedThemeIsReportedAndCanOnlyBeDeleted() {
        custom = listOf(SavedTheme("bad", DataResult.Invalid), saved("a", "Night"))
        show("bad")
        assertEquals(
            listOf("Dark", "Paper", "Fresta", "Reticula", "Persiana", "Night"),
            spoken().map { it.first.first() }
        )
        assertEquals(
            "Fresta is drawn",
            listOf("Dark", "Fresta"),
            spoken().filter {
                it.second == true
            }.map { it.first[0] }
        )
        compose.onNodeWithText("Damaged theme").performScrollTo().assertExists()
        tap("Delete the damaged theme")
        compose.onNodeWithText("A copy of its file stays", substring = true).assertExists()
        compose.onNodeWithText("Delete theme").performClick()
        assertEquals(listOf("Night"), names)
    }

    /** Tall enough for the whole screen. One name is longer than its place. */
    private fun captureCustom(name: String, style: ThemeStyle, themeId: String = "b") {
        custom = listOf(
            saved("a", "Copy of Persiana", from = "persiana"),
            saved("b", LONG_NAME, from = "reticula"),
            SavedTheme("bad", DataResult.Invalid)
        )
        capture(name, style, themeId)
    }

    @Test
    @Config(qualifiers = "+h2000dp")
    fun customThemesDark() = captureCustom("custom_en", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+h2000dp")
    fun customThemesLight() = captureCustom("custom_en", ThemeStyle.Light)

    @Test
    @Config(qualifiers = "+pt-h2000dp")
    fun customThemesInPortugueseDark() = captureCustom("custom_pt", ThemeStyle.Dark, "fresta")

    @Test
    @Config(qualifiers = "+pt-h2000dp")
    fun customThemesInPortugueseLight() = captureCustom("custom_pt", ThemeStyle.Light, "fresta")

    @Test
    @Config(qualifiers = "+h3200dp", fontScale = 2f)
    fun customThemesInLargeTextDark() = captureCustom("custom_large_text_en", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+h3200dp", fontScale = 2f)
    fun customThemesInLargeTextLight() = captureCustom("custom_large_text_en", ThemeStyle.Light)

    private fun captureStep(name: String, action: String, style: ThemeStyle) {
        custom = listOf(saved("a", LONG_NAME))
        show("a", style)
        tap(action)
        compose.captureScreen("themes_${name}_${if (style == ThemeStyle.Dark) "dark" else "light"}")
    }

    @Test
    fun copyDark() = captureStep("copy_en", "Copy Fresta", ThemeStyle.Dark)

    @Test
    fun copyLight() = captureStep("copy_en", "Copy Fresta", ThemeStyle.Light)

    @Test
    fun deleteDark() = captureStep("delete_en", "Delete $LONG_NAME", ThemeStyle.Dark)

    @Test
    fun deleteLight() = captureStep("delete_en", "Delete $LONG_NAME", ThemeStyle.Light)

    private companion object {
        const val LONG_NAME = "The one with large round dots that I read with at night when everyone is asleep"
    }

    @Test
    fun englishDark() = capture("en", ThemeStyle.Dark)

    @Test
    fun englishLight() = capture("en", ThemeStyle.Light)

    @Test
    @Config(qualifiers = "+pt")
    fun portugueseDark() = capture("pt", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+pt")
    fun portugueseLight() = capture("pt", ThemeStyle.Light)

    /** Tall enough for the whole screen, which scrolls on a phone. */
    @Test
    @Config(qualifiers = "+h1400dp", fontScale = 2f)
    fun largeTextDark() = capture("large_text_en", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+h1400dp", fontScale = 2f)
    fun largeTextLight() = capture("large_text_en", ThemeStyle.Light)

    @Test
    @Config(qualifiers = "+pt-h1400dp", fontScale = 2f)
    fun largeTextInPortugueseDark() = capture("large_text_pt", ThemeStyle.Dark)

    @Test
    @Config(qualifiers = "+pt-h1400dp", fontScale = 2f)
    fun largeTextInPortugueseLight() = capture("large_text_pt", ThemeStyle.Light)

    @Test
    fun inReticulaDark() = capture("in_reticula", ThemeStyle.Dark, "reticula")

    @Test
    fun inReticulaLight() = capture("in_reticula", ThemeStyle.Light, "reticula")

    @Test
    fun inPersianaDark() = capture("in_persiana", ThemeStyle.Dark, "persiana")

    @Test
    fun inPersianaLight() = capture("in_persiana", ThemeStyle.Light, "persiana")
}
