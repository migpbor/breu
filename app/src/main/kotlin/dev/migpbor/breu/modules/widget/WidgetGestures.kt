package dev.migpbor.breu.modules.widget

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.StackView
import android.widget.TextView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import kotlin.math.abs

/** Holds the view of a widget, and decides when the widget may keep a gesture from the page. */
@SuppressLint("ViewConstructor")
internal class WidgetFrame(context: Context, val widget: View) : FrameLayout(context) {
    init {
        addView(widget)
    }

    /**
     * False while its page is not on screen. Views that move by themselves, such as a clock or a flipper, then stop, as
     * they do when the whole window is hidden, and keep what they drew last.
     */
    var isOnScreen = true
        set(value) {
            if (field == value) return
            field = value
            widget.isInvisible = !value
            if (isAttachedToWindow) widget.dispatchWindowVisibilityChanged(if (value) windowVisibility else GONE)
        }

    /** The page stays in the window, which is seen again when the user comes back to Breu on another page. */
    override fun dispatchWindowVisibilityChanged(visibility: Int) =
        super.dispatchWindowVisibilityChanged(if (isOnScreen) visibility else GONE)

    /** Android tells the widget about the window right after this and without asking the frame, so it is corrected then. */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post { if (!isOnScreen && isAttachedToWindow) widget.dispatchWindowVisibilityChanged(GONE) }
    }

    /** The widget asks for the whole gesture here. Only [keepGesture] may, or a sideways swipe would not reach the page. */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

    /** From now until the finger is lifted, the widget gets every move before the page does. */
    fun keepGesture() = parent.requestDisallowInterceptTouchEvent(true)

    /** Whether something under [finger] scrolls when it moves up or down by [distance]. */
    fun scrolls(finger: Offset, distance: Float) =
        scrolls(direction = if (distance < 0) 1 else -1, x = finger.x, y = finger.y)
}

private fun View.scrolls(direction: Int, x: Float, y: Float): Boolean = when {
    // It turns its cards with the same gesture, but does not count as scrolling.
    this is StackView -> true

    // It says that it scrolls when its text is cut, and yet ignores the finger.
    this is TextView -> false

    canScrollVertically(direction) -> true

    this is ViewGroup -> (0 until childCount).map(::getChildAt).any {
        val childX = x + scrollX - it.left
        val childY = y + scrollY - it.top
        it.isVisible && childX >= 0 && childX < it.width && childY >= 0 && childY < it.height &&
            it.scrolls(direction, childX, childY)
    }

    else -> false
}

/**
 * Shares the touches on a widget: a long press is Breu's, a sideways swipe goes to the page, and a move up or down goes
 * to the widget when it scrolls there, to nobody when it only scrolls the other way, and to the page when it does not
 * scroll at all. A tap is always the widget's.
 */
@Composable
internal fun Modifier.widgetGestures(frame: () -> WidgetFrame?, onLongPress: () -> Unit): Modifier {
    val currentLongPress by rememberUpdatedState(onLongPress)
    val haptics = LocalHapticFeedback.current
    return pointerInput(haptics) {
        // The first pass, because the widget takes a touch as soon as it gets it.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Keeps the page from timing the same long press where the widget ignores touches.
            awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
            try {
                val moved = withTimeout(viewConfiguration.longPressTimeoutMillis) { awaitMove(down) }
                if (moved != null && abs(moved.y) > abs(moved.x)) {
                    val widget = frame()
                    when {
                        widget == null -> Unit

                        widget.scrolls(down.position, moved.y) -> widget.keepGesture()

                        // The end of a list. Lifting the finger inside the widget would count as a tap.
                        widget.scrolls(down.position, -moved.y) -> consumeUntilUp(PointerEventPass.Main)
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentLongPress()
                // Lifting the finger must not count as a tap.
                consumeUntilUp(PointerEventPass.Initial)
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.consumeUntilUp(pass: PointerEventPass) {
    do {
        val event = awaitPointerEvent(pass)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

/** How far the finger was when it became a move, or null if it was lifted before. */
private suspend fun AwaitPointerEventScope.awaitMove(down: PointerInputChange): Offset? {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id }
        if (change == null || !change.pressed) return null
        val moved = change.position - down.position
        if (maxOf(abs(moved.x), abs(moved.y)) > viewConfiguration.touchSlop) return moved
    }
}
