package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.start.FirstRunStep
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.themeWithId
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

    private var step by mutableStateOf(FirstRunStep.Theme)
    private var layout by mutableStateOf(DefaultLayout)

    /** As the launcher does, the screen itself is in the chosen theme. */
    private fun show(layout: Layout = DefaultLayout) {
        this.layout = layout
        compose.setContent {
            BreuTheme(this.layout.theme == ThemeStyle.Dark, theme = themeWithId(this.layout.themeId)) {
                FirstRunScreen(
                    step = step,
                    layout = this.layout,
                    onChange = { this.layout = it(this.layout) },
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
        for ((step, next) in listOf(FirstRunStep.Theme to "Next", FirstRunStep.Navigation to "Done")) {
            this.step = step
            compose.onNodeWithText("Skip").assertIsDisplayed()
            compose.onNodeWithText(next).assertIsDisplayed()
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

    @Test
    fun theDefaultsArePreselectedAndNothingOfThePreviewsIsRead() {
        show()
        compose.onAllNodes(isSelected()).assertCountEquals(2)
        compose.onAllNodes(isSelected() and (hasText("Dark") or hasText("Fresta"))).assertCountEquals(2)
        step = FirstRunStep.Navigation
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        compose.onAllNodes(isSelected() and hasText("Swipeable pages")).assertCountEquals(1)
        compose.onAllNodes(hasText("Everyday")).assertCountEquals(0)
    }
}
