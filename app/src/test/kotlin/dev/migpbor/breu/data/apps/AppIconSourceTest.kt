package dev.migpbor.breu.data.apps

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class AppIconSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val source = AppIconSource(context, Dispatchers.IO)
    private val app = App("com.clock", "com.clock.Main", "Clock")

    private fun icon(app: App) = runBlocking { source.icon(app) }

    private fun mainColor(app: App) = runBlocking { source.mainColor(app) }

    @Test
    fun readsAnIconOnce() {
        installApp(app, ColorDrawable(Color.RED))
        assertNull(source.cachedIcon(app))

        val bitmap = (icon(app) as DataResult.Ok).value
        assertEquals(Color.RED, bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
        assertSame(bitmap, source.cachedIcon(app))
        assertSame(bitmap, (icon(app) as DataResult.Ok).value)
    }

    /** The app as the list gives it to the modules. */
    private fun listedApp(): App = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            (AppsSource(context, scope).apps.first() as DataResult.Ok).value.single()
        } finally {
            scope.cancel()
        }
    }

    /** Palette rounds the main color a little. */
    private fun assertColors(expected: Int, app: App) {
        val bitmap = (icon(app) as DataResult.Ok).value
        assertEquals(expected, bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
        val color = (mainColor(app) as DataResult.Ok).value
        assertEquals(expected == Color.RED, Color.red(color) > 200)
        assertEquals(expected == Color.BLUE, Color.blue(color) > 200)
    }

    @Test
    fun readsTheIconAgainAfterAnUpdate() {
        installApp(app.copy(apkPath = "/data/app/first/base.apk"), ColorDrawable(Color.RED))
        assertColors(Color.RED, listedApp())

        updateApp(app.copy(apkPath = "/data/app/second/base.apk"), ColorDrawable(Color.BLUE))
        assertColors(Color.BLUE, listedApp())
    }

    @Test
    fun mainColorIsNotTheWhiteBackground() {
        val mark = ColorDrawable(Color.BLUE)
        installApp(
            app,
            LayerDrawable(arrayOf(ColorDrawable(Color.WHITE), mark)).apply {
                setLayerInset(1, 16, 16, 16, 16)
            }
        )

        val color = (mainColor(app) as DataResult.Ok).value
        assertTrue(Color.blue(color) > 200 && Color.red(color) < 50 && Color.green(color) < 50)
        assertEquals(DataResult.Ok(color), source.cachedMainColor(app))
    }

    @Test
    fun mainColorIsNotALargerGray() {
        val mark = ColorDrawable(Color.BLUE)
        val lightGray = ColorDrawable(0xFFE0E0E0.toInt())
        installApp(app, LayerDrawable(arrayOf(lightGray, mark)).apply { setLayerInset(1, 16, 16, 16, 16) })

        val color = (mainColor(app) as DataResult.Ok).value
        assertTrue(Color.blue(color) > 200 && Color.red(color) < 50)
    }

    @Test
    fun grayIconHasAGrayMainColor() {
        installApp(app, ColorDrawable(Color.GRAY))

        val color = (mainColor(app) as DataResult.Ok).value
        assertEquals(Color.red(color), Color.blue(color))
    }

    @Test
    fun blackAndWhiteIconHasNoMainColor() {
        installApp(app, ColorDrawable(Color.WHITE))

        assertEquals(DataResult.Missing, mainColor(app))
        assertEquals(DataResult.Missing, source.cachedMainColor(app))
    }

    @Test
    fun appThatIsGoneIsMissing() {
        assertEquals(DataResult.Missing, icon(app))
        assertEquals(DataResult.Missing, mainColor(app))
    }
}
