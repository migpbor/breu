package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/** Tells the page how tall, in pixels, the content of a module is that takes its whole place with [fillsPlace]. */
val LocalContentHeight = staticCompositionLocalOf<(Int) -> Unit> { {} }

/**
 * As tall as the place of the module, and tells the page how much of it is used, so that the page can spread the rest
 * between its modules. The empty part is still of the module, for a long press.
 */
@Composable
fun Modifier.fillsPlace(): Modifier {
    val tell = LocalContentHeight.current
    return layout { measurable, constraints ->
        val content = measurable.measure(constraints.copy(minHeight = 0))
        tell(content.height)
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else content.height
        layout(content.width, height) { content.place(0, 0) }
    }
}
