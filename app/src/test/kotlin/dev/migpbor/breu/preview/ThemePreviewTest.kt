package dev.migpbor.breu.preview

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.toTypography
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1000dp-xhdpi")
class ThemePreviewTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dark() = capture(darkTheme = true, title = R.string.preview_dark_theme, name = "text_styles_dark")

    @Test
    fun light() = capture(darkTheme = false, title = R.string.preview_light_theme, name = "text_styles_light")

    @Test
    @Config(qualifiers = "+pt")
    fun portuguese() =
        capture(darkTheme = true, title = R.string.preview_dark_theme, name = "text_styles_portuguese_dark")

    @Test
    fun showsEveryTextStyle() {
        val typography = DefaultTheme.type.toTypography()
        val styles =
            BreuTypography::class.java.methods
                .filter { it.name.startsWith("get") && it.returnType == TextStyle::class.java }
                .map { it.invoke(typography) }
        assertEquals(styles.toSet(), typography.samples().map { it.style }.toSet())
    }

    private fun capture(darkTheme: Boolean, title: Int, name: String) {
        compose.setContent { BreuTheme(darkTheme = darkTheme) { TextStyles(title) } }
        compose.captureScreen(name)
    }
}
