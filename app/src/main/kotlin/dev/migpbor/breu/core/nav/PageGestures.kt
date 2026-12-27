package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * The swipes that belong to the page: [onSwipeUp], and [onSwipe] with 1 for the next page or -1 for the previous one,
 * unless it is null. A sideways swipe that began on one of the [stacks] goes there first, and a swipe up that began on
 * the shortcut button, as [button] says, only calls [onButtonSwipeUp]. One gesture is only one of them, the direction in
 * which it went further, and nothing moves while the finger does. What scrolls inside the page takes its own drags
 * first.
 */
@Composable
internal fun Modifier.pageGestures(
    stacks: Stacks,
    button: ButtonTouch,
    onSwipe: ((Int) -> Unit)?,
    onSwipeUp: () -> Unit,
    onButtonSwipeUp: () -> Unit
): Modifier {
    val currentOnSwipe by rememberUpdatedState(onSwipe)
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val currentOnButtonSwipeUp by rememberUpdatedState(onButtonSwipeUp)
    val mirrored by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    // The part of Android's gesture area at the bottom edge that is above the system bars, where this is drawn.
    val systemGestures by rememberUpdatedState(
        WindowInsets.mandatorySystemGestures.exclude(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    )
    return pointerInput(stacks, button) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.y >= size.height - systemGestures.getBottom(this)) return@awaitEachGesture
            val onStack = stacks.touchedBy(down.id)
            val onButton = button.began(down.id)
            val moved = awaitSwipe(down) ?: return@awaitEachGesture
            val threshold = SwipeDistance.toPx() + viewConfiguration.touchSlop
            if (abs(moved.x) >= abs(moved.y)) {
                val forward = if (mirrored) moved.x else -moved.x
                val step = if (forward > 0) 1 else -1
                if (abs(forward) >= threshold && onStack?.invoke(step) != true) currentOnSwipe?.invoke(step)
            } else if (moved.y <= -threshold) {
                if (onButton) currentOnButtonSwipeUp() else currentOnSwipeUp()
            }
        }
    }
}

/**
 * How far the finger was from [down] when it was lifted. Null when it did not move, or when a module or Android took the
 * gesture. From the first move on, nothing below counts it as a tap or a long press.
 */
private suspend fun AwaitPointerEventScope.awaitSwipe(down: PointerInputChange): Offset? {
    var swiping = false
    while (true) {
        val change = awaitPointerEvent().changes.find { it.id == down.id }
        if (change == null || change.isConsumed) return null
        val moved = change.position - down.position
        if (!change.pressed) return moved.takeIf { swiping }
        swiping = swiping || maxOf(abs(moved.x), abs(moved.y)) > viewConfiguration.touchSlop
        if (swiping) change.consume()
    }
}

/** How far the finger must move, the same in every theme. */
private val SwipeDistance = 32.dp
