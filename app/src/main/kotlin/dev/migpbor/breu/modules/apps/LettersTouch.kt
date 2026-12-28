package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Dp
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.nav.IndexStrip
import kotlin.math.abs
import kotlin.math.floor

/**
 * The finger at the edge of the letters. What is below must get this as its [ViewConfiguration]: a hold that begins at
 * the edge opens the letters, so nothing below may time it as a long press of its own.
 */
internal class LettersTouch(private val base: ViewConfiguration) : ViewConfiguration by base {
    /** The letter under the finger, while the letters have it. */
    var letter by mutableStateOf<String?>(null)

    /** Whether the last finger went down at the edge. */
    var atTheEdge = false

    val holdMillis get() = base.longPressTimeoutMillis
    override val longPressTimeoutMillis get() = if (atTheEdge) NEVER else base.longPressTimeoutMillis

    private companion object {
        /** Longer than any finger stays. */
        const val NEVER = 3_600_000L
    }
}

/** What a sideways slide from the edge does. One that goes further up or down always opens the letters. */
private enum class Sideways {
    OpensLetters,

    /** Nothing here, because Android's back gesture may take it, until it goes further up or down. */
    WaitsForAndroid,
    GoesToPage
}

/**
 * Gives the letters every finger that goes down on the [strip], from the last pixel of the screen, and then slides or
 * stays there. It sees the finger before anything inside, so neither the page nor a module gets the slide, but a tap
 * stays theirs. A sideways swipe where Android's back gesture begins is left to Android, and one above or below the
 * letters, when they are few, to the page.
 *
 * @param bottom what is below the page, without the system bars, and has no letters beside it.
 * @param spacing the most room that one letter takes.
 * @param onLetter the finger is on a new letter.
 */
@Composable
internal fun Modifier.opensLetters(
    touch: LettersTouch,
    initials: List<String>,
    strip: IndexStrip,
    bottom: Dp,
    spacing: Dp,
    onLetter: (index: Int) -> Unit
): Modifier {
    val currentInitials by rememberUpdatedState(initials)
    val currentStrip by rememberUpdatedState(strip)
    val currentBottom by rememberUpdatedState(bottom)
    val currentSpacing by rememberUpdatedState(spacing)
    val currentOnLetter by rememberUpdatedState(onLetter)
    val insets by rememberUpdatedState(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    val direction by rememberUpdatedState(LocalLayoutDirection.current)
    return pointerInput(touch) {
        fun top() = insets.getTop(this)

        fun height() = size.height - top() - insets.getBottom(this) - currentBottom.toPx()

        /** How far [place] is from the system bars at the edge, less than zero over them. */
        fun fromEdge(place: Offset) = if (currentStrip.edge == IndexEdge.Right) {
            size.width - insets.getRight(this, direction) - place.x
        } else {
            place.x - insets.getLeft(this, direction)
        }

        /** The place of the letter at [y], below zero or past the last one when there is none. */
        fun letterAt(y: Float): Int {
            val count = currentInitials.size
            val each = minOf(height() / count, currentSpacing.toPx())
            val first = top() + (height() - each * count) / 2
            return floor((y - first) / each).toInt()
        }

        fun follow(y: Float) {
            val all = currentInitials
            if (all.isEmpty()) return
            val index = letterAt(y).coerceIn(all.indices)
            if (all[index] == touch.letter) return
            touch.letter = all[index]
            currentOnLetter(index)
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val fromEdge = fromEdge(down.position)
            val y = down.position.y - top()
            touch.atTheEdge =
                currentInitials.isNotEmpty() && fromEdge < currentStrip.reach.toPx() && y >= 0 && y < height()
            if (!touch.atTheEdge) return@awaitEachGesture
            val sideways = when {
                fromEdge < currentStrip.backGesture.toPx() -> Sideways.WaitsForAndroid
                letterAt(down.position.y) in currentInitials.indices -> Sideways.OpensLetters
                else -> Sideways.GoesToPage
            }
            var place = awaitSlideOrHold(down, touch.holdMillis, sideways) ?: return@awaitEachGesture
            try {
                while (true) {
                    follow(place.y)
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    place = change.position
                }
            } finally {
                touch.letter = null
            }
        }
    }
}

/**
 * Where the finger is once it slides or has stayed for [holdMillis], or null when it was lifted before, or when Android
 * or the page takes it. A finger that has moved no longer counts as one that stays, however slow it is.
 */
private suspend fun AwaitPointerEventScope.awaitSlideOrHold(
    down: PointerInputChange,
    holdMillis: Long,
    sideways: Sideways
): Offset? {
    val slop = viewConfiguration.touchSlop
    var change = down
    val moved = withTimeoutOrNull(holdMillis) {
        do {
            change = awaitMoveOf(down) ?: return@withTimeoutOrNull false
        } while (maxOf(change.sideways(down), change.upOrDown(down)) <= slop)
        true
    }
    if (moved == null) return change.position
    if (!moved) return null
    while (true) {
        val upOrDown = change.upOrDown(down)
        val slides = upOrDown > slop && upOrDown > change.sideways(down)
        if (!slides && sideways == Sideways.GoesToPage) return null
        change.consume()
        if (slides || sideways == Sideways.OpensLetters) return change.position
        change = awaitMoveOf(down) ?: return null
    }
}

/** The next move of the finger that went [down], or null when it was lifted or something else took it. */
private suspend fun AwaitPointerEventScope.awaitMoveOf(down: PointerInputChange): PointerInputChange? =
    awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id }
        ?.takeIf { it.pressed && !it.isConsumed }

private fun PointerInputChange.sideways(down: PointerInputChange) = abs(position.x - down.position.x)

private fun PointerInputChange.upOrDown(down: PointerInputChange) = abs(position.y - down.position.y)
