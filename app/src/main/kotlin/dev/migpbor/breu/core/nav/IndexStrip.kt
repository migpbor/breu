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
import dev.migpbor.breu.ui.theme.Spacing

/**
 * The room that the alphabet index takes beside the page.
 *
 * @param fromEdge the distance from the system bars at that edge to the letters. Android's back gesture starts there.
 */
data class IndexStrip(val edge: IndexEdge, val fromEdge: Dp) {
    /** How much narrower the page gets on each side. Its own margin is part of the strip. */
    val left: Dp
        get() = if (edge == IndexEdge.Left) taken else 0.dp
    val right: Dp
        get() = if (edge == IndexEdge.Right) taken else 0.dp

    private val taken
        get() = (fromEdge + Width + Spacing.extraSmall - Spacing.medium).coerceAtLeast(0.dp)

    companion object {
        val None = IndexStrip(IndexEdge.Off, fromEdge = 0.dp)

        /** The letters, and all that reacts to the finger. */
        val Width = Spacing.large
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
    return IndexStrip(edge, fromEdge = with(density) { pixels.toDp() })
}
