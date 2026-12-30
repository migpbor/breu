package dev.migpbor.breu.modules.reading

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.data.library.BookOrder
import dev.migpbor.breu.data.library.BookOrganizer
import dev.migpbor.breu.data.library.BookSeparation
import dev.migpbor.breu.data.library.TagFilter
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.theme.BreuBottomPanel
import dev.migpbor.breu.ui.theme.BreuFilter
import dev.migpbor.breu.ui.theme.BreuIconMark
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.filterGap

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
                .layout { measurable, constraints ->
                    val most = (constraints.maxWidth - widthBeside).coerceAtLeast(NarrowestButton.roundToPx())
                    val button = measurable.measure(constraints.copy(maxWidth = minOf(most, constraints.maxWidth)))
                    layout(button.width, button.height) { button.place(0, 0) }
                }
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

/** With a name, so that some of its letters show also beside a title in large text. */
private val NarrowestButton = 96.dp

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
    val currentOnClose by rememberUpdatedState(onClose)
    // Home pauses the launcher before it brings it back.
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { currentOnClose() }
    }
    val screen = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val belowIt = WindowInsets.safeDrawing.getBottom(density)
    val name = stringResource(R.string.library_organize)
    val position = remember(screen) { AtTheBottom(screen) }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onClose,
        // Focus brings Back here and keeps the taps outside from reaching the page. It goes behind the system bar.
        properties = PopupProperties(focusable = true, clippingEnabled = false)
    ) {
        val space = BreuTheme.themeSpacing
        val place = title()
        val most = minOf(screen.height - place.bottom, (screen.height * MOST_OF_SCREEN).toInt())
        with(density) {
            BreuBottomPanel(
                Modifier.width(screen.width.toDp()).heightIn(max = most.toDp()).semantics { paneTitle = name }
            ) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(start = place.left.toDp(), end = (screen.width - place.right).toDp())
                        .padding(top = space.medium, bottom = belowIt.toDp() + space.medium),
                    verticalArrangement = Arrangement.spacedBy(space.small)
                ) {
                    Text(
                        text = name,
                        style = BreuTheme.typography.sectionTitle,
                        modifier = Modifier.semantics { heading() }
                    )
                    Choices(organizer, chosen, onChange, onChangeOrder)
                }
            }
        }
    }
}

@Composable
private fun Choices(
    organizer: BookOrganizer?,
    chosen: Organization,
    onChange: (change: (Organization) -> Organization) -> Unit,
    onChangeOrder: () -> Unit
) {
    Options(
        R.string.library_order,
        BookOrder.entries.map { it to stringResource(it.label) },
        chosen.order
    ) { order -> onChange { it.copy(order = order) } }
    if (chosen.order == BookOrder.Own) {
        OpenEntry(stringResource(R.string.library_change_order), value = null, onClick = onChangeOrder)
    }
    Options(
        R.string.library_separate_by,
        BookSeparation.entries.map { it to stringResource(it.label) },
        chosen.separation
    ) { separation -> onChange { it.copy(separation = separation) } }
    val tags = organizer?.tags.orEmpty()
    val filters = buildList {
        add(TagFilter.Everything to stringResource(R.string.library_everything))
        tags.forEach { add(TagFilter.Tagged(it) to it) }
        if (tags.isNotEmpty()) add(TagFilter.Untagged to stringResource(R.string.library_no_tag))
    }
    Options(R.string.library_show_only, filters, chosen.filter) { filter -> onChange { it.copy(filter = filter) } }
    // A book that was not read yet may still have some.
    if (organizer != null && tags.isEmpty() && !organizer.isReading) SmallText(stringResource(R.string.library_no_tags))
}

/** Beside each other, on as many lines as they need. */
@Composable
private fun <T> Options(@StringRes group: Int, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) =
    Column {
        val groupName = stringResource(group)
        SmallText(groupName, Modifier.semantics { heading() })
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(filterGap)
        ) {
            options.forEach { (option, label) ->
                BreuFilter(
                    label = label,
                    chosen = option == chosen,
                    onChoose = { onChoose(option) },
                    group = groupName
                )
            }
        }
    }

/** So that some of the books are always above the panel. */
private const val MOST_OF_SCREEN = 0.6f

private data class AtTheBottom(private val screen: IntSize) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(0, screen.height - popupContentSize.height)
}
