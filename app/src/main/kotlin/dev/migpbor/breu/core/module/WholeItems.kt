package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints

/**
 * As many of [items] as fit in the height of the module, one below the other, and never half of one. Only the first one
 * may be cut, when there is no room even for it. It does not scroll.
 */
@Composable
fun <T> WholeItems(items: List<T>, key: (T) -> Any, modifier: Modifier = Modifier, item: @Composable (T) -> Unit) =
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        var height = 0
        val shown = items.asSequence()
            .map { value -> subcompose(key(value)) { item(value) }.map { it.measure(loose) } }
            .takeWhile { row ->
                val rowHeight = row.sumOf { it.height }
                (height == 0 || height + rowHeight <= constraints.maxHeight).also { if (it) height += rowHeight }
            }
            .flatten()
            .toList()
        layout(constraints.maxWidth, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var top = 0
            shown.forEach {
                it.placeRelative(0, top)
                top += it.height
            }
        }
    }
