package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.PagePanel
import dev.migpbor.breu.core.module.PanelOptions
import dev.migpbor.breu.core.module.leavesRoom
import dev.migpbor.breu.data.library.BookOrder
import dev.migpbor.breu.data.library.BookOrganizer
import dev.migpbor.breu.data.library.BookSeparation
import dev.migpbor.breu.data.library.TagFilter
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.theme.BreuIconMark
import dev.migpbor.breu.ui.theme.BreuTheme

/** Null when nothing is left out. */
@Composable
private fun TagFilter.name(): String? = when (this) {
    TagFilter.Everything -> null
    TagFilter.Untagged -> stringResource(R.string.library_no_tag)
    is TagFilter.Tagged -> tag
}

/**
 * Opens the panel. With a [filter], it has a mark and the name of the tag.
 *
 * @param widthBeside how much of the width, in pixels, the rest of the row needs. The name gets what is left, and always
 * enough for a few letters.
 */
@Composable
internal fun OrganizeButton(filter: TagFilter, widthBeside: Int, onClick: () -> Unit) {
    val description = stringResource(R.string.library_organize)
    val name = filter.name()
    val state = name?.let { stringResource(R.string.library_showing_only, it) }
    val least = LocalMinimumInteractiveComponentSize.current
    Row(
        modifier =
            Modifier
                .leavesRoom(widthBeside)
                .clickable(role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {
                    contentDescription = description
                    if (state != null) stateDescription = state
                }
                .sizeIn(minWidth = least, minHeight = least),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (name != null) {
            Text(
                text = name,
                style = BreuTheme.typography.caption,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        Box {
            Icon(
                painter = painterResource(R.drawable.ic_organize),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground
            )
            if (name != null) BreuIconMark(Modifier.align(Alignment.TopEnd))
        }
    }
}

/**
 * As in docs/design/use/library-organize: the three choices, at the bottom of the screen and over the page. Each one counts at once, and the panel stays open. A
 * tap outside, Back, Home, or anything else that covers Breu closes it.
 *
 * @param organizer null while the books were never read.
 * @param chosen with the filter that is in use.
 * @param title where the title of the library is in the window, which the panel never covers. Its sides are the ones of
 * what is in the panel too.
 * @param onChange gets only the choice that was made, for what is saved.
 * @param onChangeOrder opens the books to put them in the order of the user.
 */
@Composable
internal fun OrganizePanel(
    organizer: BookOrganizer?,
    chosen: Organization,
    title: () -> IntRect,
    onChange: (change: (Organization) -> Organization) -> Unit,
    onChangeOrder: () -> Unit,
    onClose: () -> Unit
) {
    PagePanel(stringResource(R.string.library_organize), below = title, onClose) {
        Choices(organizer, chosen, onChange, onChangeOrder)
    }
}

@Composable
private fun Choices(
    organizer: BookOrganizer?,
    chosen: Organization,
    onChange: (change: (Organization) -> Organization) -> Unit,
    onChangeOrder: () -> Unit
) {
    PanelOptions(
        stringResource(R.string.library_order),
        BookOrder.entries.map { it to stringResource(it.label) },
        chosen.order
    ) { order -> onChange { it.copy(order = order) } }
    if (chosen.order == BookOrder.Own) {
        OpenEntry(stringResource(R.string.library_change_order), value = null, onClick = onChangeOrder)
    }
    PanelOptions(
        stringResource(R.string.library_separate_by),
        BookSeparation.entries.map { it to stringResource(it.label) },
        chosen.separation
    ) { separation -> onChange { it.copy(separation = separation) } }
    val tags = organizer?.tags.orEmpty()
    val filters = buildList {
        add(TagFilter.Everything to stringResource(R.string.library_everything))
        tags.forEach { add(TagFilter.Tagged(it) to it) }
        if (tags.isNotEmpty()) add(TagFilter.Untagged to stringResource(R.string.library_no_tag))
    }
    PanelOptions(stringResource(R.string.library_show_only), filters, chosen.filter) { filter ->
        onChange { it.copy(filter = filter) }
    }
    // A book that was not read yet may still have some.
    if (organizer != null && tags.isEmpty() && !organizer.isReading) SmallText(stringResource(R.string.library_no_tags))
}
