package dev.migpbor.breu.modules.apps

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withStarted
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppGroup
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.OTHER_INITIALS
import dev.migpbor.breu.ui.theme.BreuAppMarker
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow
import dev.migpbor.breu.ui.theme.textScale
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
    onOpen: (App) -> Unit,
    icons: AppIconSource,
    favorites: FavoritesSource,
    style: AppStyle,
    modifier: Modifier = Modifier
) {
    when (installed) {
        null -> Loading(modifier)

        DataResult.Missing -> QuietLine(stringResource(R.string.no_apps), modifier)

        DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable), modifier)

        is DataResult.Ok -> AppColumn(
            apps = installed.value,
            icons = icons,
            style = style,
            pinned = pinned,
            onOpen = onOpen,
            favorites = favorites,
            modifier = modifier
        )
    }
}

/** Where a row of [ListRow] is, which decides how it uses its space. */
internal enum class RowPlace {
    List,

    /** As tall as its caller says, with the name in one line. */
    Favorites,
    AllApps,

    /** The first app of the letter that the finger chose. */
    FirstOfLetter;

    val nameStyle: TextStyle
        @Composable
        get() = when (this) {
            List -> BreuTheme.typography.body
            Favorites -> BreuTheme.typography.favoriteName
            AllApps -> BreuTheme.typography.appName
            FirstOfLetter -> BreuTheme.typography.firstAppName
        }
}

/**
 * The apps, one per line. A tap opens one, a long press pins or unpins it and opens the menu. A line above says when that could not be
 * saved.
 *
 * @param groups the same apps by letter, to show a heading above each group, or null for a plain list. A heading is an
 * item of the list, as an app is.
 * @param chosen which of the [groups] the finger chose. Its heading and its first app are larger.
 * @param endSpace the empty space after the last app of a list that scrolls.
 */
@Composable
internal fun AppColumn(
    apps: List<App>,
    icons: AppIconSource,
    style: AppStyle,
    pinned: List<App>,
    onOpen: (App) -> Unit,
    favorites: FavoritesSource,
    modifier: Modifier = Modifier,
    scroll: LazyListState = rememberLazyListState(),
    groups: List<AppGroup>? = null,
    chosen: Int = 0,
    endSpace: Dp = 0.dp
) {
    val change = rememberFavoritesChange(favorites)
    val menu = LocalPressMenu.current
    Column(modifier) {
        if (change.failed) QuietLine(stringResource(R.string.save_failed))
        val key = { app: App -> "${app.packageName}/${app.activityName}" }
        val row = @Composable { app: App, place: RowPlace ->
            val isPinned = app in pinned
            AppRow(
                app = app,
                icons = icons,
                style = style,
                named = true,
                place = place,
                marked = isPinned,
                longClickLabel = stringResource(if (isPinned) R.string.unpin_app else R.string.pin_app),
                onClick = { onOpen(app) },
                onLongClick = {
                    change.last = favorites.toggle(app)
                    menu.open()
                },
                modifier = Modifier
                    .mattersNow(if (place == RowPlace.FirstOfLetter) MattersNow.Chosen else null)
                    .fillMaxWidth()
            )
        }
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = endSpace)) {
            if (groups == null) items(apps, key) { row(it, RowPlace.List) }
            groups?.forEachIndexed { index, group ->
                val isChosen = index == chosen
                item(key = group.initial, contentType = AppGroup::class) { InitialHeading(group.initial, isChosen) }
                items(group.apps, key) {
                    row(it, if (isChosen && it == group.apps.first()) RowPlace.FirstOfLetter else RowPlace.AllApps)
                }
            }
        }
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
 * two modules of half width. They get a little lower when one more line then fits. At the smallest size each one is only
 * its icon, when it has one, so that more of them fit.
 */
@Composable
internal fun FavoriteColumns(
    favorites: List<Favorite>,
    canHideNames: Boolean,
    row: @Composable (Favorite, named: Boolean, Modifier) -> Unit
) = BoxWithConstraints {
    val nameWidth = NameWidth * LocalDensity.current.textScale()
    val twoColumns = (maxWidth - BreuTheme.spacing.medium) / 2 >= nameWidth
    val named = !canHideNames || twoColumns || maxHeight >= rowHeight * 3
    val columns = when {
        !named -> (maxWidth / LocalMinimumInteractiveComponentSize.current).toInt().coerceAtLeast(1)
        twoColumns -> 2
        else -> 1
    }
    val lines = favorites.chunked(columns)
    val hasDetails = favorites.any { it is Favorite.Pinned && it.app.detail != null }
    val lowest = with(LocalDensity.current) {
        val name = BreuTheme.typography.favoriteName.lineHeight.toDp()
        val detail = BreuTheme.typography.caption.lineHeight.toDp()
        val text = if (hasDetails) name + detail + BreuTheme.spacing.extraSmall else name + BreuTheme.spacing.small
        maxOf(LowestRow, text)
    }
    val shown = (maxHeight / lowest).toInt().coerceIn(1, lines.size.coerceAtLeast(1))
    // In whole pixels, because rounding up would leave no room for the last line.
    val share = with(LocalDensity.current) { (constraints.maxHeight / shown).toDp() }
    val height = share.coerceIn(lowest, maxOf(lowest, LocalMinimumInteractiveComponentSize.current))
    val ofHeight = if (named) Modifier.height(height) else Modifier
    WholeItems(if (named) lines.take(shown) else lines, key = { it.first().key }) { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(if (named) BreuTheme.spacing.medium else 0.dp)) {
            line.forEach { row(it, named, Modifier.weight(1f).then(ofHeight)) }
            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun InitialHeading(initial: String, chosen: Boolean) {
    val spoken = if (initial == OTHER_INITIALS) stringResource(R.string.other_initials) else initial
    Text(
        text = initial,
        style = if (chosen) BreuTheme.typography.initial else BreuTheme.typography.groupInitial,
        color = if (chosen) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics {
                    heading()
                    contentDescription = spoken
                }.padding(
                    top = if (chosen) BreuTheme.spacing.small else BreuTheme.spacing.medium,
                    bottom = if (chosen) BreuTheme.spacing.medium else BreuTheme.spacing.extraSmall
                )
    )
}

@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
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
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    place: RowPlace = RowPlace.List
) = ListRow(
    name = app.label,
    detail = app.detail,
    named = named,
    place = place,
    clickLabel = null,
    longClickLabel = longClickLabel,
    onClick = onClick,
    onLongClick = onLongClick,
    start = {
        when (style) {
            AppStyle.ColorIcons -> AppIcon(app, icons, BreuTheme.colorPolicy, iconSize(place, named))
            AppStyle.GrayIcons -> AppIcon(app, icons, ColorPolicy(inColor = emptySet()), iconSize(place, named))
            AppStyle.TextOnly -> Unit
            AppStyle.Dots -> AppMarker(app, icons, BreuTheme.colorPolicy)
            AppStyle.GrayDots -> AppMarker(app, icons, ColorPolicy(inColor = emptySet()))
        }
    },
    mark = if (marked) ({ Mark(R.drawable.ic_pinned, stringResource(R.string.pinned)) }) else null,
    modifier = modifier
)

/**
 * One item of a list of apps. Without its name on screen, screen readers still read it.
 *
 * @param detail a quiet line below the name, which tells it apart from another one with the same name.
 */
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
    detail: String? = null
) = Row(
    modifier =
        modifier
            .combinedClickable(
                role = Role.Button,
                onClickLabel = clickLabel,
                onLongClickLabel = longClickLabel,
                onLongClick = onLongClick,
                onClick = onClick
            )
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
                if (named && place == RowPlace.Favorites) {
                    Modifier
                } else {
                    Modifier.minimumInteractiveComponentSize().padding(vertical = BreuTheme.spacing.small)
                }
            ),
    horizontalArrangement = Arrangement.spacedBy(
        if (place == RowPlace.Favorites) BreuTheme.spacing.small else BreuTheme.spacing.medium
    ),
    verticalAlignment = Alignment.CenterVertically
) {
    start()
    if (named) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = place.nameStyle,
                // Large text needs the second line for names that fit in one otherwise.
                maxLines = if (place == RowPlace.Favorites) 1 else 2,
                overflow = TextOverflow.Ellipsis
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
private fun AppMarker(app: App, icons: AppIconSource, colorPolicy: ColorPolicy) {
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
    BreuAppMarker(color, colorPolicy = colorPolicy)
}

/** A page that is ready beside the one on screen reads no icon. */
private suspend fun Lifecycle.untilOnScreen() = withStarted {}

internal val iconSize: Dp
    @Composable
    get() = BreuTheme.spacing.extraLarge + BreuTheme.spacing.small

/** Smaller beside a name among the favorites, whose lines are lower. */
@Composable
internal fun iconSize(place: RowPlace, named: Boolean): Dp =
    if (named && place == RowPlace.Favorites) BreuTheme.spacing.extraLarge else iconSize

/** A line of the list with an icon. */
private val rowHeight: Dp
    @Composable
    get() = iconSize + BreuTheme.spacing.small * 2

/** Of the favorites with a name, in text of the usual size. */
private val LowestRow = 40.dp

/** An icon and a word beside it, in text of the usual size. */
private val NameWidth = 100.dp
