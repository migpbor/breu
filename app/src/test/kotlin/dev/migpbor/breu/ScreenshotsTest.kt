package dev.migpbor.breu

import android.graphics.HardwareRenderer
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capturedColor() = compose.onRoot().captureToImage(timeoutMillis = 2_000).toPixelMap()[0, 0]

    /** Every frame drawn in the next seconds is older than this one, so Android skips all but the first of a window. */
    private fun drawAFrameFromTheFuture() {
        val future = SystemClock.uptimeNanos() + TimeUnit.SECONDS.toNanos(5)
        HardwareRenderer().run {
            createRenderRequest().setVsyncTime(future).syncAndDraw()
            destroy()
        }
    }

    @Test
    fun redrawShowsAFrameThatAndroidSkipped() {
        var color by mutableStateOf(Color.Red)
        drawAFrameFromTheFuture()
        compose.setContent { Box(Modifier.fillMaxSize().background(color)) }
        assertEquals(Color.Red, capturedColor())

        color = Color.Blue
        assertEquals("The frame was not skipped, so this test proves nothing", Color.Red, capturedColor())

        compose.redraw()
        assertEquals(Color.Blue, capturedColor())
    }
}
