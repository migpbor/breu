package dev.migpbor.breu

import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.util.ReflectionHelpers

/** Compares the screen with `src/test/screenshots/[name].png`, or records it. Every screenshot test goes through here. */
fun ComposeTestRule.captureScreen(name: String) {
    redraw()
    onRoot().captureRoboImage("src/test/screenshots/$name.png")
}

/**
 * Draws the window again, because a capture copies the last frame that was drawn and that one may be out of date.
 *
 * Android skips a frame that is not newer than the previous one. Robolectric often stamps a frame 16 ms in the past, so
 * when the content follows the empty window sooner than that, it is skipped and the capture is blank.
 */
internal fun ComposeTestRule.redraw() {
    waitForIdle()
    val window = (onRoot().fetchSemanticsNode().root as ViewRootForTest).view.rootView
    runOnUiThread {
        val renderer = ReflectionHelpers.callInstanceMethod<Any>(View::class.java, window, "getThreadedRenderer")
        ReflectionHelpers.callInstanceMethod<Unit>(renderer, "forceDrawNextFrame")
        window.invalidate()
    }
    waitForIdle()
}
