package dev.migpbor.breu.modules.widget

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Views such as a flipper move by themselves for as long as they are told that their window is visible. */
@RunWith(AndroidJUnit4::class)
class WidgetFrameTest {
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    private class Widget(context: Context) : View(context) {
        var window = GONE

        override fun onWindowVisibilityChanged(visibility: Int) {
            window = visibility
        }
    }

    private val widget = Widget(activity)
    private val frame = WidgetFrame(activity, FrameLayout(activity).apply { addView(widget) })

    private var changes = 0

    private fun attach() {
        activity.setContentView(frame)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** As Android does when the user comes to Breu or leaves it. Robolectric starts with a window that is not visible. */
    private fun showWindow(visible: Boolean) {
        val window = activity.window.decorView
        ReflectionHelpers.callInstanceMethod<Unit>(
            window.parent,
            "dispatchAppVisibility",
            ClassParameter.from(Boolean::class.javaPrimitiveType, visible),
            ClassParameter.from(Int::class.javaPrimitiveType, ++changes)
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(if (visible) View.VISIBLE else View.GONE, window.windowVisibility)
    }

    @Test
    fun aWidgetOffScreenRestsWhenBreuComesBack() {
        showWindow(true)
        attach()
        assertEquals(View.VISIBLE, widget.window)
        frame.isOnScreen = false
        assertEquals(View.GONE, widget.window)
        showWindow(false)
        showWindow(true)
        assertEquals(View.GONE, widget.window)
        frame.isOnScreen = true
        assertEquals(View.VISIBLE, widget.window)
    }

    @Test
    fun aWidgetOnScreenFollowsTheWindow() {
        showWindow(true)
        attach()
        showWindow(false)
        assertEquals(View.GONE, widget.window)
        showWindow(true)
        assertEquals(View.VISIBLE, widget.window)
    }

    @Test
    fun aWidgetThatStartsOffScreenRests() {
        showWindow(true)
        frame.isOnScreen = false
        attach()
        assertEquals(View.GONE, widget.window)
        frame.isOnScreen = true
        assertEquals(View.VISIBLE, widget.window)
    }
}
