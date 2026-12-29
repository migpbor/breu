package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/**
 * Tells the page how tall, in pixels, the content of a module with [fillsPlace] is. Null where the page does not spread
 * the room that a module leaves.
 */
val LocalContentHeight = staticCompositionLocalOf<((Int) -> Unit)?> { null }

/** Whether the marks of a stack are over the top of the module, which then leaves `spacing.small` empty there. */
val LocalMarksAbove = staticCompositionLocalOf { false }

/**
 * Only as tall as its content on a page that spreads the rest between its modules, and tells it that height. Elsewhere as
 * tall as the place of the module, so that the empty part is still of the module, for a long press.
 */
@Composable
fun Modifier.fillsPlace(): Modifier {
    val tell = LocalContentHeight.current
    return layout { measurable, constraints ->
        val content = measurable.measure(constraints.copy(minHeight = 0))
        tell?.invoke(content.height)
        val fills = tell == null && constraints.hasBoundedHeight
        val height = if (fills) constraints.maxHeight else content.height
        layout(content.width, height) { content.place(0, 0) }
    }
}
