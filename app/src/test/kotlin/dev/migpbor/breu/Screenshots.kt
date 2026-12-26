package dev.migpbor.breu

import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.fetchImage
import org.robolectric.util.ReflectionHelpers

/**
 * Compares the screen with `src/test/screenshots/[name].png`, or records it. Every screenshot test goes through here.
 *
 * A blank screen fails before it is compared or recorded.
 */
fun ComposeTestRule.captureScreen(name: String) {
    val image = screenImage()
    image.flatColor()?.let { color ->
        throw AssertionError("The screenshot $name is blank: every pixel is #%08X".format(color))
    }
    image.captureRoboImage("src/test/screenshots/$name.png")
    image.recycle()
}

/** What is on the screen now. */
fun ComposeTestRule.screenImage(): Bitmap {
    redraw()
    return checkNotNull(onRoot().fetchSemanticsNode().fetchImage(RoborazziOptions.RecordOptions())) {
        "The screen has no size"
    }
}

/** The color of every pixel, or null when there is more than one color. */
internal fun Bitmap.flatColor(): Int? {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return pixels.first().takeIf { first -> pixels.all { it == first } }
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
