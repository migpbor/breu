package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Where the finger opens the alphabet index, beside the page. The letters show only while the finger is on them, so at
 * the right the page takes the room up to its own margin and this lies over the end of its rows. Every row begins at
 * the left, so there the page stays clear of it.
 *
 * @param fromEdge the distance from the system bars at that edge. Android's back gesture starts there.
 * @param width all that reacts to the finger.
 * @param left how much further to the right the page begins than its own margin.
 */
data class IndexStrip(val edge: IndexEdge, val fromEdge: Dp, val width: Dp, val left: Dp) {
    companion object {
        val None = IndexStrip(IndexEdge.Off, fromEdge = 0.dp, width = 0.dp, left = 0.dp)
    }
}

@Composable
internal fun indexStrip(edge: IndexEdge): IndexStrip {
    val backGesture = WindowInsets.systemGestures.exclude(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val pixels = when (edge) {
        IndexEdge.Left -> backGesture.getLeft(density, direction)
        IndexEdge.Right -> backGesture.getRight(density, direction)
        IndexEdge.Off -> 0
    }
    val fromEdge = with(density) { pixels.toDp() }
    val spacing = BreuTheme.spacing
    val width = spacing.large
    val margin = BreuTheme.margins.left
    val taken = (fromEdge + width + spacing.extraSmall - margin).coerceAtLeast(0.dp)
    return IndexStrip(edge, fromEdge, width, left = if (edge == IndexEdge.Left) taken else 0.dp)
}
