package dev.migpbor.breu.core.nav

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One value that a finger moves and that settles by itself, in at most 200 ms, when the finger lets it go. */
@Stable
internal class Settling(private val scope: CoroutineScope, start: Float) {
    var value by mutableFloatStateOf(start)
        private set
    private var settling: Job? = null

    /** Moves with the finger. */
    fun moveTo(value: Float) {
        settling?.cancel()
        settling = null
        this.value = value
    }

    fun settleTo(target: Float, onEnd: () -> Unit = {}) {
        settling?.cancel()
        settling = scope.launch {
            animate(value, target, animationSpec = tween(SETTLE_MILLIS, easing = LinearOutSlowInEasing)) { now, _ ->
                value = now
            }
            onEnd()
        }
    }
}

/** Where the row of screens is while a finger moves it, counted in screens from the first one. */
@Stable
internal class PageSlide(scope: CoroutineScope, first: Int) {
    private val place = Settling(scope, first.toFloat())

    /** The screen that this comes to rest on. */
    private var target by mutableStateOf(first)

    /** Where the finger found the row, or null while no finger moves it. */
    private var grabbed: Float? = null

    /** With 0, 1 and so on, exactly on a screen. A change that no finger made, such as Back, is there at once. */
    fun position(current: Int): Float = if (target == current) place.value else current.toFloat()

    /** The finger is [distance] screens further than where it began, forward when it is positive. */
    fun follow(distance: Float, count: Int) {
        if (distance == 0f && grabbed == null) return
        val from = grabbed ?: place.value.also { grabbed = it }
        val lowest = (target - 1).coerceAtLeast(0).toFloat()
        val highest = (target + 1).coerceAtMost(count - 1).coerceAtLeast(0).toFloat()
        // Two quick swipes can leave the row further away than the next screen.
        place.moveTo((from + distance).coerceIn(minOf(lowest, from), maxOf(highest, from)))
    }

    /**
     * The finger was lifted far enough to go to [index]. The last part of a fast swipe comes only as it is lifted, so the
     * row may not have followed it yet, and [letGo] must still bring it there.
     */
    fun turnTo(index: Int) {
        if (grabbed == null) grabbed = place.value
        target = index
    }

    /** The finger is gone. */
    fun letGo() {
        if (grabbed == null) return
        grabbed = null
        place.settleTo(target.toFloat())
    }

    /** Goes to [current] with nothing on the way. */
    fun rest(current: Int) {
        grabbed = null
        target = current
        place.moveTo(current.toFloat())
    }

    /** Takes over a change that no finger made. */
    fun keepUpWith(current: Int) {
        if (target != current) rest(current)
    }
}

@Composable
internal fun rememberPageSlide(current: Int): PageSlide {
    val scope = rememberCoroutineScope()
    val slide = remember { PageSlide(scope, current) }
    SideEffect { slide.keepUpWith(current) }
    return slide
}

/**
 * The [screens] side by side, with the part of the row that [slide] says. The ones that were open, and the ones that a
 * swipe can reach, stay ready, so that each is drawn whole as it comes in. The others are not there at all.
 *
 * @param reachable whether a swipe changes the screen.
 */
@Composable
internal fun SlidingPages(
    screens: List<Screen>,
    current: Int,
    slide: PageSlide,
    reachable: Boolean,
    modifier: Modifier = Modifier,
    page: @Composable (Screen) -> Unit
) {
    val opened = remember { mutableStateSetOf<String>() }
    // The first page does not wait for the ones beside it.
    var firstIsDrawn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(2) { withFrameNanos {} }
        firstIsDrawn = true
    }
    val currentId = screens.getOrNull(current)?.id
    SideEffect { currentId?.let(opened::add) }
    // Nothing goes on moving when Breu comes back.
    val currentNow by rememberUpdatedState(current)
    LifecycleStartEffect(slide) { onStopOrDispose { slide.rest(currentNow) } }
    val kept = screens.indices.filter {
        it == current || screens[it].id in opened || (reachable && firstIsDrawn && abs(it - current) == 1)
    }
    Layout(
        modifier = modifier,
        content = {
            kept.forEach { index ->
                key(screens[index].id) {
                    val visible by remember(index, current, slide) {
                        derivedStateOf { abs(index - slide.position(current)) < 1f }
                    }
                    ScreenLayer(onScreen = visible, visible = { visible }) { page(screens[index]) }
                }
            }
        }
    ) { measurables, constraints ->
        val size = Constraints.fixed(constraints.maxWidth, constraints.maxHeight)
        val placeables = measurables.map { it.measure(size) }
        val forward = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { place, screen ->
                val index = kept[place]
                screen.placeWithLayer(0, 0) {
                    // On whole pixels, so that text and lines stay sharp on the way.
                    val x = (index - slide.position(current)) * constraints.maxWidth * forward
                    translationX = round(x)
                }
            }
        }
    }
}
