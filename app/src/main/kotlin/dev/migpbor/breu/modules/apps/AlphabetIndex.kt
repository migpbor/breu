package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.nav.IndexStrip
import dev.migpbor.breu.core.nav.barHeight
import dev.migpbor.breu.core.nav.indexStrip
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppGroup
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.byInitial
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * A column of letters beside every page. Touching one opens the list of every app at that letter, and the list follows
 * the finger until it is lifted. It is not a module: like the search, it is there whatever the page has.
 */
class AlphabetIndex(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource
) {
    /**
     * Draws [page], or the list in its place while it is [open], and the letters over both. They stay the same node, so
     * that the finger that opens the list also moves it.
     *
     * @param navigation the letters end above its dots or tabs.
     */
    @Composable
    fun Around(
        edge: IndexEdge,
        navigation: NavigationStyle,
        style: AppStyle,
        open: Boolean,
        onOpen: () -> Unit,
        modifier: Modifier = Modifier,
        page: @Composable (IndexStrip) -> Unit
    ) {
        if (edge == IndexEdge.Off) return page(IndexStrip.None)
        // Null until the list is read. Stops listening to the system while the launcher is not on screen.
        val installed by apps.apps.collectAsStateWithLifecycle(initialValue = null)
        val groups = remember(installed) { (installed as? DataResult.Ok)?.value.orEmpty().byInitial() }
        // The place of each heading in the list.
        val headings = remember(groups) { groups.runningFold(0) { place, group -> place + 1 + group.apps.size } }
        val scroll = rememberLazyListState()
        val strip = indexStrip(edge)
        Box(modifier = modifier.fillMaxSize()) {
            if (open) AppsByLetter(installed, groups, scroll, strip, style) else page(strip)
            if (groups.isNotEmpty()) {
                Letters(
                    initials = groups.map { it.initial },
                    strip = strip,
                    onLetter = {
                        scroll.requestScrollToItem(headings[it])
                        onOpen()
                    },
                    modifier = Modifier.safeArea().padding(bottom = barHeight(navigation))
                )
            }
        }
    }

    @Composable
    private fun AppsByLetter(
        installed: DataResult<List<App>>?,
        groups: List<AppGroup>,
        scroll: LazyListState,
        strip: IndexStrip,
        style: AppStyle
    ) = Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val pinned by favorites.favorites.collectAsStateWithLifecycle(initialValue = null)
        BoxWithConstraints(
            Modifier
                .safeArea()
                .absolutePadding(left = strip.left, right = strip.right)
                .padding(horizontal = Spacing.medium)
        ) {
            when (installed) {
                null -> Unit

                DataResult.Missing -> QuietLine(stringResource(R.string.no_apps))

                DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable))

                is DataResult.Ok -> AppColumn(
                    apps = installed.value,
                    icons = icons,
                    style = style,
                    pinned = (pinned as? DataResult.Ok)?.value.orEmpty(),
                    onOpen = apps::open,
                    favorites = favorites,
                    modifier = Modifier.fillMaxSize(),
                    scroll = scroll,
                    markPinned = true,
                    groups = groups,
                    // Lets the last letter reach the top too: a heading and an app take at least this much.
                    endSpace = (maxHeight - LocalMinimumInteractiveComponentSize.current * 2).coerceAtLeast(
                        Spacing.large
                    )
                )
            }
        }
    }
}

/**
 * The letters at the edge, and the current one large beside the finger. With little room some are not drawn, but each
 * keeps its place, so the finger still finds it.
 *
 * @param onLetter the finger is on a new letter.
 */
@Composable
private fun Letters(
    initials: List<String>,
    strip: IndexStrip,
    onLetter: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val currentInitials by rememberUpdatedState(initials)
    val currentOnLetter by rememberUpdatedState(onLetter)
    var touched by remember { mutableStateOf<String?>(null) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    val right = strip.edge == IndexEdge.Right
    val spacing = minOf(maxHeight / initials.size, LetterSpacing)
    val height = spacing * initials.size
    val name = stringResource(R.string.alphabet_index)
    val open = stringResource(R.string.open_all_apps)
    Box(
        modifier =
            Modifier
                .align(if (right) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
                .fromEdge(strip.fromEdge, right)
                .size(IndexStrip.Width, height)
                .clearAndSetSemantics {
                    contentDescription = name
                    role = Role.Button
                    onClick(open) {
                        currentOnLetter(0)
                        true
                    }
                }.pointerInput(Unit) {
                    fun touch(y: Float) {
                        val all = currentInitials
                        val index = (y / size.height * all.size).toInt().coerceIn(all.indices)
                        fingerY = y.coerceIn(0f, size.height.toFloat())
                        if (all[index] == touched) return
                        touched = all[index]
                        currentOnLetter(index)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        try {
                            var change = down
                            while (change.pressed) {
                                change.consume()
                                touch(change.position.y)
                                change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                            }
                            change.consume()
                        } finally {
                            touched = null
                        }
                    }
                }
    ) {
        LetterColumn(initials, spacing)
    }
    touched?.let { letter ->
        val size = with(LocalDensity.current) { BreuTheme.typography.indexLetter.lineHeight.toDp() } + Spacing.medium
        val top = (maxHeight - height) / 2
        val lowest = (maxHeight - size).coerceAtLeast(Spacing.line)
        Box(
            modifier =
                Modifier
                    .align(if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                    .fromEdge(strip.fromEdge + IndexStrip.Width + Spacing.large, right)
                    .offset {
                        val y = top.toPx() + fingerY - size.toPx() / 2
                        IntOffset(0, y.coerceIn(0f, lowest.toPx()).roundToInt())
                    }.size(size)
                    .background(MaterialTheme.colorScheme.onBackground)
                    .clearAndSetSemantics {
                        contentDescription = letter
                        testTag = "letter beside the finger"
                    },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = letter,
                style = BreuTheme.typography.indexLetter,
                color = MaterialTheme.colorScheme.background
            )
        }
    }
}

/** The [initials] with [spacing] between their centers, or as many of them as can be read. */
@Composable
private fun LetterColumn(initials: List<String>, spacing: Dp) {
    val style = BreuTheme.typography.caption
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    val step = ceil(line / spacing).toInt().coerceAtLeast(1)
    for (index in initials.indices step step) {
        Text(
            text = initials[index],
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.absoluteOffset(y = spacing * index + (spacing - line) / 2).fillMaxWidth()
        )
    }
}

@Composable
private fun Modifier.safeArea() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

private fun Modifier.fromEdge(distance: Dp, right: Boolean) =
    if (right) absolutePadding(right = distance) else absolutePadding(left = distance)

/** A few letters stay together instead of spreading over the whole edge. */
private val LetterSpacing = Spacing.large
