package dev.migpbor.breu.core.edit

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Takes a row of a list that the user puts in order, with the same vibration as a menu. The finger then moves it and does
 * nothing else.
 *
 * @param afterHold whether the finger has to hold it first. Not for a handle, which is only there to be dragged.
 */
@Composable
internal fun Modifier.draggedInOrder(afterHold: Boolean, onDrag: (Float) -> Unit, onDrop: () -> Unit): Modifier {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    return pointerInput(haptics, afterHold) {
        val take = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnDrag(0f)
        }
        val drop = { currentOnDrop() }
        if (afterHold) {
            detectDragGesturesAfterLongPress(onDragStart = {
                take()
            }, onDragEnd = drop, onDragCancel = drop) { change, by ->
                change.consume()
                currentOnDrag(by.y)
            }
        } else {
            detectVerticalDragGestures(onDragStart = { take() }, onDragEnd = drop, onDragCancel = drop) { change, by ->
                change.consume()
                currentOnDrag(by)
            }
        }
    }
}
