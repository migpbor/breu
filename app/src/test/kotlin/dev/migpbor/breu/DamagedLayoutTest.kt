package dev.migpbor.breu

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class DamagedLayoutTest {
    private val folder = ApplicationProvider.getApplicationContext<BreuApplication>().filesDir

    /** Runs before the activity starts, since it reads the layout at once. */
    @get:Rule(order = 0)
    val damagedLayout =
        object : ExternalResource() {
            override fun before() = File(folder, "layout.json").writeText(DAMAGED)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String, count: Int = 1) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().size == count
    }

    @Test
    fun opensOnTheDefaultPagesAndSaysSoUntilTheLineIsTapped() {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithContentDescription("Page 1 of 3").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
        compose.onNodeWithText(RESET).assertDoesNotExist()
        assertEquals(DAMAGED, File(folder, "layout.json.corrupt").readText())

        repeat(2) { compose.onRoot().performTouchInput { swipeLeft() } }
        compose.onNodeWithText(RESET).assertDoesNotExist()
        compose.onNodeWithText(EMPTY_PAGE, substring = true).performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Edit: Day").assertIsDisplayed()
        waitForText(RESET)

        compose.onNodeWithText("Breu settings").performClick()
        compose.onNodeWithText(RESET).performClick()
        waitForText(RESET, count = 0)

        compose.activityRule.scenario.recreate()
        waitForText("Navigation")
        compose.onNodeWithText(RESET).assertDoesNotExist()
    }

    private companion object {
        const val DAMAGED = """{"version":1,"pages":[{"id":"rea"""
        const val EMPTY_PAGE = "Nothing here yet"
        const val RESET = "The layout was reset. Tap to dismiss."
    }
}
