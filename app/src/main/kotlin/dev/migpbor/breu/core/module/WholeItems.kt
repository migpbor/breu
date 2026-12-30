package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints

/**
 * As many of [items] as fit in the height of the module, one below the other, and never half of one. Only the first one
 * may be cut, when there is no room even for it. It does not scroll.
 *
 * @param heading above them, or null.
 * @param hidden what says how many of them did not fit, at the end of the line of the [heading].
 */
@Composable
fun <T> WholeItems(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    heading: (@Composable () -> Unit)? = null,
    hidden: (@Composable (count: Int) -> Unit)? = null,
    item: @Composable (T) -> Unit
) = SubcomposeLayout(modifier) { constraints ->
    val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
    val above = heading?.let { subcompose(Part.Heading, it) }.orEmpty().map { it.measure(loose.copy(minWidth = 0)) }
    val top = above.maxOfOrNull { it.height } ?: 0
    var height = top
    val shown = items.asSequence()
        .map { value -> subcompose(key(value)) { item(value) }.map { it.measure(loose) } }
        .takeWhile { row ->
            val rowHeight = row.sumOf { it.height }
            (height == top || height + rowHeight <= constraints.maxHeight).also { if (it) height += rowHeight }
        }
        .toList()
    val left = items.size - shown.size
    val beside = if (hidden == null || left == 0) {
        emptyList()
    } else {
        subcompose(Part.Hidden) { hidden(left) }.map { it.measure(loose.copy(minWidth = 0)) }
    }
    layout(constraints.maxWidth, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
        above.forEach { it.placeRelative(0, 0) }
        beside.forEach { it.placeRelative(constraints.maxWidth - it.width, (top - it.height) / 2) }
        var next = top
        shown.flatten().forEach {
            it.placeRelative(0, next)
            next += it.height
        }
    }
}

private enum class Part { Heading, Hidden }
