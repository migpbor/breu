package dev.migpbor.breu.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.migpbor.breu.core.module.NavigationStyle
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

    /** [problems]: the last change was not saved and Breu is not the Home app. */
    private fun capture(darkTheme: Boolean, name: String, problems: Boolean = false) {
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                SettingsScreen(
                    navigation = NavigationStyle.Pages,
                    onNavigationChange = {},
                    saveFailed = problems,
                    isHomeApp = !problems,
                    onSetAsHomeApp = {}
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
