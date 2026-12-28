package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize

/** Why a part of a page matters now. The first of these wins over the next ones. */
enum class MattersNow { Typing, Next }

/** How much was read of the book of the module at [place]. The [fraction] is 1 for a finished book. */
@Immutable
data class PlacedProgress(val place: Rect, val fraction: Float)

/**
 * What the modules of a page tell its background, which decides how to draw it. Every place is in pixels from the top
 * left corner of the background. Read it only while drawing: a module that moves then draws the background again, and
 * composes nothing.
 */
@Stable
class PageMarks internal constructor() {
    private var origin by mutableStateOf(Offset.Zero)
    private var contentInRoot by mutableStateOf<Rect?>(null)
    private val matters = mutableStateListOf<Pair<MattersNow, Place>>()
    private val books = mutableStateListOf<Pair<Place, Float>>()

    /** The width that is empty on the left of the [content], in pixels. */
    internal var leftMargin by mutableStateOf(0f)
        private set

    /** Where the modules are, without the margins and the dots or tabs. Null until the page is placed. */
    internal val content: Rect?
        get() = contentInRoot?.translate(-origin)

    /** Where the modules begin, in the same pixels as [Place.inRoot]. Null until the page is placed. */
    internal val contentTopInRoot: Float?
        get() = contentInRoot?.top

    /** Of every book that has its progress on the page. */
    internal val progress: List<PlacedProgress>
        get() = books.mapNotNull { (place, fraction) -> place.onPage()?.let { PlacedProgress(it, fraction) } }

    /** The one place that matters now, or null. Of several with the same reason, it is the first from the top. */
    internal val mattersNow: Rect?
        get() = matters
            .mapNotNull { (reason, place) -> place.onPage()?.let { reason to it } }
            .minWithOrNull(compareBy({ it.first }, { it.second.top }))
            ?.second

    private fun Place.onPage() = inRoot?.translate(-origin)

    internal fun placeBackground(coordinates: LayoutCoordinates) {
        origin = coordinates.positionInRoot()
    }

    internal fun placeContent(coordinates: LayoutCoordinates, margin: Float) {
        contentInRoot = coordinates.inRoot()
        leftMargin = margin
    }

    /** Gives the function that takes it back. */
    internal fun addProgress(place: Place, fraction: Float): () -> Unit = books.adding(place to fraction)

    /** Gives the function that takes it back. */
    internal fun addMatter(reason: MattersNow, place: Place): () -> Unit = matters.adding(reason to place)

    private fun <T> MutableList<T>.adding(item: T): () -> Unit {
        add(item)
        return { remove(item) }
    }
}

/** Where something is on screen, also the part that is cut. */
@Stable
internal class Place {
    var inRoot by mutableStateOf<Rect?>(null)
}

private fun LayoutCoordinates.inRoot() = Rect(positionInRoot(), size.toSize())

private fun Modifier.keepsIn(place: Place) = onGloballyPositioned { place.inRoot = it.inRoot() }

/** Null outside a page, such as in the settings. */
internal val LocalPageMarks = staticCompositionLocalOf<PageMarks?> { null }

/** The module around what is drawn, or null outside one. */
internal val LocalModulePlace = staticCompositionLocalOf<Place?> { null }

/** Knows where [content] is, without changing its size. */
@Composable
internal fun ModulePlace(content: @Composable (Place) -> Unit) {
    val place = remember { Place() }
    Box(Modifier.keepsIn(place), propagateMinConstraints = true) { content(place) }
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
    val marks = LocalPageMarks.current ?: return this
    val place = remember { Place() }
    DisposableEffect(marks, reason) {
        val remove = reason?.let { marks.addMatter(it, place) }
        onDispose { remove?.invoke() }
    }
    return keepsIn(place)
}
