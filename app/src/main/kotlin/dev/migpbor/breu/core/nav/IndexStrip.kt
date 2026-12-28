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
 * The room that the alphabet index takes beside the page.
 *
 * @param fromEdge the distance from the system bars at that edge to the letters. Android's back gesture starts there.
 * @param width the letters, and all that reacts to the finger.
 * @param taken how much narrower the page gets on that side. Its own margin is part of the strip.
 */
data class IndexStrip(val edge: IndexEdge, val fromEdge: Dp, val width: Dp, private val taken: Dp) {
    val left: Dp
        get() = if (edge == IndexEdge.Left) taken else 0.dp
    val right: Dp
        get() = if (edge == IndexEdge.Right) taken else 0.dp

    /** How much of the left [margin] of the page stays empty beside the letters, which are over the rest of it. */
    fun freeLeftMargin(margin: Dp): Dp =
        if (edge == IndexEdge.Left) (left + margin - fromEdge - width).coerceAtLeast(0.dp) else margin

    companion object {
        val None = IndexStrip(IndexEdge.Off, fromEdge = 0.dp, width = 0.dp, taken = 0.dp)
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
    val taken = (fromEdge + width + spacing.extraSmall - spacing.medium).coerceAtLeast(0.dp)
    return IndexStrip(edge, fromEdge, width, taken)
}
