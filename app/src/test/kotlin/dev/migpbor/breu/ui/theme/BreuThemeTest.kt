package dev.migpbor.breu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class BreuThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "notnight")
    fun isDarkByDefaultEvenWhenTheSystemIsLight() {
        var background = Color.Unspecified
        compose.setContent { BreuTheme { background = MaterialTheme.colorScheme.background } }
        compose.runOnIdle { assertEquals(Color.Black, background) }
    }
}
