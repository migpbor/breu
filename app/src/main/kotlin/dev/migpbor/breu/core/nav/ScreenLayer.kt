package dev.migpbor.breu.core.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import dev.migpbor.breu.core.module.LocalOnScreen
import dev.migpbor.breu.data.motion.Motion

/** How screens change now: what the user chose, or [Motion.None] while Android has its animations off. */
val LocalMotion = staticCompositionLocalOf { Motion.None }

/**
 * A screen or a page that stays ready while another one is in front.
 *
 * @param onScreen whether it is the one in front. Otherwise its lifecycle is not started, so its modules read nothing,
 * and screen readers do not find it.
 * @param visible whether any of it can be seen. Otherwise it is not drawn and nothing can touch it.
 */
@Composable
internal fun ScreenLayer(
    onScreen: Boolean,
    visible: () -> Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val owner = rememberLifecycleOwner(if (onScreen) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)
    CompositionLocalProvider(
        LocalLifecycleOwner provides owner,
        LocalOnScreen provides (LocalOnScreen.current && visible())
    ) {
        Box(
            modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val screen = measurable.measure(constraints)
                    layout(screen.width, screen.height) { if (visible()) screen.place(0, 0) }
                }
                .then(if (onScreen) Modifier else Modifier.clearAndSetSemantics {}),
            propagateMinConstraints = true
        ) { content() }
    }
}

/** A screen that fades in over the one [from] which the user came. */
@Stable
internal class Fade<T>(from: T?) {
    /** Stays below until the end. Null when there is nothing to fade over. */
    var from by mutableStateOf(from)
        private set

    val isRunning: Boolean
        get() = from != null

    private val progress = Animatable(if (from == null) 1f else 0f)
    val alpha: Float
        get() = if (isRunning) progress.value else 1f

    suspend fun run() {
        if (isRunning) progress.animateTo(1f, tween(FADE_MILLIS, easing = LinearEasing))
        finish()
    }

    fun finish() {
        from = null
    }
}

/**
 * The fade of the change to [current], which is over at once without motion and for what is there from the start.
 *
 * @param fades whether this change is one that fades.
 */
@Composable
internal fun <T : Any> rememberFade(current: T, fades: (from: T, to: T) -> Boolean): Fade<T> {
    val motion = LocalMotion.current
    val last = remember { arrayOf<Any?>(null) }
    val fade = remember(current) {
        @Suppress("UNCHECKED_CAST")
        val from = last[0] as T?
        Fade(from?.takeIf { motion == Motion.Subtle && fades(it, current) })
    }
    SideEffect { last[0] = current }
    LaunchedEffect(fade) { fade.run() }
    // Nothing goes on moving when Breu comes back.
    LifecycleStartEffect(fade) { onStopOrDispose { fade.finish() } }
    return fade
}

/** Draws this over what is below as much as [fade] is done. */
internal fun Modifier.fadesIn(fade: Fade<*>): Modifier = graphicsLayer { alpha = fade.alpha }

/** With the frames that start and end it, a fade takes at most 120 ms. */
internal const val FADE_MILLIS = 90

/** With the frames that start and end it, what the finger let go settles in at most 200 ms. */
internal const val SETTLE_MILLIS = 160
