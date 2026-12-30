package dev.migpbor.breu.modules.apps

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withStarted
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.core.nav.ScrollFocus
import dev.migpbor.breu.core.nav.followsScroll
import dev.migpbor.breu.core.nav.largerInFocus
import dev.migpbor.breu.core.nav.rememberScrollFocus
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppGroup
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.OTHER_INITIALS
import dev.migpbor.breu.ui.theme.BreuAppMarker
import dev.migpbor.breu.ui.theme.BreuLetterInFocus
import dev.migpbor.breu.ui.theme.BreuSlat
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.textScale
import dev.migpbor.breu.ui.theme.toPageEdges
import kotlin.math.ceil
import kotlinx.coroutines.Job

/**
 * Every app, one per line. A star marks the [pinned] ones.
 *
 * @param installed null until the list is read.
 */
@Composable
internal fun AppList(
    installed: DataResult<List<App>>?,
    pinned: List<App>,
    source: AppsSource,
    icons: AppIconSource,
    favorites: FavoritesSource,
    style: AppStyle,
    modifier: Modifier = Modifier
) {
    val scroll = rememberLazyListState()
    when (installed) {
        null -> Loading(modifier)

        DataResult.Missing -> QuietLine(stringResource(R.string.no_apps), modifier)

        DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable), modifier)

        is DataResult.Ok -> AppColumn(
            apps = installed.value,
            icons = icons,
            style = style,
            pinned = pinned,
            source = source,
            favorites = favorites,
            modifier = modifier,
            scroll = scroll,
            focus = rememberScrollFocus(scroll)
        )
    }
}

/** Where a row of [ListRow] is, which decides how it uses its space. */
internal enum class RowPlace {
    List,

    /** As tall as its caller says, with the name in one line. */
    Favorites,
    AllApps,

    /** The app in focus in a theme whose lists are made of slats. */
    OpenSlat;

    val nameStyle: TextStyle
        @Composable
        get() = when (this) {
            List -> BreuTheme.typography.body
            Favorites -> BreuTheme.typography.favoriteName
            AllApps -> BreuTheme.typography.appName
            OpenSlat -> BreuTheme.typography.firstAppName
        }
}

/**
 * The apps, one per line. A tap opens one, and a long press opens its menu. A line above says when what was chosen there
 * could not be saved.
 *
 * @param groups the same apps by letter, to show a heading above each group, or null for a plain list. A heading is an
 * item of the list, as an app is. The first group has none, because the letter in focus is above the list.
 * @param focus of [scroll]. The app in focus has a larger name. Null for a list without a focus.
 * @param endSpace the empty space after the last app of a list that scrolls.
 */
@Composable
internal fun AppColumn(
    apps: List<App>,
    icons: AppIconSource,
    style: AppStyle,
    pinned: List<App>,
    source: AppsSource,
    favorites: FavoritesSource,
    modifier: Modifier = Modifier,
    scroll: LazyListState = rememberLazyListState(),
    groups: List<AppGroup>? = null,
    focus: ScrollFocus? = null,
    endSpace: Dp = 0.dp
) {
    val change = rememberFavoritesChange(favorites)
    val menu = rememberAppMenu(source, favorites, change, icons, style)
    Column(modifier) {
        if (change.failed) QuietLine(stringResource(R.string.save_failed))
        AppLines(apps, scroll, groups, focus, endSpace) { app, place, inFocus ->
            AppRow(
                app = app,
                icons = icons,
                style = style,
                named = true,
                place = place,
                marked = app in pinned,
                onClick = { source.open(app) },
                onLongClick = { menu.open(app) },
                modifier = Modifier.fillMaxWidth(),
                inFocus = inFocus
            )
        }
    }
}

/**
 * The list of every place that shows apps one per line, whatever a touch on a [row] does. The other parameters are those
 * of [AppColumn].
 */
@Composable
internal fun AppLines(
    apps: List<App>,
    scroll: LazyListState,
    groups: List<AppGroup>?,
    focus: ScrollFocus?,
    endSpace: Dp,
    row: @Composable (App, RowPlace, inFocus: (() -> Float)?) -> Unit
) {
    // The app list on a page stays as its page: it never closes, and slats are for a list that has the whole screen.
    val slats = modulesAreSlats && groups != null
    val follows = if (focus == null) Modifier else Modifier.followsScroll(focus)
    LazyColumn(
        state = scroll,
        contentPadding = PaddingValues(bottom = endSpace),
        modifier = if (slats) follows.toPageEdges() else follows
    ) { lines(apps, groups, focus, slats, row) }
}

private fun LazyListScope.lines(
    apps: List<App>,
    groups: List<AppGroup>?,
    focus: ScrollFocus?,
    slats: Boolean,
    row: @Composable (App, RowPlace, inFocus: (() -> Float)?) -> Unit
) {
    val key = { app: App -> "${app.packageName}/${app.activityName}" }
    if (groups == null) {
        itemsIndexed(apps, { _, app -> key(app) }) { index, app ->
            row(app, RowPlace.List, focus?.closenessTo(index))
        }
    }
    var before = 0
    groups?.forEach { group ->
        val first = before
        if (first > 0) {
            item(key = group.initial, contentType = AppGroup::class) {
                if (slats) {
                    BreuSlat(open = false) { InitialHeading(group.initial, large = false) }
                } else {
                    InitialHeading(group.initial, large = false)
                }
            }
        }
        itemsIndexed(group.apps, { _, app -> key(app) }) { index, app ->
            if (slats) {
                val open = focus?.isOn(first + index) == true
                BreuSlat(open) { row(app, if (open) RowPlace.OpenSlat else RowPlace.AllApps, null) }
            } else {
                row(app, RowPlace.AllApps, focus?.closenessTo(first + index))
            }
        }
        before += group.apps.size
    }
}

/**
 * The last change that one list or screen made to the favorites. Only the one that made it says when it could not be
 * saved, because the same page can have two.
 */
internal class FavoritesChange(private val source: State<Job?>) {
    var last by mutableStateOf<Job?>(null)

    /** Until a later change is saved or the launcher is left. */
    val failed: Boolean
        get() = last != null && last == source.value
}

@Composable
internal fun rememberFavoritesChange(favorites: FavoritesSource): FavoritesChange {
    val failed = favorites.failedChange.collectAsStateWithLifecycle()
    val change = remember(failed) { FavoritesChange(failed) }
    LifecycleStartEffect(change) {
        onStopOrDispose { change.last = null }
    }
    return change
}

/**
 * As many whole [favorites] as fit, from left to right and then down. At full width there are two columns, which line up with
 * two modules of half width. They get a little lower when one more line then fits, and a little further
 * apart when there is room left. At the smallest size each one is only its icon, when it has one, so that more of them
 * fit.
 *
 * @param position away from the left, the columns are only as wide as the longest name and move together.
 */
@Composable
internal fun FavoriteColumns(
    favorites: List<Favorite>,
    canHideNames: Boolean,
    position: ContentPosition,
    row: @Composable (Favorite, named: Boolean, Modifier) -> Unit
) {
    val sizes = rememberFavoriteSizes(favorites, canHideNames)
    BoxWithConstraints {
        val spacing = BreuTheme.spacing
        val grid = remember(sizes, constraints, spacing) {
            sizes.gridIn(IntSize(constraints.maxWidth, constraints.maxHeight), spacing)
        }
        val lines = favorites.chunked(grid.columns).let { if (grid.named) it.take(grid.shown) else it }
        val gap = if (grid.named) BreuTheme.themeSpacing.medium else 0.dp
        val ofHeight = if (grid.named) Modifier.height(grid.height) else Modifier
        val block = if (grid.named) {
            Modifier.width(IntrinsicSize.Max)
        } else {
            Modifier.width(LocalMinimumInteractiveComponentSize.current * lines.maxOfOrNull { it.size }.orZero())
        }
        val line = @Composable { line: List<Favorite>, columns: Int ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                line.forEach { row(it, grid.named, Modifier.weight(1f).then(ofHeight)) }
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (position == ContentPosition.Left) {
            WholeItems(lines, key = { it.first().key }) { line(it, grid.columns) }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = BiasAbsoluteAlignment(position.bias, TOP)) {
                // Unlike in a list of whole items, the width can be asked before anything is drawn.
                Column(block) {
                    lines.take(grid.shown).forEach { key(it.first().key) { line(it, lines.first().size) } }
                }
            }
        }
    }
}

private fun Int?.orZero() = this ?: 0

private val ContentPosition.bias: Float
    get() = when (this) {
        ContentPosition.Left -> -1f
        ContentPosition.Center -> 0f
        ContentPosition.Right -> 1f
    }

private const val TOP = -1f

/** @param shown how many lines there are, each with the same [height] when the favorites are [named]. */
internal class FavoriteGrid(val columns: Int, val named: Boolean, val shown: Int, val height: Dp)

/** What the [favorites] and the text decide about their grid, whatever its place is. */
@Composable
internal fun rememberFavoriteSizes(favorites: List<Favorite>, canHideNames: Boolean): FavoriteSizes {
    val density = LocalDensity.current
    val type = BreuTheme.typography
    val touch = LocalMinimumInteractiveComponentSize.current
    val theme = BreuTheme.themeSpacing
    val icon = iconSize
    val count = favorites.size
    val hasDetails = favorites.any { it is Favorite.Pinned && it.app.detail != null }
    return remember(count, hasDetails, canHideNames, density, type, touch, theme, icon) {
        with(density) {
            FavoriteSizes(
                count = count,
                canHideNames = canHideNames,
                density = this,
                touch = touch,
                theme = theme,
                icon = icon,
                nameWidth = NameWidth * textScale(),
                name = type.favoriteName.lineHeight.toDp(),
                detail = if (hasDetails) type.caption.lineHeight.toDp() else null
            )
        }
    }
}

/**
 * How the favorites use their place.
 *
 * @param name the height of the name in one line, and [detail] the one of what is below it, or null without any.
 */
internal class FavoriteSizes(
    private val count: Int,
    private val canHideNames: Boolean,
    private val density: Density,
    private val touch: Dp,
    private val theme: Spacing,
    private val icon: Dp,
    private val nameWidth: Dp,
    private val name: Dp,
    private val detail: Dp?
) : HeightUse {
    /** A line of the list with an icon. */
    private val iconRow = icon + theme.small * 2

    private fun hasTwoColumns(width: Int) = with(density) { (width.toDp() - theme.medium) / 2 >= nameWidth }

    fun gridIn(place: IntSize, spacing: Spacing): FavoriteGrid = with(density) {
        val twoColumns = hasTwoColumns(place.width)
        val named = !canHideNames || twoColumns || place.height.toDp() >= iconRow * 3
        val columns = when {
            !named -> (place.width.toDp() / touch).toInt().coerceAtLeast(1)
            twoColumns -> 2
            else -> 1
        }
        val lines = ceil(count / columns.toFloat()).toInt()
        val lowest = if (named) lowestWith(spacing) else iconsWith(spacing)
        val shown = (place.height.toDp() / lowest).toInt().coerceIn(1, lines.coerceAtLeast(1))
        // In whole pixels, because rounding up would leave no room for the last line.
        val share = (place.height / shown).toDp()
        val tallest = spacing.favorite
        val height = share.coerceIn(
            lowest,
            // Lines that got taller with their text get as much taller here.
            maxOf(tallest, lowest + (tallest - touch)).coerceAtLeast(lowest)
        )
        FavoriteGrid(columns, named, shown, height)
    }

    /** A line of icons alone. */
    private fun iconsWith(spacing: Spacing): Dp = maxOf(icon + spacing.small * 2, touch + spacing.extraRow(theme))

    private fun lowestWith(spacing: Spacing): Dp {
        val text = if (detail != null) name + detail + theme.extraSmall else name + theme.small
        return maxOf(LowestRow, text) + spacing.extraRow(theme)
    }

    /** Lines that can be touched do not get lower than a finger needs, unless they already are. */
    override fun least(place: IntSize, spacing: Spacing): Int = with(density) {
        val grid = gridIn(place, theme)
        if (!grid.named) return iconsIn(place, spacing)
        val row = maxOf(minOf(grid.height, touch), lowestWith(theme)) + spacing.extraRow(theme)
        // With less than this, the names would go.
        val withNames = if (canHideNames && !hasTwoColumns(place.width)) ceil((iconRow * 3).toPx()).toInt() + 1 else 0
        maxOf(ceil(row.toPx()).toInt() * grid.shown, withNames)
    }

    override fun used(place: IntSize): Int = with(density) {
        val grid = gridIn(place, theme)
        if (grid.named) grid.height.roundToPx() * grid.shown else iconsIn(place, theme)
    }

    /** The lines of icons alone that [place] shows with the spacing of the theme, with another [spacing]. */
    private fun iconsIn(place: IntSize, spacing: Spacing): Int = with(density) {
        ceil(iconsWith(spacing).toPx()).toInt() * gridIn(place, theme).shown
    }
}

/**
 * @param large for the letter of the app in focus, above the list.
 * @param besideLeftEdge whether the letters are at the left edge.
 */
@Composable
internal fun InitialHeading(initial: String, large: Boolean, besideLeftEdge: Boolean = false) {
    val spoken = if (initial == OTHER_INITIALS) stringResource(R.string.other_initials) else initial
    val space = BreuTheme.spacing
    if (large) {
        BreuLetterInFocus(
            initial,
            spoken,
            Modifier.fillMaxWidth().padding(top = space.small, bottom = space.medium),
            besideLeftEdge
        )
    } else {
        Text(
            text = initial,
            style = BreuTheme.typography.groupInitial,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        heading()
                        contentDescription = spoken
                    }.padding(top = space.medium, bottom = space.extraSmall)
        )
    }
}

@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier, position: ContentPosition = ContentPosition.Left) =
    Text(
        text = text,
        textAlign = position.textAlign,
        style = BreuTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = BreuTheme.spacing.small)
    )

@Composable
internal fun AppRow(
    app: App,
    icons: AppIconSource,
    style: AppStyle,
    named: Boolean,
    marked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    place: RowPlace = RowPlace.List,
    inFocus: (() -> Float)? = null
) = ListRow(
    name = app.label,
    detail = app.detail,
    named = named,
    place = place,
    clickLabel = null,
    longClickLabel = stringResource(R.string.open_menu),
    onClick = onClick,
    onLongClick = onLongClick,
    start = { AppStart(app, icons, style, place, named, inFocus) },
    mark = if (marked) ({ Mark(R.drawable.ic_pinned, stringResource(R.string.pinned)) }) else null,
    modifier = modifier,
    inFocus = inFocus
)

/** What the [style] has before the name of an app. The other parameters are those of [ListRow]. */
@Composable
internal fun AppStart(
    app: App,
    icons: AppIconSource,
    style: AppStyle,
    place: RowPlace,
    named: Boolean = true,
    inFocus: (() -> Float)? = null
) = when (style) {
    AppStyle.ColorIcons -> AppIcon(app, icons, BreuTheme.colorPolicy, iconSize(place, named))

    AppStyle.GrayIcons -> AppIcon(app, icons, ColorPolicy(inColor = emptySet()), iconSize(place, named))

    AppStyle.TextOnly -> Unit

    AppStyle.Dots, AppStyle.GrayDots -> {
        // A larger one goes beyond the start of the list, where a module on a page is cut.
        val grows = inFocus.takeIf { place == RowPlace.AllApps }
        AppMarker(app, icons, style.markerColors, grows ?: { 0f })
    }
}

/** In color only when the style is. */
internal val AppStyle.markerColors: ColorPolicy
    @Composable
    get() = when (this) {
        AppStyle.ColorIcons, AppStyle.Dots -> BreuTheme.colorPolicy
        AppStyle.GrayIcons, AppStyle.TextOnly, AppStyle.GrayDots -> ColorPolicy(inColor = emptySet())
    }

/** One item of a list of apps, which a tap opens and a long press does more with. */
@Composable
internal fun ListRow(
    name: String,
    named: Boolean,
    clickLabel: String?,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    start: @Composable () -> Unit,
    mark: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    place: RowPlace = RowPlace.List,
    detail: String? = null,
    inFocus: (() -> Float)? = null
) = ListRow(
    name = name,
    named = named,
    start = start,
    mark = mark,
    place = place,
    detail = detail,
    inFocus = inFocus,
    modifier =
        modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = clickLabel,
            onLongClickLabel = longClickLabel,
            onLongClick = onLongClick,
            onClick = onClick
        )
)

/**
 * One item of a list of apps. Without its name on screen, screen readers still read it.
 *
 * @param modifier also has what a touch on the row does.
 * @param detail a quiet line below the name, which tells it apart from another one with the same name.
 * @param inFocus how close the row is to the focus of its list, from 0 to 1, or null in a list without one.
 */
@Composable
internal fun ListRow(
    name: String,
    named: Boolean,
    start: @Composable () -> Unit,
    mark: (@Composable () -> Unit)?,
    modifier: Modifier,
    place: RowPlace = RowPlace.List,
    detail: String? = null,
    inFocus: (() -> Float)? = null
) = Row(
    modifier =
        modifier
            .then(
                if (named) {
                    Modifier
                } else {
                    Modifier.semantics {
                        contentDescription =
                            listOfNotNull(name, detail).joinToString()
                    }
                }
            )
            .then(
                when {
                    named && place == RowPlace.Favorites -> Modifier

                    place == RowPlace.OpenSlat ->
                        Modifier.heightIn(min = OpenSlatRow).padding(vertical = BreuTheme.spacing.small)

                    else ->
                        Modifier
                            .minimumInteractiveComponentSize()
                            .roomBetweenLines()
                            .padding(vertical = BreuTheme.spacing.small)
                }
            ),
    horizontalArrangement = Arrangement.spacedBy(
        if (place == RowPlace.Favorites) BreuTheme.themeSpacing.small else BreuTheme.themeSpacing.medium
    ),
    verticalAlignment = Alignment.CenterVertically
) {
    start()
    if (named) {
        // Known before the name is drawn, and read by nothing else.
        val nameWidth = remember { floatArrayOf(0f) }
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = place.nameStyle,
                // Large text needs the second line for names that fit in one otherwise.
                maxLines = if (place == RowPlace.Favorites) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { nameWidth[0] = it.longestLine() },
                modifier = if (inFocus == null) {
                    Modifier
                } else {
                    val type = BreuTheme.typography
                    Modifier.largerInFocus(
                        ratio = type.firstAppName.fontSize.value / type.appName.fontSize.value,
                        lines = { nameWidth[0] },
                        room = BreuTheme.themeSpacing.small,
                        upwards = detail != null,
                        closeness = inFocus
                    )
                }
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = BreuTheme.typography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    // Two long ones differ at the end.
                    overflow = TextOverflow.StartEllipsis
                )
            }
        }
        mark?.invoke()
    }
}

/** A row of text alone is as tall as a finger needs, and looser lines add to that. */
@Composable
private fun Modifier.roomBetweenLines(): Modifier {
    val extra = BreuTheme.spacing.extraRow(BreuTheme.themeSpacing)
    return if (extra == 0.dp) this else heightIn(min = LocalMinimumInteractiveComponentSize.current + extra)
}

private fun TextLayoutResult.longestLine() = (0 until lineCount).maxOf { getLineRight(it) - getLineLeft(it) }

/** A quiet mark after a name. */
@Composable
internal fun Mark(@DrawableRes icon: Int, description: String) = Icon(
    painter = painterResource(icon),
    contentDescription = description,
    tint = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Leaves its space empty until the icon is read, or if it cannot be. */
@Composable
private fun AppIcon(app: App, icons: AppIconSource, colorPolicy: ColorPolicy, size: Dp) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val icon by produceState(initialValue = icons.cachedIcon(app), app, icons, lifecycle) {
        lifecycle.untilOnScreen()
        value = (icons.icon(app) as? DataResult.Ok)?.value
    }
    Box(Modifier.size(size)) {
        icon?.let {
            Image(
                bitmap = remember(it) { it.asImageBitmap() },
                contentDescription = null,
                colorFilter = colorPolicy.imageFilter(ColorContent.AppIcon),
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/** Leaves its place empty until the color is read. An icon without a color, or that cannot be read, has a gray marker. */
@Composable
internal fun AppMarker(app: App, icons: AppIconSource, colorPolicy: ColorPolicy, inFocus: () -> Float = { 0f }) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val read by produceState(initialValue = icons.cachedMainColor(app), app, icons, lifecycle) {
        lifecycle.untilOnScreen()
        value = icons.mainColor(app)
    }
    val color = when (val result = read) {
        null -> Color.Transparent
        is DataResult.Ok -> Color(result.value)
        DataResult.Missing, DataResult.Invalid -> null
    }
    BreuAppMarker(color, colorPolicy = colorPolicy, inFocus = inFocus)
}

/** A page that is ready beside the one on screen reads no icon. */
private suspend fun Lifecycle.untilOnScreen() = withStarted {}

internal val iconSize: Dp
    @Composable
    get() = BreuTheme.themeSpacing.extraLarge + BreuTheme.themeSpacing.small

/** Smaller beside a name among the favorites, whose lines are lower. */
@Composable
internal fun iconSize(place: RowPlace, named: Boolean): Dp =
    if (named && place == RowPlace.Favorites) BreuTheme.spacing.extraLarge else iconSize

/** A row of the list of all apps with its name in one line and nothing below it. */
@Composable
internal fun lowestRow(style: AppStyle): Dp {
    val name = with(LocalDensity.current) { BreuTheme.typography.appName.lineHeight.toDp() }
    val content = if (style.hasIcon) maxOf(name, iconSize) else name
    // The app in focus is the last one that reaches the top.
    val lowest = if (modulesAreSlats) OpenSlatRow else LocalMinimumInteractiveComponentSize.current
    return maxOf(content + BreuTheme.spacing.small * 2, lowest)
}

/** The app in focus among slats, as in docs/design/persiana/letters. */
private val OpenSlatRow = 68.dp

/** Of the favorites with a name, in text of the usual size. */
private val LowestRow = 40.dp

/** An icon and a word beside it, in text of the usual size. */
private val NameWidth = 100.dp
