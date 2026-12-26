package dev.migpbor.breu.core.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** Shows which page is open. Screen readers also change the page here, since they take over the swipe. */
@Composable
internal fun PageDots(count: Int, current: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.page_position, current + 1, count)
    val next = stringResource(R.string.next_page)
    val previous = stringResource(R.string.previous_page)
    fun moveTo(label: String, index: Int) = CustomAccessibilityAction(label) {
        onSelect(index)
        true
    }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = description
                    customActions = buildList {
                        if (current < count - 1) add(moveTo(next, current + 1))
                        if (current > 0) add(moveTo(previous, current - 1))
                    }
                }
                .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                .padding(Spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val colors = MaterialTheme.colorScheme
            Dot(size = Spacing.small, color = if (index == current) colors.onBackground else colors.outlineVariant)
        }
    }
}

/** Material's navigation bar animates the selection, so this one is drawn here. */
@Composable
internal fun TabBar(
    pages: List<Page>,
    current: Int,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth().selectableGroup()) {
        pages.forEachIndexed { index, page ->
            val selected = index == current
            val colors = MaterialTheme.colorScheme
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics { this.selected = selected }
                        .combinedClickable(
                            role = Role.Tab,
                            onLongClickLabel = stringResource(R.string.edit_page),
                            onLongClick = { onLongPress(index) },
                            onClick = { onSelect(index) }
                        )
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = Spacing.extraSmall, vertical = Spacing.small),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)
            ) {
                Dot(size = Spacing.extraSmall, color = if (selected) colors.onBackground else Color.Transparent)
                Text(
                    text = page.label(index),
                    style = BreuTheme.typography.label,
                    color = if (selected) colors.onBackground else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun Dot(size: Dp, color: Color) = Box(Modifier.size(size).background(color, CircleShape))

/** The name the user gave the page, or a translated one. */
@Composable
internal fun Page.label(index: Int): String = name?.takeIf { it.isNotBlank() } ?: when (id) {
    DefaultPages.READING -> stringResource(R.string.page_reading)
    DefaultPages.APPS -> stringResource(R.string.page_apps)
    DefaultPages.DAY -> stringResource(R.string.page_day)
    else -> stringResource(R.string.page_number, index + 1)
}
