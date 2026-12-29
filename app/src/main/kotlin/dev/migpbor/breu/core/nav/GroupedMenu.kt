package dev.migpbor.breu.core.nav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.OwnMenu
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuPanelGroup
import dev.migpbor.breu.ui.theme.BreuTheme

// The sizes of docs/design/use/app-menu.html. The distances are the ones of the theme. Large text makes the
// lines higher and the menu wider.

private val MenuWidth = 252.dp
private val NameHeight = 52.dp
private val LineHeight = 44.dp
private val LastRowHeight = 48.dp

/**
 * What a thing offers, what Breu offers for it and, in one quiet row, what is about the page and Breu. Each group has a
 * heading for screen readers.
 *
 * @param title the item whose own items take the place of what Breu offers, or null for the menu itself.
 */
@Composable
internal fun GroupedMenu(
    menu: MenuContent.Groups,
    title: MenuItem?,
    onChoose: (MenuItem) -> Unit,
    modifier: Modifier = Modifier
) = Column(Modifier.widthIn(min = MenuWidth).width(IntrinsicSize.Max).then(modifier)) {
    val hasShortcuts = menu.own.shortcuts.isNotEmpty()
    if (hasShortcuts) {
        NameLine(menu.own)
        menu.own.shortcuts.forEach { GroupLine(it, onChoose) }
        Spacer(Modifier.height(BreuTheme.spacing.extraSmall))
        BreuDivider(Modifier.fillMaxWidth())
    }
    BreuPanelGroup(Modifier.fillMaxWidth()) {
        Column {
            Text(
                text = title?.label ?: stringResource(R.string.menu_in_breu),
                style = BreuTheme.typography.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .padding(horizontal = BreuTheme.spacing.medium)
                        .padding(
                            top = BreuTheme.spacing.small + BreuTheme.spacing.extraSmall,
                            bottom = BreuTheme.spacing.extraSmall
                        )
                        .semantics { heading() }
            )
            menu.own.items.forEach { GroupLine(it, onChoose) }
            LastGroupLine()
            LastRow(menu.ofPage, onChoose)
        }
    }
}

@Composable
private fun NameLine(own: OwnMenu) = Row(
    modifier = Modifier.heightIn(min = NameHeight).padding(horizontal = BreuTheme.spacing.medium),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
    verticalAlignment = Alignment.CenterVertically
) {
    own.mark()
    Text(
        text = own.name,
        style = BreuTheme.typography.sectionTitle,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun GroupLine(item: MenuItem, onChoose: (MenuItem) -> Unit) = Choice(
    item = item,
    onChoose = onChoose,
    style = BreuTheme.typography.body,
    color = MaterialTheme.colorScheme.onSurface,
    modifier =
        Modifier
            .fillMaxWidth()
            .heightIn(min = LineHeight)
            .padding(horizontal = BreuTheme.spacing.medium, vertical = BreuTheme.spacing.extraSmall)
)

/** The last group has no title on the screen, so its line says it to screen readers. */
@Composable
private fun LastGroupLine() {
    val description = stringResource(R.string.menu_page_and_breu)
    Box(
        Modifier.clearAndSetSemantics {
            contentDescription = description
            heading()
        }
    ) {
        BreuDivider(Modifier.fillMaxWidth())
    }
}

/** One below the other when large text leaves no room for both. */
@Composable
private fun LastRow(items: List<MenuItem>, onChoose: (MenuItem) -> Unit) {
    val between = BreuTheme.spacing.small
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = BreuTheme.spacing.medium),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        items.forEachIndexed { index, item ->
            Choice(
                item = item,
                onChoose = onChoose,
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .heightIn(min = LastRowHeight)
                        .padding(end = if (index == items.lastIndex) 0.dp else between)
            )
        }
    }
}

/** @param modifier the size and the space inside, which react to a tap too. */
@Composable
private fun Choice(item: MenuItem, onChoose: (MenuItem) -> Unit, style: TextStyle, color: Color, modifier: Modifier) =
    Box(
        modifier = Modifier.clickable(role = Role.Button) { onChoose(item) }.then(modifier),
        contentAlignment = Alignment.CenterStart
    ) {
        // Only a name from another app or from the user can be longer.
        Text(text = item.label, style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
