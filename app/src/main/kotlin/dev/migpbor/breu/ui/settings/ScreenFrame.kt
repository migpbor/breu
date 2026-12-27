package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * A screen that changes the layout. A line at the bottom, outside what scrolls, says when a change was not saved.
 *
 * @param saveFailures how many changes in a row could not be saved.
 */
@Composable
internal fun ScreenFrame(saveFailures: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            Box(modifier = Modifier.weight(1f)) { content() }
            SaveFailedLine(saveFailures)
        }
    }
}

/** The scrolling part of a [ScreenFrame]. */
@Composable
internal fun ScreenColumn(scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) =
    Column(
        modifier = Modifier.verticalScroll(scroll).padding(BreuTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large),
        content = content
    )

/**
 * Compose tells screen readers about a live region only when something changes inside one that is already on screen. So
 * the region is always there, never with an empty size, and each failure replaces the line to be read again.
 */
@Composable
private fun SaveFailedLine(failures: Int) = Box(
    modifier = Modifier.fillMaxWidth().heightIn(min = BreuTheme.spacing.line).semantics {
        liveRegion =
            LiveRegionMode.Polite
    }
) {
    if (failures > 0) {
        HorizontalDivider(thickness = BreuTheme.spacing.line, color = MaterialTheme.colorScheme.outline)
        key(failures) {
            Box(
                modifier = Modifier.padding(horizontal = BreuTheme.spacing.large, vertical = BreuTheme.spacing.medium)
            ) {
                Note(stringResource(R.string.save_failed))
            }
        }
    }
}
