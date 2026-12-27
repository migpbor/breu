package dev.migpbor.breu.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SettingsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dark() = capture(darkTheme = true, name = "settings_dark")

    @Test
    fun light() = capture(darkTheme = false, name = "settings_light")

    @Test
    fun problemsDark() = capture(darkTheme = true, problems = true, name = "settings_problems_dark")

    @Test
    fun problemsLight() = capture(darkTheme = false, problems = true, name = "settings_problems_light")

    @Test
    fun resetDark() = capture(darkTheme = true, layoutWasReset = true, name = "settings_layout_reset_dark")

    @Test
    fun resetLight() = capture(darkTheme = false, layoutWasReset = true, name = "settings_layout_reset_light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = capture(darkTheme = true, problems = true, name = "settings_large_text_pt_dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = capture(darkTheme = false, problems = true, name = "settings_large_text_pt_light")

    /** [problems]: the last change was not saved, Breu is not the Home app and no app can search the web. */
    private fun capture(darkTheme: Boolean, name: String, problems: Boolean = false, layoutWasReset: Boolean = false) {
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                SettingsScreen(
                    navigation = NavigationStyle.Pages,
                    onNavigationChange = {},
                    theme = if (darkTheme) ThemeStyle.Dark else ThemeStyle.Light,
                    onThemeChange = {},
                    index = IndexEdge.Right,
                    onIndexChange = {},
                    saveFailures = if (problems) 1 else 0,
                    layoutWasReset = layoutWasReset,
                    onDismissReset = {},
                    isHomeApp = !problems,
                    onSetAsHomeApp = {},
                    suggestsApps = !problems,
                    onSuggestAppsChange = {},
                    searchesWeb = problems,
                    canSearchWeb = !problems,
                    onSearchWebChange = {},
                    onOpenSearch = {}
                )
            }
        }
        compose.captureScreen(name)
    }
}
