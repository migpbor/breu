package dev.migpbor.breu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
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

/** What is on the screen now, with the windows over the page, such as an open folder, in their place. */
fun ComposeTestRule.screenImage(): Bitmap {
    redraw()
    val windows = onAllNodes(isRoot()).fetchSemanticsNodes()
    val page = checkNotNull(windows.first().fetchImage(RoborazziOptions.RecordOptions())) { "The screen has no size" }
    if (windows.size == 1) return page
    return page.copy(Bitmap.Config.ARGB_8888, true).also { screen ->
        // Only the window of the page can be copied, so the others are drawn over it.
        windows.drop(1).forEach { (it.root as ViewRootForTest).view.rootView.drawOn(screen) }
    }
}

private fun View.drawOn(screen: Bitmap) {
    val (left, top) = IntArray(2).also(::getLocationOnScreen)
    val canvas = Canvas(screen).apply { translate(left.toFloat(), top.toFloat()) }
    draw(canvas)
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
    val windows = onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view.rootView }
    runOnUiThread {
        windows.forEach { window ->
            val renderer = ReflectionHelpers.callInstanceMethod<Any>(View::class.java, window, "getThreadedRenderer")
            ReflectionHelpers.callInstanceMethod<Unit>(renderer, "forceDrawNextFrame")
            window.invalidate()
        }
    }
    waitForIdle()
}
