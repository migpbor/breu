package dev.migpbor.breu

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What decides whether anything moves, in the whole launcher. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class LauncherMotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForText(text: String) = compose.waitUntil(text, timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun left() = compose.onNodeWithText(BOOK).getUnclippedBoundsInRoot().left.value

    /** How far the first page goes with a finger that then comes back. */
    private fun movedByTheFinger(): Float {
        waitForText(BOOK)
        val start = left()
        compose.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-20f, 0f)) }
        }
        compose.waitForIdle()
        val moved = start - left()
        compose.onRoot().performTouchInput {
            repeat(10) { moveBy(Offset(20f, 0f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals(start, left(), 0f)
        return moved
    }

    private fun setAndroidAnimations(scale: Float) {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        val name = Settings.Global.ANIMATOR_DURATION_SCALE
        Settings.Global.putFloat(resolver, name, scale)
        resolver.notifyChange(Settings.Global.getUriFor(name), null)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun openSettings() {
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithText("Motion").performClick()
    }

    /** From the choice of the motion: to Appearance, to the settings and to the page. */
    private fun backToThePage() = repeat(3) {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun thePageFollowsTheFingerUntilTheUserChoosesNone() {
        assertNotEquals(0f, movedByTheFinger())
        openSettings()
        compose.onNodeWithText("None").performScrollTo().performClick()
        compose.waitUntil("It is chosen", timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("None") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        backToThePage()
        assertEquals(0f, movedByTheFinger())
    }

    @Test
    fun nothingMovesWhileAndroidHasItsAnimationsOff() {
        waitForText(BOOK)
        setAndroidAnimations(0f)
        assertEquals(0f, movedByTheFinger())
        openSettings()
        compose.onNodeWithText("Android has animations turned off, so nothing moves.").assertExists()
        // What the user chose stays, for when they are on again.
        compose.onNode(hasText("Subtle") and isSelected()).assertExists()
        backToThePage()
        setAndroidAnimations(1f)
        assertNotEquals(0f, movedByTheFinger())
    }

    private companion object {
        /** On the first page of a new install without KOReader. */
        const val BOOK = "Your current book"
    }
}
