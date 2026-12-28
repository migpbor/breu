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
 * @param backGesture how much of it, from the edge, Android's back gesture shares: a sideways swipe there is Android's.
 * @param reach all that reacts to the finger, from the edge, without the system bars.
 * @param left how much further to the right the page begins than its own margin.
 */
data class IndexStrip(val edge: IndexEdge, val backGesture: Dp, val reach: Dp, val left: Dp) {
    companion object {
        val None = IndexStrip(IndexEdge.Off, backGesture = 0.dp, reach = 0.dp, left = 0.dp)
    }
}

@Composable
internal fun indexStrip(edge: IndexEdge): IndexStrip {
    val gestures = WindowInsets.systemGestures.exclude(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val pixels = when (edge) {
        IndexEdge.Left -> gestures.getLeft(density, direction)
        IndexEdge.Right -> gestures.getRight(density, direction)
        IndexEdge.Off -> 0
    }
    val backGesture = with(density) { pixels.toDp() }
    val spacing = BreuTheme.spacing
    // The letters also react just inside that area, where they have the finger to themselves.
    val reach = backGesture + spacing.large
    val margin = BreuTheme.margins.left
    val taken = (reach + spacing.extraSmall - margin).coerceAtLeast(0.dp)
    return IndexStrip(edge, backGesture, reach, left = if (edge == IndexEdge.Left) taken else 0.dp)
}
