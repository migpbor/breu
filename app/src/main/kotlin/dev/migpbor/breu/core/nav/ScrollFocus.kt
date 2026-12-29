package dev.migpbor.breu.core.nav

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.scrollFocus
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.flow.first

/**
 * A line of a list where the focus can rest, as it is on screen. Headings are not among them.
 *
 * @param index counts only these, from the first one of the list.
 * @param top in pixels from the top of the list.
 * @param marked how much of the [height] the theme marks, from the top.
 */
@Immutable
internal data class Stop(val index: Int, val top: Int, val height: Int, val marked: Int = height)

/**
 * What a list shows now.
 *
 * @param bottom the height of the list, in pixels.
 * @param count how many stops the whole list has.
 * @param isPlaced false while a jump was asked for and the list is still where it was.
 */
@Immutable
internal data class ListInView(val stops: List<Stop>, val bottom: Int, val count: Int, val isPlaced: Boolean = true) {
    /** How many stops are above the top of the list, with the part of the one that is cut there. */
    val above = passed(0)

    /** The same for the bottom. */
    private val aboveBottom = passed(bottom)
    val below = count - aboveBottom
    val whole = aboveBottom - above

    private fun passed(edge: Int): Double =
        (stops.firstOrNull()?.index ?: 0) + stops.sumOf { ((edge - it.top) / it.height.toDouble()).coerceIn(0.0, 1.0) }
}

/**
 * Where the focus sets out from: the first stop, or the first app of the letter that the finger chose, which was then at
 * the top of the list.
 *
 * @param staysOnTop there was too little left below to go down the screen, so each stop has the focus at the top.
 */
@Immutable
internal data class FocusStart(val index: Int = 0, val staysOnTop: Boolean = false)

/**
 * The stop in focus. It goes down the screen by the same share as the list has gone from [start] to its end. So the
 * first stop has it at the top of the list, the last one at the end, and each of the others in between, in order. Above
 * [start] it stays at the top of the screen.
 */
internal fun ListInView.focused(start: FocusStart = FocusStart()): Stop? {
    if (stops.isEmpty()) return null
    val gone = above - start.index
    val share = if (gone <= 0 || start.staysOnTop) 0.0 else gone / (gone + below)
    val place = if (share == 0.0) above else start.index + (count - 1 - start.index) * share
    // At the top the whole stop below the edge, and at the bottom the whole one above it.
    val index = floor(place + 1 - CUT - (1 - 2 * CUT) * share).toInt()
    return stops[(index - stops.first().index).coerceIn(stops.indices)]
}

/** How much of a stop can be cut at an edge while it has the focus. */
private const val CUT = 0.1

/** A part of the height of a list, in pixels from its top. */
@Immutable
private data class Span(val top: Float, val height: Float, val marked: Float) {
    constructor(stop: Stop) : this(stop.top.toFloat(), stop.height.toFloat(), stop.marked.toFloat())

    fun towards(other: Span, share: Float) = Span(
        lerp(top, other.top, share),
        lerp(height, other.height, share),
        lerp(marked, other.marked, share)
    )
}

/**
 * The item in focus of a list that scrolls, which follows the scroll position. All of it comes from the layout of the
 * list, so nothing runs while the list is still. The theme gets it through [followsScroll].
 */
@Stable
internal class ScrollFocus(
    view: State<() -> ListInView>,
    start: FocusStart = FocusStart(),
    private val first: Int = start.index
) {
    private val inView by derivedStateOf { view.value() }
    private var start by mutableStateOf(start)

    /** Until the list is there. */
    private var chosen by mutableStateOf<Int?>(null)

    private val target: Stop? by derivedStateOf {
        val chosen = chosen
        if (chosen == null) inView.focused(this.start) else inView.stops.find { it.index == chosen }
    }

    /** The stop in focus. */
    val index: Int by derivedStateOf { chosen ?: target?.index ?: first }

    /** What was in focus in the last frame, which holds its place on screen until the focus sets out from there. */
    private var held by mutableStateOf<Span?>(null)
    private var rested by mutableStateOf<Int?>(null)

    /** On the way to another stop. */
    private var moving by mutableStateOf<Span?>(null)

    private val shown: Span? by derivedStateOf {
        val target = target
        when {
            target == null -> held
            moving != null -> moving
            rested == null || rested == target.index -> Span(target)
            else -> held
        }
    }

    /** What the theme marks, from top to bottom in pixels, without what is cut at the edges of the list. */
    val mark: ClosedFloatingPointRange<Float>? by derivedStateOf {
        shown?.let {
            val bottom = inView.bottom.toFloat()
            it.top.coerceIn(0f, bottom)..(it.top + it.marked).coerceIn(0f, bottom)
        }
    }

    /**
     * How close the stop [index] is to the focus, from 0 to 1 for the one it rests on. Each reader needs a state of its
     * own. Compose compares a derived state once for all who read it, so a row that comes on screen would otherwise hide
     * a change from the others. It also keeps a row that has no part in a change from being drawn again.
     */
    @Composable
    fun closenessTo(index: Int): () -> Float {
        val closeness = remember(this, index) { derivedStateOf { closeness(index) } }
        return closeness::value
    }

    /** Whether the focus is on the stop [index]. For a theme that changes the whole item at once, and not on the way. */
    @Composable
    fun isOn(index: Int): Boolean {
        val isOn by remember(this, index) { derivedStateOf { this.index == index } }
        return isOn
    }

    private fun closeness(index: Int): Float {
        val shown = shown ?: return 0f
        val stop = inView.stops.find { it.index == index } ?: return 0f
        val distance = abs(shown.top + shown.height / 2 - (stop.top + stop.height / 2f))
        return (1 - distance / stop.height).coerceIn(0f, 1f)
    }

    /** The list goes to the stop [index], which has the focus at once. Scrolling goes on from there. */
    fun choose(index: Int) {
        chosen = index
    }

    /** Moves the focus until this is canceled, and each time for at most 120 ms. */
    suspend fun follow(motion: Motion) {
        try {
            while (true) {
                snapshotFlow { inView to index }.first { (view, _) ->
                    arrive(view)
                    val target = target
                    val leaves = motion != Motion.None && rested != null && target != null && target.index != rested
                    if (!leaves) rest(keepsPlace = motion != Motion.None)
                    leaves
                }
                move()
                rest(keepsPlace = true)
            }
        } finally {
            rest(keepsPlace = false)
        }
    }

    private fun arrive(view: ListInView) {
        val chosen = chosen
        if (chosen != null) {
            if (!view.isPlaced || view.stops.isEmpty()) return
            start = FocusStart(chosen, staysOnTop = view.below < view.whole)
            this.chosen = null
        }
        // From either end the focus is the same without a letter.
        if (start != FocusStart() && (view.above == 0.0 || target?.index == view.count - 1)) start = FocusStart()
    }

    private fun rest(keepsPlace: Boolean) {
        val target = target
        moving = null
        held = target?.let(::Span) ?: held
        rested = target?.index.takeIf { keepsPlace }
    }

    /** The target may move, or be another one, before this ends. */
    private suspend fun move() {
        var now = held ?: return
        var last = withFrameNanos { it }
        val end = last + FOCUS_MILLIS * 1_000_000L
        while (true) {
            val frame = withFrameNanos { it }
            val target = target
            if (frame >= end || target == null) return
            now = now.towards(Span(target), (frame - last) / (end - last).toFloat())
            moving = now
            last = frame
        }
    }

    companion object {
        /** The new screen may show other stops before the list is there, so the one in focus is kept too. */
        fun saver(view: State<() -> ListInView>) = listSaver<ScrollFocus, Any>(
            save = { listOf(it.chosen ?: it.start.index, it.start.staysOnTop, it.index) },
            restore = { (start, staysOnTop, index) ->
                ScrollFocus(view, FocusStart(start as Int, staysOnTop as Boolean), index as Int)
            }
        )
    }
}

/** With the frames before and after it, the focus moves in at most 120 ms. */
internal const val FOCUS_MILLIS = 75

@Composable
private fun rememberScrollFocus(key: Any, view: () -> ListInView): ScrollFocus {
    val current = rememberUpdatedState(view)
    return rememberSaveable(key, saver = remember(key) { ScrollFocus.saver(current) }) { ScrollFocus(current) }
}

/** @param headings the places in the list, in order, of the items that never have the focus. */
@Composable
internal fun rememberScrollFocus(scroll: LazyListState, headings: List<Int> = emptyList()): ScrollFocus =
    rememberScrollFocus(scroll) {
        val layout = scroll.layoutInfo
        val items = layout.visibleItemsInfo
        ListInView(
            stops = items.mapNotNull { item ->
                val place = headings.binarySearch(item.index)
                // Not found, it is where the item would be, which is how many headings come before it.
                if (place >= 0 || item.size == 0) null else Stop(item.index + place + 1, item.offset, item.size)
            },
            bottom = layout.viewportEndOffset,
            count = layout.totalItemsCount - headings.size,
            isPlaced = items.firstOrNull()?.let {
                it.index == scroll.firstVisibleItemIndex && -it.offset == scroll.firstVisibleItemScrollOffset
            } ?: false
        )
    }

/**
 * The focus is a whole row.
 *
 * @param rows how many the whole list has, with the headings.
 * @param headings the rows, in order, that never have the focus.
 * @param marked how much of the height of an item the theme marks, for its width in pixels.
 */
@Composable
internal fun rememberScrollFocus(
    scroll: LazyGridState,
    rows: Int,
    headings: List<Int> = emptyList(),
    marked: (width: Int) -> Int
): ScrollFocus = rememberScrollFocus(scroll) {
    val layout = scroll.layoutInfo
    ListInView(
        stops = layout.visibleItemsInfo.groupBy { it.row }.mapNotNull { (row, items) ->
            val item = items.first()
            val place = headings.binarySearch(row)
            // Not found, it is where the row would be, which is how many headings come before it.
            if (place >= 0) return@mapNotNull null
            Stop(
                row + place + 1,
                item.offset.y,
                items.maxOf {
                    it.size.height
                }.coerceAtLeast(1),
                marked(item.size.width)
            )
        },
        bottom = layout.viewportEndOffset,
        count = rows - headings.size
    )
}

/** Goes on the list of [focus]. Moves the focus while the list is on screen, and gives it to the theme. */
@Composable
internal fun Modifier.followsScroll(focus: ScrollFocus): Modifier {
    // An item becomes a slat at once, so there is nothing to move.
    val motion = if (modulesAreSlats) Motion.None else LocalMotion.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(focus, motion, lifecycle) {
        // Nothing goes on moving when Breu comes back.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { focus.follow(motion) }
    }
    return scrollFocus { focus.mark }
}

/**
 * Draws a text up to [ratio] times larger, by its [closeness] to the focus, from 0 to 1. Its place is always the same, so
 * nothing else moves and nothing is laid out or composed again. A text that would leave its line gets less large.
 *
 * @param lines how wide the longest line of the text is, in pixels. Read only while drawing.
 * @param room how much further than its place the text may go.
 * @param upwards when there is something right below it.
 */
internal fun Modifier.largerInFocus(
    ratio: Float,
    lines: () -> Float,
    room: Dp,
    upwards: Boolean,
    closeness: () -> Float
): Modifier = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    val widest = constraints.maxWidth + room.toPx()
    val start = if (layoutDirection == LayoutDirection.Rtl) 1f else 0f
    layout(text.width, text.height) {
        text.placeRelativeWithLayer(0, 0) {
            val largest = minOf(ratio, widest / lines().coerceAtLeast(1f)).coerceAtLeast(1f)
            val scale = lerp(1f, largest, closeness())
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(start, if (upwards) 1f else 0.5f)
        }
    }
}
