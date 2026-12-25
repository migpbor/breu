package dev.migpbor.breu

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi")
class HelloScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dark() = capture(darkTheme = true, isHomeApp = true, name = "hello_dark")

    @Test
    fun light() = capture(darkTheme = false, isHomeApp = true, name = "hello_light")

    @Test
    fun notHomeAppDark() = capture(darkTheme = true, isHomeApp = false, name = "hello_not_home_app_dark")

    @Test
    fun notHomeAppLight() = capture(darkTheme = false, isHomeApp = false, name = "hello_not_home_app_light")

    private fun capture(darkTheme: Boolean, isHomeApp: Boolean, name: String) {
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                HelloScreen(isHomeApp = isHomeApp, onSetAsHomeApp = {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
