package dev.migpbor.breu.core.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope

/** The search on its way up from the bottom edge, with the finger or after it. */
@Stable
class SearchPull internal constructor(scope: CoroutineScope) {
    /** How much of it is up, in pixels. */
    private val raised = Settling(scope, 0f)
    private var height by mutableIntStateOf(0)
    private var opens by mutableStateOf(false)

    /** Whether it is between the bottom edge and its place. */
    var isMoving by mutableStateOf(false)
        private set
    private var held = false

    internal fun follow(distance: Float) {
        if (distance == 0f && !held) return
        held = true
        isMoving = true
        opens = false
        raised.moveTo(distance.coerceAtMost(height.toFloat()))
    }

    /** The finger was lifted far enough. */
    internal fun open() {
        opens = held
    }

    internal fun letGo() {
        if (!held) return
        held = false
        raised.settleTo(if (opens) height.toFloat() else 0f, onEnd = ::rest)
    }

    /** Goes where it was going with nothing on the way. */
    internal fun rest() {
        held = false
        isMoving = false
        opens = false
        raised.moveTo(0f)
    }

    /** Something else closed the search, or opened another screen, while this was on its way. */
    internal fun keepUpWith(isOpen: Boolean) {
        if (opens && !held && !isOpen) rest()
    }

    /** Knows how far there is to go. It goes around the whole screen. */
    internal fun Modifier.measuresPull(): Modifier = onSizeChanged { height = it.height }

    internal fun Modifier.pulledUp(): Modifier = graphicsLayer {
        // On whole pixels, so that text stays sharp on the way.
        translationY = if (isMoving) round(height - raised.value) else 0f
    }
}

/** @param isOpen whether the search is open, on its way or not. */
@Composable
internal fun rememberSearchPull(isOpen: Boolean): SearchPull {
    val scope = rememberCoroutineScope()
    val pull = remember { SearchPull(scope) }
    SideEffect { pull.keepUpWith(isOpen) }
    // Nothing goes on moving when Breu comes back.
    LifecycleStartEffect(pull) { onStopOrDispose { pull.rest() } }
    return pull
}
