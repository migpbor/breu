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
import kotlin.math.sign

/**
 * What moves with the finger, always by a distance from where it began. Zero puts it back.
 *
 * @param sideways the page, by a part of its width that is positive towards the next page.
 * @param up the search, by pixels.
 * @param button the upper part of the shortcut button, from 0 to 1, when lifting the finger does its action.
 * @param letGo the finger is gone, after what the swipe does.
 */
internal class FollowsFinger(
    val sideways: (Float) -> Unit,
    val up: (Float) -> Unit,
    val button: (Float) -> Unit,
    val letGo: () -> Unit
)

/**
 * The swipes that belong to the page: [onSwipeUp], and [onSwipe] with 1 for the next page or -1 for the previous one,
 * unless it is null. A sideways swipe that began on one of the [stacks] goes there first, and a swipe up that began on
 * the shortcut button, as [button] says, only calls [onButtonSwipeUp]. One gesture is only one of them, the direction in
 * which it went further. What scrolls inside the page takes its own drags first.
 *
 * @param follows moves with the finger what the swipe would change, or null when nothing moves before it is lifted.
 */
@Composable
internal fun Modifier.pageGestures(
    stacks: Stacks,
    button: ButtonTouch,
    onSwipe: ((Int) -> Unit)?,
    onSwipeUp: () -> Unit,
    onButtonSwipeUp: () -> Unit,
    follows: FollowsFinger? = null
): Modifier {
    val currentFollows by rememberUpdatedState(follows)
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
            val slop = viewConfiguration.touchSlop
            val follow = { moved: Offset ->
                val forward = if (mirrored) moved.x else -moved.x
                val sideways = abs(moved.x) >= abs(moved.y)
                val toPage = sideways && currentOnSwipe != null && onStack?.canStep(stepOf(forward)) != true
                currentFollows?.let {
                    it.sideways(if (toPage) forward.beyond(slop) / size.width else 0f)
                    val up = if (sideways) 0f else (-moved.y - slop).coerceAtLeast(0f)
                    it.up(if (onButton) 0f else up)
                    it.button(if (onButton) (up / SwipeDistance.toPx()).coerceAtMost(1f) else 0f)
                }
                Unit
            }
            try {
                val moved = awaitSwipe(down, follow) ?: return@awaitEachGesture
                val threshold = SwipeDistance.toPx() + slop
                if (abs(moved.x) >= abs(moved.y)) {
                    val forward = if (mirrored) moved.x else -moved.x
                    val step = stepOf(forward)
                    if (abs(forward) >= threshold && onStack?.step(step) != true) currentOnSwipe?.invoke(step)
                } else if (moved.y <= -threshold) {
                    if (onButton) currentOnButtonSwipeUp() else currentOnSwipeUp()
                }
            } finally {
                currentFollows?.letGo?.invoke()
            }
        }
    }
}

private fun stepOf(forward: Float) = if (forward > 0) 1 else -1

/** Without the first [slop], so that nothing jumps when the finger starts to count as moving. */
private fun Float.beyond(slop: Float) = sign * (abs(this) - slop).coerceAtLeast(0f)

/**
 * How far the finger was from [down] when it was lifted. Null when it did not move, or when a module or Android took the
 * gesture. Tells every move to [onMove]. From the first one on, nothing below counts it as a tap or a long press.
 */
private suspend fun AwaitPointerEventScope.awaitSwipe(down: PointerInputChange, onMove: (Offset) -> Unit): Offset? {
    var swiping = false
    while (true) {
        val change = awaitPointerEvent().changes.find { it.id == down.id }
        if (change == null || change.isConsumed) return null
        val moved = change.position - down.position
        if (!change.pressed) return moved.takeIf { swiping }
        swiping = swiping || maxOf(abs(moved.x), abs(moved.y)) > viewConfiguration.touchSlop
        if (swiping) {
            change.consume()
            onMove(moved)
        }
    }
}

/** How far the finger must move, the same in every theme. */
private val SwipeDistance = 32.dp
