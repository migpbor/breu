package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp

// The marks beside the name of an app, with the sizes of docs/design/fresta/app-markers.html. All that the user can
// choose take the same place, so the names line up the same with any of them. They start at its left edge, as the other
// content of a page does.

private val PlaceWidth = 14.dp
private val PlaceHeight = 20.dp

@Composable
private fun InPlace(modifier: Modifier, width: Dp = PlaceWidth, draw: DrawScope.() -> Unit) =
    Spacer(modifier.size(width, PlaceHeight).drawBehind(draw))

/** At the left edge and in the middle of the height. */
private fun DrawScope.drawBlock(color: Color, width: Dp, height: Dp) =
    drawRect(color, Offset(0f, (size.height - height.toPx()) / 2), Size(width.toPx(), height.toPx()))

/** Through [points] in dp, from the top left corner of the place. */
private fun DrawScope.drawShape(color: Color, vararg points: Pair<Float, Float>) {
    val path = Path().apply {
        points.forEachIndexed { index, (x, y) ->
            if (index == 0) moveTo(x.dp.toPx(), y.dp.toPx()) else lineTo(x.dp.toPx(), y.dp.toPx())
        }
        close()
    }
    drawPath(path, color)
}

/** A narrow opening with light behind it, as the line of the page in Fresta. */
internal object SlitMarker : AppMarkerVariant {
    override val id = "slit"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) =
        InPlace(modifier) { drawBlock(color, width = 4.dp, height = PlaceHeight) }
}

/** The slit lying down, as in docs/design/persiana, which is wider than the others. Only a theme chooses it. */
internal object LyingSlitMarker : AppMarkerVariant {
    override val id = "lying_slit"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) =
        InPlace(modifier, Length) { drawBlock(color, width = Length, height = 4.dp) }

    private val Length = 18.dp
}

/** Light that opens over the floor. */
internal object BeamMarker : AppMarkerVariant {
    override val id = "beam"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) =
        InPlace(modifier) { drawShape(color, 0f to 0f, 4f to 0f, 13f to 20f, 0f to 20f) }
}

internal object DiamondMarker : AppMarkerVariant {
    override val id = "diamond"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) =
        InPlace(modifier) { drawShape(color, 7f to 3.5f, 13.5f to 10f, 7f to 16.5f, 0.5f to 10f) }
}

internal object SquareMarker : AppMarkerVariant {
    override val id = "square"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) =
        InPlace(modifier) { drawBlock(color, width = 10.dp, height = 10.dp) }
}

internal object DotMarker : AppMarkerVariant {
    override val id = "dot"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) = InPlace(modifier) {
        val radius = 6.dp.toPx()
        drawCircle(color, radius, Offset(radius, size.height / 2))
    }
}

/**
 * The dot of docs/design/reticula, larger than the one that the user can choose, and still larger for the app in focus,
 * when it goes a little beyond its place. Only a theme chooses it.
 */
internal object LargeDotMarker : AppMarkerVariant {
    override val id = "large_dot"

    @Composable
    override fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier) = InPlace(modifier, width = 20.dp) {
        val closeness = inFocus()
        val radius = lerp(7.dp, 13.dp, closeness).toPx()
        drawCircle(color, radius, Offset(lerp(7.dp, 9.dp, closeness).toPx(), size.height / 2))
    }
}
