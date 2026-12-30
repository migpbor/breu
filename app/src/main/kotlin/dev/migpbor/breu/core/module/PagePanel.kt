package dev.migpbor.breu.core.module

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.ui.theme.BreuBottomPanel
import dev.migpbor.breu.ui.theme.BreuFilter
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.filterGap

/**
 * What a module lets the user choose on its page, at the bottom of the screen and over the page, as in
 * docs/design/use/library-organize. A tap outside, Back, Home, or anything else that covers Breu closes it.
 *
 * @param below where the title of the module is in the window, which the panel never covers. Its sides are the ones of
 * what is in the panel too.
 * @param content each choice counts at once, and the panel stays open.
 */
@Composable
internal fun PagePanel(
    name: String,
    below: () -> IntRect,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val currentOnClose by rememberUpdatedState(onClose)
    // Home pauses the launcher before it brings it back.
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { currentOnClose() }
    }
    val screen = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val belowIt = WindowInsets.safeDrawing.getBottom(density)
    val position = remember(screen) { AtTheBottom(screen) }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onClose,
        // Focus brings Back here and keeps the taps outside from reaching the page. It goes behind the system bar.
        properties = PopupProperties(focusable = true, clippingEnabled = false)
    ) {
        val space = BreuTheme.themeSpacing
        val place = below()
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
                    content()
                }
            }
        }
    }
}

/** The [options] of one choice in a [PagePanel], beside each other, on as many lines as they need. */
@Composable
internal fun <T> PanelOptions(group: String, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) =
    Column {
        Text(
            text = group,
            style = BreuTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() }
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(filterGap)
        ) {
            options.forEach { (option, label) ->
                BreuFilter(
                    label = label,
                    chosen = option == chosen,
                    onChoose = { onChoose(option) },
                    group = group
                )
            }
        }
    }

/**
 * For a button beside the title of a module, with the name of what is chosen: it gets what [widthBeside] leaves of the
 * row, in pixels, and always enough for a few letters, also in large text.
 */
internal fun Modifier.leavesRoom(widthBeside: Int): Modifier = layout { measurable, constraints ->
    val most = (constraints.maxWidth - widthBeside).coerceAtLeast(NarrowestButton.roundToPx())
    val button = measurable.measure(constraints.copy(maxWidth = minOf(most, constraints.maxWidth)))
    layout(button.width, button.height) { button.place(0, 0) }
}

private val NarrowestButton = 96.dp

/** So that some of the page is always above the panel. */
private const val MOST_OF_SCREEN = 0.6f

private data class AtTheBottom(private val screen: IntSize) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(0, screen.height - popupContentSize.height)
}
