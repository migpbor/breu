package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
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
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.theme.BreuPageIndicator
import dev.migpbor.breu.ui.theme.BreuTabMark
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.PageIndicatorSize
import dev.migpbor.breu.ui.theme.buttonHeight
import kotlin.math.ceil

/**
 * Shows which page is open. Screen readers also change the page and [search] here, since they take over the swipes.
 *
 * @param left the room at the left of the marks, and [right] at their right.
 * @param atLeft whether they begin at the left in every theme.
 * @param height the least one.
 */
@Composable
internal fun PageDots(
    count: Int,
    current: Int,
    onSelect: (Int) -> Unit,
    search: CustomAccessibilityAction,
    modifier: Modifier = Modifier,
    left: Dp = BreuTheme.margins.right,
    right: Dp = BreuTheme.margins.right,
    atLeft: Boolean = false,
    height: Dp = LocalMinimumInteractiveComponentSize.current
) {
    val description = stringResource(R.string.page_position, current + 1, count)
    val next = stringResource(R.string.next_page)
    val previous = stringResource(R.string.previous_page)
    fun moveTo(label: String, index: Int) = CustomAccessibilityAction(label) {
        onSelect(index)
        true
    }
    BreuPageIndicator(
        count = count,
        current = current,
        description = description,
        size = PageIndicatorSize.Page,
        atLeft = atLeft,
        modifier =
            modifier
                .fillMaxWidth()
                .semantics {
                    customActions = buildList {
                        if (current < count - 1) add(moveTo(next, current + 1))
                        if (current > 0) add(moveTo(previous, current - 1))
                        add(search)
                    }
                }
                .heightIn(min = height)
                .absolutePadding(left = left, right = right)
                .padding(vertical = BreuTheme.spacing.medium)
    )
}

/**
 * Material's navigation bar animates the selection, so this one is drawn here. The tabs share the width of the screen.
 * When there are too many for that, the bar scrolls and keeps the current one in sight.
 *
 * @param height the least one.
 */
@Composable
internal fun TabBar(
    screens: List<Screen>,
    current: Int,
    onSelect: (Int) -> Unit,
    search: CustomAccessibilityAction,
    onLongPress: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 0.dp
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
                        .heightIn(min = height)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = BreuTheme.spacing.extraSmall, vertical = BreuTheme.spacing.small),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall, Alignment.CenterVertically)
            ) {
                BreuTabMark(current = selected)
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

/**
 * Room for the dots or the tabs, also while a single screen shows none, so that the number of screens never depends on
 * itself.
 *
 * @param button the size of the shortcut button, which may need more room, or null while it is off.
 */
@Composable
internal fun barHeight(style: NavigationStyle, button: ButtonSize? = null): Dp {
    val marks = marksHeight(style)
    return if (button == null) marks else maxOf(marks, buttonHeight(button) + spaceBelowButton())
}

/** Below the touch area of the shortcut button, which stays out of the area where Android takes a swipe up. */
@Composable
internal fun spaceBelowButton(): Dp {
    val gestures =
        WindowInsets.mandatorySystemGestures.exclude(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    val density = LocalDensity.current
    return maxOf(with(density) { gestures.getBottom(this).toDp() }, BreuTheme.themeSpacing.small)
}

@Composable
private fun marksHeight(style: NavigationStyle): Dp {
    val touch = LocalMinimumInteractiveComponentSize.current
    if (style == NavigationStyle.Pages) return touch
    val label = with(LocalDensity.current) { BreuTheme.typography.label.lineHeight.toDp() }
    // The mark, at most as tall as the small space, the gap below it and the space around both.
    return maxOf(touch, label + BreuTheme.spacing.extraSmall + BreuTheme.spacing.small * 3)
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
    DefaultPages.LIBRARY -> stringResource(R.string.library)
    DefaultPages.READING -> stringResource(R.string.page_reading)
    DefaultPages.EVERYDAY -> stringResource(R.string.page_everyday)
    DefaultPages.APPS -> stringResource(R.string.page_apps)
    DefaultPages.DAY -> stringResource(R.string.page_day)
    else -> stringResource(R.string.page_number, index + 1)
}
