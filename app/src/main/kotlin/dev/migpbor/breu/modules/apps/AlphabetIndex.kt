package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.nav.IndexStrip
import dev.migpbor.breu.core.nav.ScreenLayer
import dev.migpbor.breu.core.nav.ScrollFocus
import dev.migpbor.breu.core.nav.barHeight
import dev.migpbor.breu.core.nav.fadesIn
import dev.migpbor.breu.core.nav.indexStrip
import dev.migpbor.breu.core.nav.rememberFade
import dev.migpbor.breu.core.nav.rememberScrollFocus
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppGroup
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.byInitial
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.IndexLetter
import dev.migpbor.breu.ui.theme.pageContent
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The letters at the edge of every page. They are hidden until the finger touches them, which opens the list of every
 * app at that letter, and the list follows the finger until it is lifted. It is not a module: like the search, it is
 * there whatever the page has.
 */
class AlphabetIndex(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource
) {
    private val installedApps = LastKnown(apps.apps)
    private val pinnedApps = LastKnown(favorites.favorites)

    /**
     * Draws [page], or the list over it while it is [open], and the letters over both. What takes the touch stays the
     * same node, so that the finger that opens the list also moves it.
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
        // Null until the list is read. Stops listening to the system while Breu is not on screen.
        val installed = installedApps.value()
        val groups = remember(installed) { (installed as? DataResult.Ok)?.value.orEmpty().byInitial() }
        // How many apps come before each letter.
        val firstApps = remember(groups) { groups.runningFold(0) { before, group -> before + group.apps.size } }
        val scroll = rememberLazyListState()
        // Each letter but the first has a heading in the list, just before its first app.
        val headings = remember(groups) { groups.indices.drop(1).map { firstApps[it] + it - 1 } }
        val focus = rememberScrollFocus(scroll, headings)
        val strip = indexStrip(edge)
        val fade = rememberFade(open) { _, opens -> opens }
        Box(modifier = modifier.fillMaxSize()) {
            // The page stays whole below the list, so that it is there at once when the list closes.
            ScreenLayer(onScreen = !open, visible = { !open || fade.isRunning }) { page(strip) }
            if (open) AppsByLetter(installed, groups, firstApps, scroll, focus, strip, style, Modifier.fadesIn(fade))
            if (groups.isNotEmpty()) {
                Letters(
                    initials = groups.map { it.initial },
                    strip = strip,
                    onLetter = {
                        focus.choose(firstApps[it])
                        scroll.requestScrollToItem(firstApps[it] + it)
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
        firstApps: List<Int>,
        scroll: LazyListState,
        focus: ScrollFocus,
        strip: IndexStrip,
        style: AppStyle,
        modifier: Modifier
    ) = BreuPageBackground(modifier.fillMaxSize()) {
        val pinned = pinnedApps.value()
        val margins = BreuTheme.margins
        // Where the letters show, a name would be under them.
        val letters = BreuTheme.spacing.extraLarge * 2
        val right = strip.edge == IndexEdge.Right
        Column(
            Modifier
                .safeArea()
                .absolutePadding(
                    left = if (right) margins.left else maxOf(margins.left + strip.left, letters),
                    right = if (right) maxOf(margins.right, letters) else margins.right
                )
                // On the left the letters would be over the line, so there is none.
                .then(if (right) Modifier.pageContent(margins.left) else Modifier)
        ) {
            when (installed) {
                null -> Unit

                DataResult.Missing -> QuietLine(stringResource(R.string.no_apps))

                DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable))

                is DataResult.Ok -> {
                    LetterInFocus(groups, firstApps, focus)
                    BoxWithConstraints {
                        AppColumn(
                            apps = installed.value,
                            icons = icons,
                            style = style,
                            pinned = (pinned as? DataResult.Ok)?.value.orEmpty(),
                            onOpen = apps::open,
                            favorites = favorites,
                            modifier = Modifier.fillMaxSize(),
                            scroll = scroll,
                            groups = groups,
                            focus = focus,
                            // Lets the last app reach the top too.
                            endSpace = (maxHeight - lowestRow(style)).coerceAtLeast(BreuTheme.spacing.large)
                        )
                    }
                }
            }
        }
    }
}

/** Stays above the list. Only this is composed again when the focus goes to another letter. */
@Composable
private fun LetterInFocus(groups: List<AppGroup>, firstApps: List<Int>, focus: ScrollFocus) {
    val letter by remember(groups, firstApps, focus) {
        derivedStateOf { groups.indices.lastOrNull { firstApps[it] <= focus.index }?.let { groups[it].initial } }
    }
    letter?.let { InitialHeading(it, large = true) }
}

/**
 * What takes the touch at the edge. While the finger is there it also draws the letters, larger near the finger, with the
 * chosen one in a block. With little room some are not drawn, but each keeps its place, so the finger still finds it.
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
    val right = strip.edge == IndexEdge.Right
    // A few letters stay together instead of spreading over the whole edge.
    val spacing = minOf(maxHeight / initials.size, BreuTheme.spacing.large)
    val height = spacing * initials.size
    val name = stringResource(R.string.alphabet_index)
    val open = stringResource(R.string.open_all_apps)
    Box(
        modifier =
            Modifier
                .align(if (right) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
                .fromEdge(strip.fromEdge, right)
                .size(strip.width, height)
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
    )
    val chosen = initials.indexOf(touched)
    if (chosen < 0) return@BoxWithConstraints
    val top = (maxHeight - height) / 2
    LetterColumn(initials, chosen, spacing, right, Modifier.absoluteOffset(y = top).fillMaxWidth())
    val size =
        with(LocalDensity.current) { BreuTheme.typography.indexLetter.lineHeight.toDp() } + BreuTheme.spacing.medium
    val beside = BreuTheme.spacing.small
    val lowest = (maxHeight - size).coerceAtLeast(0.dp)
    IndexLetter(
        letter = initials[chosen],
        modifier =
            Modifier
                .align(if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                .fromEdge(maxOf(BlockFromEdge, strip.fromEdge + strip.width + beside), right)
                .absoluteOffset(y = (top + spacing * (chosen + 0.5f) - size / 2).coerceIn(0.dp, lowest))
                .size(size)
                .clearAndSetSemantics {
                    contentDescription = initials[chosen]
                    testTag = "letter beside the finger"
                }
    )
}

/**
 * The [initials] with [spacing] between their centers, or as many of them as can be read, without the [chosen] one. The
 * two on each side of it are larger and further from the edge.
 */
@Composable
private fun LetterColumn(initials: List<String>, chosen: Int, spacing: Dp, right: Boolean, modifier: Modifier) =
    Box(modifier) {
        val style = BreuTheme.typography.caption
        val colors = MaterialTheme.colorScheme
        val line = with(LocalDensity.current) { style.lineHeight.toDp() }
        val step = ceil(line / spacing).toInt().coerceAtLeast(1)
        for (index in initials.indices) {
            val away = abs(index - chosen)
            if (away == 0 || away % step != 0) continue
            val near = NearLetters.getOrNull(away / step - 1)
            Text(
                text = initials[index],
                // The capitals of the larger ones are still lower than a line of the others.
                style = if (near == null) style else style.copy(fontSize = style.fontSize * near.scale),
                color = if (near == null) colors.onSurfaceVariant else colors.onBackground,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier
                        .align(if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                        .absoluteOffset(y = spacing * index + (spacing - line) / 2)
                        .fromEdge(near?.fromEdge ?: BreuTheme.spacing.medium, right)
            )
        }
    }

/** How a letter beside the chosen one is drawn, the closest one first. */
private class NearLetter(val scale: Float, val fromEdge: Dp)

private val NearLetters = listOf(NearLetter(scale = 1.5f, fromEdge = 42.dp), NearLetter(scale = 1.3f, fromEdge = 28.dp))
private val BlockFromEdge = 80.dp

@Composable
private fun Modifier.safeArea() = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

private fun Modifier.fromEdge(distance: Dp, right: Boolean) =
    if (right) absolutePadding(right = distance) else absolutePadding(left = distance)
