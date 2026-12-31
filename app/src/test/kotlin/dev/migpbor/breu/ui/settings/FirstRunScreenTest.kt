package dev.migpbor.breu.ui.settings

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.data.start.FirstRunStep
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.AppStyleChoices
import dev.migpbor.breu.modules.apps.ColorChoices
import dev.migpbor.breu.modules.apps.choosingStyle
import dev.migpbor.breu.modules.apps.sampleMark
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuAppsPreview
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuThemePreview
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.SampleLook
import dev.migpbor.breu.ui.theme.SampleMark
import dev.migpbor.breu.ui.theme.themeWithId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h840dp-xhdpi")
class FirstRunScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private var step by mutableStateOf(FirstRunStep.Theme)
    private var layout by mutableStateOf(DefaultLayout)

    /** As the launcher does, the screen itself is in the chosen theme. */
    private fun show(layout: Layout = DefaultLayout) {
        this.layout = layout
        compose.setContent {
            BreuTheme(this.layout.theme == ThemeStyle.Dark, theme = themeWithId(this.layout.themeId)) {
                val change = { change: (Layout) -> Layout -> this.layout = change(this.layout) }
                FirstRunScreen(
                    step = step,
                    layout = this.layout,
                    onChange = change,
                    appStyles = { AppStyleChoices(this.layout, registry, change, textBeside = it) },
                    colors = { ColorChoices(this.layout, registry, change, textBeside = it) },
                    onGoTo = { step = it },
                    onFinish = {},
                    saveFailures = 0
                )
            }
        }
    }

    private fun capture(name: String) {
        show()
        for (style in listOf(ThemeStyle.Dark, ThemeStyle.Light)) {
            layout = layout.copy(theme = style)
            val theme = if (style == ThemeStyle.Dark) "dark" else "light"
            for (step in FirstRunStep.entries) {
                this.step = step
                compose.captureScreen("first_run_${step.name.lowercase()}_${name}_$theme")
                compose.assertHasTheFrame(darkTheme = style == ThemeStyle.Dark)
            }
        }
    }

    @Test
    fun english() = capture("en")

    @Test
    @Config(qualifiers = "+pt")
    fun portuguese() = capture("pt")

    /** Tall enough for the whole screen, which scrolls on a phone. */
    @Test
    @Config(qualifiers = "+h1500dp", fontScale = 2f)
    fun largeText() = capture("large_text_en")

    @Test
    @Config(qualifiers = "+pt-h1500dp", fontScale = 2f)
    fun largeTextInPortuguese() = capture("large_text_pt")

    /** The previews of the pages follow the theme of the step before. */
    @Test
    fun theTabsOfTheOtherThemes() {
        show()
        step = FirstRunStep.Navigation
        for (id in listOf("reticula", "persiana")) {
            for ((style, theme) in listOf(ThemeStyle.Dark to "dark", ThemeStyle.Light to "light")) {
                layout = DefaultLayout.copy(themeId = id, theme = style, navigation = NavigationStyle.Tabs)
                compose.captureScreen("first_run_navigation_tabs_${id}_$theme")
            }
        }
    }

    @Test
    @Config(qualifiers = "+w320dp-h480dp", fontScale = 2f)
    fun theWayOnIsAlwaysOnScreen() {
        show()
        for ((step, next) in FirstRunStep.entries.associateWith { if (it == FirstRunStep.Color) "Done" else "Next" }) {
            this.step = step
            compose.onNodeWithText("Skip").assertIsDisplayed()
            compose.onNodeWithText(next).assertIsDisplayed()
            if (step == FirstRunStep.Color) compose.onNodeWithText("Hold a page to edit it.").assertIsDisplayed()
        }
    }

    /** The tabs are at the end of the last preview, and are all that tells it from the other one. */
    @Test
    @Config(qualifiers = "+pt-h720dp")
    fun bothWaysToChangePagesAreWholeWithoutScrolling() {
        show()
        step = FirstRunStep.Navigation
        val last = compose.onNodeWithText("Por abas embaixo").getUnclippedBoundsInRoot()
        val end = compose.onNodeWithText("Pular").getUnclippedBoundsInRoot()
        assertTrue("${last.bottom} is below ${end.top}", last.bottom <= end.top)
    }

    /** One picture of each answer alone, in every theme for the markers and the covers that a theme draws. */
    @Test
    fun onlyTheAnswersInColorHaveColor() {
        var preview by mutableStateOf<@Composable () -> Unit>({})
        compose.setContent { preview() }
        for ((version, darkTheme) in listOf("dark" to true, "light" to false)) {
            fun capture(name: String, inColor: Boolean, content: @Composable () -> Unit) {
                // The outline of the preview is of the screen around it.
                preview = { BreuTheme(darkTheme, content = content) }
                compose.captureScreen("${name}_$version")
                assertEquals("$name in color", inColor, compose.hasColor())
            }
            for (theme in BuiltInThemes) {
                for (style in AppStyle.entries) {
                    capture("first_run_style_${theme.id}_${style.id}", style.isInColor) {
                        BreuAppsPreview(theme, darkTheme, style.sampleMark, style.isInColor)
                    }
                }
                for ((name, inColor) in listOf("color" to true, "gray" to false)) {
                    val look = SampleLook(SampleMark.Icon, appsInColor = inColor, inColor = inColor)
                    capture("first_run_all_in_${name}_${theme.id}", inColor) {
                        BreuThemePreview(theme, darkTheme, look = look)
                    }
                }
            }
        }
    }

    private fun ComposeTestRule.hasColor(): Boolean {
        val image = screenImage()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        image.recycle()
        return pixels.any {
            val channels = listOf(Color.red(it), Color.green(it), Color.blue(it))
            channels.max() - channels.min() > 2
        }
    }

    /** The small pages show what each answer would give, and going back and forth loses no style. */
    @Test
    fun grayscaleAndColorAgainKeepsTheStyle() {
        for (style in AppStyle.entries) {
            val chosen = DefaultLayout.choosingStyle(style, registry)
            if (style == AppStyle.entries.first()) show(chosen) else layout = chosen
            step = FirstRunStep.Color
            compose.onNodeWithText("In color").assertIsSelected()
            compose.onNodeWithText("Grayscale").performClick().assertIsSelected()
            assertFalse("$style", layout.colors(registry).any { it.color.isOn })
            compose.onNodeWithText("In color").performClick().assertIsSelected()
            assertEquals(
                "$style",
                chosen.colors(registry).map {
                    it.color.isOn
                },
                layout.colors(registry).map { it.color.isOn }
            )
            assertEquals(style, AppStyle.chosenIn(layout))
            // Another visit to the step, which knows nothing of this one.
            step = FirstRunStep.Apps
            compose.waitForIdle()
        }
    }

    /** The last step comes before the first page. */
    @Test
    fun onlyTheLastStepTellsHowAPageIsEdited() {
        show()
        for (step in FirstRunStep.entries) {
            this.step = step
            compose.onAllNodesWithText("Hold a page to edit it.")
                .assertCountEquals(if (step == FirstRunStep.Color) 1 else 0)
        }
    }

    @Test
    fun theDefaultsArePreselectedAndNothingOfThePreviewsIsRead() {
        show()
        compose.onAllNodes(isSelected()).assertCountEquals(2)
        compose.onAllNodes(isSelected() and (hasText("Dark") or hasText("Fresta"))).assertCountEquals(2)
        step = FirstRunStep.Navigation
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        compose.onAllNodes(isSelected() and hasText("Swipeable pages")).assertCountEquals(1)
        compose.onAllNodes(hasText("Everyday")).assertCountEquals(0)
        step = FirstRunStep.Apps
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        compose.onAllNodes(isSelected() and hasText("Color icons")).assertCountEquals(1)
        compose.onAllNodes(hasText("Music")).assertCountEquals(0)
        step = FirstRunStep.Color
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        compose.onAllNodes(isSelected() and hasText("In color")).assertCountEquals(1)
    }
}
