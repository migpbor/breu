package dev.migpbor.breu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "en")
    fun showsHelloInEnglish() {
        compose.onNodeWithText("Hello").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "pt")
    fun showsHelloInPortuguese() {
        compose.onNodeWithText("Olá").assertIsDisplayed()
    }
}
