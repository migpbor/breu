package dev.migpbor.breu.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.offset

/** Wider than its place by [beyond], for what goes into the margins of the page. Its place stays the same. */
fun Modifier.wider(beyond: PageMargins): Modifier = layout { measurable, constraints ->
    val left = beyond.left.roundToPx()
    val wide = measurable.measure(constraints.offset(horizontal = left + beyond.right.roundToPx()))
    layout(constraints.maxWidth, wide.height) { wide.place(-left, 0) }
}

/** Cuts at the top and at the bottom, and at the sides only where the [margins] around it end. */
internal fun Modifier.cutInMargins(margins: PageMargins): Modifier = clip(WithMargins(margins))

private data class WithMargins(private val margins: PageMargins) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) {
        Outline.Rectangle(Rect(-margins.left.toPx(), 0f, size.width + margins.right.toPx(), size.height))
    }
}
