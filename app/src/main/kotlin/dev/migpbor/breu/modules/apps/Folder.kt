package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The name the user gave it, or the automatic one. */
internal val Favorite.Folder.label: String
    @Composable
    get() = name.ifBlank { stringResource(R.string.folder) }

/** Looks like an app, with a mark in gray. Among icons, the mark takes the place of the icon. */
@Composable
internal fun FolderRow(
    name: String,
    style: AppStyle,
    named: Boolean,
    onOpen: () -> Unit,
    onOrganize: () -> Unit,
    modifier: Modifier = Modifier
) = ListRow(
    name = name,
    named = named,
    clickLabel = stringResource(R.string.open_folder),
    longClickLabel = stringResource(R.string.organize_favorites),
    onClick = onOpen,
    onLongClick = onOrganize,
    start = {
        when (style) {
            AppStyle.ColorIcons, AppStyle.GrayIcons -> FolderIcon(name, named)
            AppStyle.TextOnly -> Unit
            AppStyle.Dots, AppStyle.GrayDots -> Dot(MaterialTheme.colorScheme.outline)
        }
    },
    mark = if (style.hasIcon) null else ({ Mark(R.drawable.ic_folder, stringResource(R.string.folder)) }),
    modifier = modifier
)

/** Without the name beside it, its first letter tells two folders apart. */
@Composable
private fun FolderIcon(name: String, named: Boolean) = Box(contentAlignment = Alignment.Center) {
    Icon(
        painter = painterResource(R.drawable.ic_folder),
        contentDescription = stringResource(R.string.folder),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(IconSize)
    )
    if (!named) {
        val initial = name.trim().let { it.substring(0, it.offsetByCodePoints(0, 1)) }
        Text(
            text = initial,
            style = BreuTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // The row already says the whole name.
            modifier = Modifier.semantics { contentDescription = "" }
        )
    }
}

/**
 * The inside of a folder, over the page and as close to its row as the screen allows. The page below does not move or
 * change. Back and a tap outside call [onClose].
 *
 * @param content scrolls by itself when it is taller than the screen.
 */
@Composable
internal fun OpenFolder(name: String, onEdit: () -> Unit, onClose: () -> Unit, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.safeDrawing
    val direction = LocalLayoutDirection.current
    val margin = with(density) { Spacing.medium.roundToPx() }
    val area = IntRect(
        left = insets.getLeft(density, direction) + margin,
        top = insets.getTop(density) + margin,
        right = screen.width - insets.getRight(density, direction) - margin,
        bottom = screen.height - insets.getBottom(density) - margin
    )
    val position = remember(area) { InsideOf(area) }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onClose,
        // Focus brings Back here and keeps the taps outside from reaching the page. The position is already inside.
        properties = PopupProperties(focusable = true, clippingEnabled = false)
    ) {
        val (width, height) = with(density) { area.width.toDp() to area.height.toDp() }
        Surface(
            modifier = Modifier.width(width).heightIn(max = height).semantics { paneTitle = name },
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(Spacing.line, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.padding(horizontal = Spacing.medium, vertical = Spacing.small)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = BreuTheme.typography.sectionTitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.edit)) }
                }
                content()
            }
        }
    }
}

/** At the height of the row, or higher when there is no room below it. */
private data class InsideOf(private val area: IntRect) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(
        x = area.left,
        y = anchorBounds.top.coerceAtMost(area.bottom - popupContentSize.height).coerceAtLeast(area.top)
    )
}
