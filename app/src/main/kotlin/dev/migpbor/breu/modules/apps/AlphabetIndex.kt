package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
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
import dev.migpbor.breu.ui.theme.BreuPageEdges
import dev.migpbor.breu.ui.theme.BreuSlat
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.IndexLetter
import dev.migpbor.breu.ui.theme.OverSlats
import dev.migpbor.breu.ui.theme.PageMargins
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.pageContent
import dev.migpbor.breu.ui.theme.toPageEdges
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The letters at the edge of every page. They are hidden until the finger slides or stays on them, which opens the list
 * of every app at that letter, and the list follows the finger until it is lifted. It is not a module: like the search,
 * it is there whatever the page has.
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
        val apps = rememberAppsByLetter(installed)
        val strip = indexStrip(edge)
        val fade = rememberFade(open) { _, opens -> opens }
        val onLetter = { index: Int ->
            apps.goTo(index)
            onOpen()
        }
        LettersAtTheEdge(apps.initials, strip, barHeight(navigation), onLetter, modifier, apps::openSlat) {
            // The page stays whole below the list, so that it is there at once when the list closes.
            ScreenLayer(onScreen = !open, visible = { !open || fade.isRunning }) { page(strip) }
            if (open) AllApps(installed, apps, strip, style, Modifier.fadesIn(fade))
        }
    }

    @Composable
    private fun AllApps(
        installed: DataResult<List<App>>?,
        byLetter: AppsByLetter,
        strip: IndexStrip,
        style: AppStyle,
        modifier: Modifier
    ) = BreuPageBackground(modifier.fillMaxSize()) {
        val pinned = pinnedApps.value()
        BesideLetters(strip, Modifier.safeArea()) {
            when (installed) {
                null -> Unit

                DataResult.Missing -> QuietLine(stringResource(R.string.no_apps))

                DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable))

                is DataResult.Ok -> BelowLetter(byLetter, style) { endSpace ->
                    AppColumn(
                        apps = installed.value,
                        icons = icons,
                        style = style,
                        pinned = (pinned as? DataResult.Ok)?.value.orEmpty(),
                        source = apps,
                        favorites = favorites,
                        modifier = Modifier.fillMaxSize(),
                        scroll = byLetter.scroll,
                        groups = byLetter.groups,
                        focus = byLetter.focus,
                        endSpace = endSpace
                    )
                }
            }
        }
    }
}

/**
 * The apps in [groups], one for each letter, and where their list is.
 *
 * @param firstApps how many apps come before each letter.
 */
@Stable
internal class AppsByLetter(
    val groups: List<AppGroup>,
    private val firstApps: List<Int>,
    val scroll: LazyListState,
    val focus: ScrollFocus
) {
    val initials = groups.map { it.initial }

    /** Where the list is on screen. */
    internal var place by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** Where the app in focus is inside [other], from top to bottom in pixels, or null without a list. */
    internal fun openSlat(other: LayoutCoordinates): ClosedFloatingPointRange<Float>? {
        val list = place?.takeIf { it.isAttached && other.isAttached } ?: return null
        val mark = focus.mark ?: return null
        val top = other.localPositionOf(list, Offset.Zero).y
        return top + mark.start..top + mark.endInclusive
    }

    /** Of the app in focus, or null without apps. */
    val letter by derivedStateOf { initials.getOrNull(groups.indices.indexOfLast { firstApps[it] <= focus.index }) }

    /** Puts the first app of the letter at the top of the list, in focus. */
    fun goTo(letter: Int) {
        focus.choose(firstApps[letter])
        // Each letter but the first has a heading in the list, just before its first app.
        scroll.requestScrollToItem(firstApps[letter] + letter)
    }
}

@Composable
internal fun rememberAppsByLetter(installed: DataResult<List<App>>?): AppsByLetter {
    val groups = remember(installed) { (installed as? DataResult.Ok)?.value.orEmpty().byInitial() }
    val firstApps = remember(groups) { groups.runningFold(0) { before, group -> before + group.apps.size } }
    val scroll = rememberLazyListState()
    val headings = remember(groups) { groups.indices.drop(1).map { firstApps[it] + it - 1 } }
    val focus = rememberScrollFocus(scroll, headings)
    return remember(groups, firstApps, scroll, focus) { AppsByLetter(groups, firstApps, scroll, focus) }
}

/** The large letter of the app in focus, and the [list] of [apps] below it. */
@Composable
internal fun BelowLetter(apps: AppsByLetter, style: AppStyle, list: @Composable (endSpace: Dp) -> Unit) = Column {
    LetterInFocus(apps)
    BoxWithConstraints(Modifier.onGloballyPositioned { apps.place = it }) {
        // Lets the last app reach the top too.
        list((maxHeight - lowestRow(style)).coerceAtLeast(BreuTheme.spacing.large))
    }
}

/** Only this is composed again when the focus goes to another letter. */
@Composable
private fun LetterInFocus(apps: AppsByLetter) {
    val letter = apps.letter ?: return
    if (modulesAreSlats) {
        Box(Modifier.toPageEdges()) {
            BreuSlat(open = false) { InitialHeading(letter, large = true) }
        }
    } else {
        InitialHeading(letter, large = true)
    }
}

/**
 * The whole screen with the letters at the edge, over the [content].
 *
 * @param bar what is at the bottom of the screen and has no letters beside it.
 * @param onLetter the finger, or a screen reader, is on another of the [initials].
 * @param openSlat where the item in focus of the list is, in pixels from the top of what it gets. In a theme of slats the
 * letters over it have its colors.
 */
@Composable
internal fun LettersAtTheEdge(
    initials: List<String>,
    strip: IndexStrip,
    bar: Dp,
    onLetter: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>? = { null },
    content: @Composable () -> Unit
) {
    val viewConfiguration = LocalViewConfiguration.current
    val touch = remember(viewConfiguration) { LettersTouch(viewConfiguration) }
    val spacing = BreuTheme.spacing.large
    Box(modifier = modifier.fillMaxSize().opensLetters(touch, initials, strip, bar, spacing, onLetter)) {
        CompositionLocalProvider(LocalViewConfiguration provides touch, content = content)
        if (initials.isNotEmpty()) {
            Letters(initials, strip, touch, onLetter, openSlat, Modifier.safeArea().padding(bottom = bar))
        }
    }
}

/**
 * With the margins of a list with the letters, which would show over the names, and of a page when there are no letters.
 */
@Composable
internal fun BesideLetters(strip: IndexStrip, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val ofPage = BreuTheme.margins
    val letters = BreuTheme.spacing.extraLarge * 2
    val left = strip.edge == IndexEdge.Left
    val margins = PageMargins(
        left = if (left) maxOf(ofPage.left + strip.left, letters) else ofPage.left,
        right = if (strip.edge == IndexEdge.Right) maxOf(ofPage.right, letters) else ofPage.right
    )
    BreuPageEdges(margins) {
        Column(
            modifier = modifier
                .absolutePadding(left = margins.left, right = margins.right)
                // On the left the letters would be over the line, so there is none.
                .then(if (left) Modifier else Modifier.pageContent(ofPage.left)),
            content = content
        )
    }
}

/**
 * What screen readers find at the edge. While the letters have the finger, as [touch] says, it also draws them, larger
 * near the finger, with the chosen one in a block. With little room some are not drawn, but each keeps its place, so the
 * finger still finds it.
 *
 * @param onLetter a screen reader opens the list at a letter.
 */
@Composable
private fun Letters(
    initials: List<String>,
    strip: IndexStrip,
    touch: LettersTouch,
    onLetter: (index: Int) -> Unit,
    openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
    modifier: Modifier = Modifier
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val currentOnLetter by rememberUpdatedState(onLetter)
    val right = strip.edge == IndexEdge.Right
    // A few letters stay together instead of spreading over the whole edge.
    val spacing = minOf(maxHeight / initials.size, BreuTheme.spacing.large)
    val height = spacing * initials.size
    val name = stringResource(R.string.letters_on_edge)
    val open = stringResource(R.string.open_all_apps)
    Box(
        modifier =
            Modifier
                .align(if (right) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
                .size(strip.reach, height)
                .clearAndSetSemantics {
                    contentDescription = name
                    role = Role.Button
                    onClick(open) {
                        currentOnLetter(0)
                        true
                    }
                }
    )
    val chosen = initials.indexOf(touch.letter)
    if (chosen < 0) return@BoxWithConstraints
    val top = (maxHeight - height) / 2
    OverSlats(openSlat) {
        LetterColumn(initials, chosen, spacing, right, Modifier.absoluteOffset(y = top).fillMaxWidth())
    }
    val size =
        with(LocalDensity.current) { BreuTheme.typography.indexLetter.lineHeight.toDp() } + BreuTheme.spacing.medium
    val beside = BreuTheme.spacing.small
    val lowest = (maxHeight - size).coerceAtLeast(0.dp)
    IndexLetter(
        letter = initials[chosen],
        modifier =
            Modifier
                .align(if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                .fromEdge(maxOf(BlockFromEdge, strip.reach + beside), right)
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
