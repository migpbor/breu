package dev.migpbor.breu.core.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlin.math.ceil

/**
 * Shows which page is open. Screen readers also change the page and [search] here, since they take over the swipes.
 *
 * @param margin the same at both ends, so that the dots stay in the middle.
 */
@Composable
internal fun PageDots(
    count: Int,
    current: Int,
    onSelect: (Int) -> Unit,
    search: CustomAccessibilityAction,
    modifier: Modifier = Modifier,
    margin: Dp = BreuTheme.spacing.medium
) {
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
                        add(search)
                    }
                }
                .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                .padding(horizontal = margin, vertical = BreuTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val colors = MaterialTheme.colorScheme
            val color = if (index == current) colors.onBackground else colors.outlineVariant
            Dot(size = BreuTheme.spacing.small, color = color)
        }
    }
}

/**
 * Material's navigation bar animates the selection, so this one is drawn here. The tabs share the width of the screen.
 * When there are too many for that, the bar scrolls and keeps the current one in sight.
 */
@Composable
internal fun TabBar(
    screens: List<Screen>,
    current: Int,
    onSelect: (Int) -> Unit,
    search: CustomAccessibilityAction,
    onLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier
) = BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val tabWidth = maxOf(maxWidth / screens.size, MinTabWidth)
    val scroll = rememberScrollState()
    with(LocalDensity.current) {
        val screen = maxWidth.toPx()
        val tab = tabWidth.toPx()
        LaunchedEffect(current, tab, screen) {
            val start = tab * current
            scroll.scrollTo(scroll.value.coerceIn(ceil(start + tab - screen).toInt(), start.toInt()))
        }
    }
    Row(modifier = Modifier.horizontalScroll(scroll).selectableGroup()) {
        screens.forEachIndexed { index, screen ->
            val selected = index == current
            val colors = MaterialTheme.colorScheme
            Column(
                modifier =
                    Modifier
                        .width(tabWidth)
                        .semantics {
                            this.selected = selected
                            customActions = listOf(search)
                        }
                        .combinedClickable(
                            role = Role.Tab,
                            onLongClickLabel = stringResource(R.string.open_menu),
                            onLongClick = { onLongPress(index) },
                            onClick = { onSelect(index) }
                        )
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = BreuTheme.spacing.extraSmall, vertical = BreuTheme.spacing.small),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)
            ) {
                Dot(
                    size = BreuTheme.spacing.extraSmall,
                    color = if (selected) colors.onBackground else Color.Transparent
                )
                Text(
                    text = screen.label(),
                    style = BreuTheme.typography.label,
                    color = if (selected) colors.onBackground else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Room for a short name. Not a divisor of 360dp, a common width, so that a cut tab shows that the bar scrolls. */
private val MinTabWidth = 80.dp

@Composable
internal fun Dot(size: Dp, color: Color) = Box(Modifier.size(size).background(color, CircleShape))

/**
 * Room for the dots or the tabs, also while a single screen shows none, so that the number of screens never depends on
 * itself.
 */
@Composable
internal fun barHeight(style: NavigationStyle): Dp {
    val touch = LocalMinimumInteractiveComponentSize.current
    if (style == NavigationStyle.Pages) return touch
    val label = with(LocalDensity.current) { BreuTheme.typography.label.lineHeight.toDp() }
    return maxOf(touch, label + BreuTheme.spacing.extraSmall * 2 + BreuTheme.spacing.small * 2)
}

/** The later screens of a page that needs more than one also have their number. */
@Composable
private fun Screen.label(): String {
    val name = page.label(pageIndex)
    return if (part == 0) name else stringResource(R.string.page_part, name, part + 1)
}

/** The name the user gave the page, or a translated one. */
@Composable
internal fun Page.label(index: Int): String = name?.takeIf { it.isNotBlank() } ?: automaticLabel(index)

/** What the page is called while it has no name. */
@Composable
internal fun Page.automaticLabel(index: Int): String = when (id) {
    DefaultPages.READING -> stringResource(R.string.page_reading)
    DefaultPages.EVERYDAY -> stringResource(R.string.page_everyday)
    DefaultPages.APPS -> stringResource(R.string.page_apps)
    DefaultPages.DAY -> stringResource(R.string.page_day)
    else -> stringResource(R.string.page_number, index + 1)
}
