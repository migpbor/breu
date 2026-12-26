package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The modules of one page, top to bottom, or one quiet line when there is none to show. */
@Composable
internal fun PageContent(
    modules: List<PlacedModule>,
    onSetUp: (ModuleInstance) -> Unit,
    modifier: Modifier = Modifier
) {
    if (modules.isEmpty()) {
        Box(modifier = modifier.padding(Spacing.large), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.empty_page),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    } else {
        ModuleColumn(modifier = modifier) {
            modules.forEach { (instance, module) ->
                key(instance.id) {
                    CompositionLocalProvider(LocalStartSetup provides { onSetUp(instance) }) {
                        Box { module.Content(instance.settings, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}

/**
 * Gives each module the height left on the screen, so a long list fills the rest of the page and scrolls by itself.
 * Once less than half the screen is left, a module may take a whole screen and the page scrolls to reach it.
 */
@Composable
private fun ModuleColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(
        content = content,
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.medium)
    ) { measurables, constraints ->
        // Scrolling removes the maximum height but keeps the minimum, which is the height of the screen area.
        val screen = constraints.minHeight
        val gap = Spacing.medium.roundToPx()
        var bottom = 0
        val placed = measurables.map { measurable ->
            val top = if (bottom == 0) 0 else bottom + gap
            val left = screen - top
            val height = if (left >= screen / 2) left else screen
            val placeable = measurable.measure(
                Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth, maxHeight = height)
            )
            // A module that hides itself leaves no gap behind.
            if (placeable.height > 0) bottom = top + placeable.height
            placeable to top
        }
        layout(constraints.maxWidth, maxOf(screen, bottom)) {
            placed.forEach { (placeable, top) -> placeable.placeRelative(0, top) }
        }
    }
}
