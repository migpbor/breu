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
    fun dark() = capture(darkTheme = true, name = "hello_dark")

    @Test
    fun light() = capture(darkTheme = false, name = "hello_light")

    private fun capture(darkTheme: Boolean, name: String) {
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                HelloScreen()
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
