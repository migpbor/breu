package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Why a part of a page matters now. [Focus] is the item in focus of a list, which follows its scroll. The first of these
 * wins over the next ones.
 */
enum class MattersNow { Typing, Focus, Next }

/** The one [place] that matters now on a page, in pixels, and why. */
@Immutable
internal data class Matter(val reason: MattersNow, val place: Rect)

/**
 * What the modules of a page tell its background, which decides how to draw it. Every place is in pixels from the top
 * left corner of the background. Read it only while drawing: a module that moves then draws the background again, and
 * composes nothing.
 */
@Stable
class PageMarks internal constructor() {
    private var background: LayoutCoordinates? = null
    private val matters = mutableStateListOf<Matters>()
    private val books = mutableStateListOf<Pair<Place, Float>>()

    /** The width that is empty on the left of the [content], in pixels. */
    internal var leftMargin by mutableStateOf(0f)
        private set

    /** Where the modules are, without the margins and the dots or tabs. Null until the page is placed. */
    internal var content by mutableStateOf<Rect?>(null)
        private set

    /** How much was read of the book of the page, from 0 to 1, or null without one. Of several, the first from the top. */
    internal val progress: Float?
        get() = books
            .mapNotNull { (place, fraction) -> place.onPage?.let { it.top to fraction } }
            .minByOrNull { (top, _) -> top }
            ?.second

    /**
     * The one place that matters now, or null. Of several with the same reason, it is the first from the top, and of
     * several lists the focus of the first one. The focus moves by itself between two items, for a moment.
     */
    internal val mattersNow: Matter?
        get() = matters
            .mapNotNull { (reason, place, part) -> place.onPage?.let { Triple(reason, it, part) } }
            .sortedWith(compareBy({ it.first }, { it.second.top }))
            .firstNotNullOfOrNull { (reason, place, part) -> part(place)?.let { Matter(reason, it) } }

    internal fun placeBackground(coordinates: LayoutCoordinates) {
        background = coordinates
    }

    /** The same while the whole page moves, so that nothing is drawn again for it. */
    internal fun onPage(coordinates: LayoutCoordinates): Rect? =
        background?.takeIf { it.isAttached }?.localBoundingBoxOf(coordinates, clipBounds = false)

    internal fun placeContent(coordinates: LayoutCoordinates, margin: Float) {
        content = onPage(coordinates)
        leftMargin = margin
    }

    /** Gives the function that takes it back. */
    internal fun addProgress(place: Place, fraction: Float): () -> Unit = books.adding(place to fraction)

    /**
     * Gives the function that takes it back.
     *
     * @param part what matters of the place, or null for nothing.
     */
    internal fun addMatter(reason: MattersNow, place: Place, part: (Rect) -> Rect? = { it }): () -> Unit =
        matters.adding(Matters(reason, place, part))

    private data class Matters(val reason: MattersNow, val place: Place, val part: (Rect) -> Rect?)

    private fun <T> MutableList<T>.adding(item: T): () -> Unit {
        add(item)
        return { remove(item) }
    }
}

/** Where something is on its page, also the part that is cut. Null outside a page. */
@Stable
internal class Place {
    var onPage by mutableStateOf<Rect?>(null)

    /**
     * For a module, gives the pixels up to the line above it, or null in the first line of its page. It is null itself
     * when nobody says it. Read it while drawing.
     */
    var gapAbove: (() -> Int?)? = null
}

private fun Modifier.keepsIn(place: Place, marks: PageMarks?) =
    if (marks == null) this else onGloballyPositioned { place.onPage = marks.onPage(it) }

/** Null outside a page, such as in the settings. */
internal val LocalPageMarks = staticCompositionLocalOf<PageMarks?> { null }

/** Modules that are not on a page of their own, so the background of the screen shows nothing of them. */
@Composable
fun BreuPreview(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPageMarks provides null, content = content)

/** The module around what is drawn, or null outside one. */
internal val LocalModulePlace = staticCompositionLocalOf<Place?> { null }

/** Knows where [content] is, without changing its size. */
@Composable
internal fun ModulePlace(content: @Composable (Place) -> Unit) {
    val place = remember { Place() }
    Box(Modifier.keepsIn(place, LocalPageMarks.current), propagateMinConstraints = true) { content(place) }
}

/**
 * Tells the background of the page where its modules are. It goes after the margins of the page.
 *
 * @param leftMargin how much of the width on the left of this is empty, and free for the background to draw in.
 */
@Composable
fun Modifier.pageContent(leftMargin: Dp): Modifier {
    val marks = LocalPageMarks.current ?: return this
    val margin = with(LocalDensity.current) { leftMargin.toPx() }
    return onGloballyPositioned { marks.placeContent(it, margin) }
}

/**
 * Says that this is what matters now on the page, and the theme decides whether and how to show it. Only one place is
 * shown at a time. Screen readers say nothing about it.
 *
 * @param reason null while it does not matter.
 */
@Composable
fun Modifier.mattersNow(reason: MattersNow?): Modifier {
    val marks = LocalPageMarks.current
    // Without a reason nothing is measured, so a row can also be in a window over the page, such as an open folder.
    if (marks == null || reason == null) return this
    val place = remember { Place() }
    DisposableEffect(marks, reason) {
        val remove = marks.addMatter(reason, place)
        onDispose { remove() }
    }
    return keepsIn(place, marks).then(ForgetsUnplaced(place))
}

/** What is composed but no longer placed, such as a row that does not fit any more, is nowhere on the page. */
private data class ForgetsUnplaced(val place: Place) : ModifierNodeElement<ForgetsUnplaced.Node>() {
    override fun create() = Node(place)

    override fun update(node: Node) {
        node.place = place
    }

    class Node(var place: Place) :
        Modifier.Node(),
        UnplacedAwareModifierNode {
        override fun onUnplaced() {
            place.onPage = null
        }
    }
}

/**
 * Goes on a list that scrolls and says which part of its height has the focus.
 *
 * @param mark in pixels from the top of the list. Read only while drawing, so its changes compose nothing.
 */
@Composable
internal fun Modifier.scrollFocus(mark: () -> ClosedFloatingPointRange<Float>?): Modifier {
    val marks = LocalPageMarks.current ?: return this
    val current by rememberUpdatedState(mark)
    val place = remember { Place() }
    DisposableEffect(marks) {
        val remove = marks.addMatter(MattersNow.Focus, place) { list ->
            current()?.let { list.copy(top = list.top + it.start, bottom = list.top + it.endInclusive) }
        }
        onDispose { remove() }
    }
    return keepsIn(place, marks)
}
