package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.migpbor.breu.ui.theme.Spacing

/** Calls [onSwipe] with 1 for the next page or -1 for the previous one. Nothing moves while the finger does. */
@Composable
internal fun Modifier.pageSwipe(onSwipe: (Int) -> Unit): Modifier {
    val threshold = with(LocalDensity.current) { Spacing.extraLarge.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    return draggable(
        state = rememberDraggableState { distance += it },
        orientation = Orientation.Horizontal,
        reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
        onDragStarted = { distance = 0f },
        onDragStopped = {
            when {
                distance <= -threshold -> onSwipe(1)
                distance >= threshold -> onSwipe(-1)
            }
        }
    )
}
