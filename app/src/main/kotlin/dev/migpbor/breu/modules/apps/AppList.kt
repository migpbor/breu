package dev.migpbor.breu.modules.apps

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppGroup
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.OTHER_INITIALS
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.textScale
import kotlinx.coroutines.Job

/** Every app, one per line. A star marks the pinned ones. */
@Composable
internal fun AppList(
    apps: AppsSource,
    icons: AppIconSource,
    favorites: FavoritesSource,
    style: AppStyle,
    modifier: Modifier = Modifier
) {
    // Null until the list is read. Stops listening to the system while the launcher is not on screen.
    val result by apps.apps.collectAsStateWithLifecycle(initialValue = null)
    val pinned by favorites.favorites.collectAsStateWithLifecycle(initialValue = null)
    when (val current = result) {
        null -> Box(modifier)

        DataResult.Missing -> QuietLine(stringResource(R.string.no_apps), modifier)

        DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable), modifier)

        is DataResult.Ok -> AppColumn(
            apps = current.value,
            icons = icons,
            style = style,
            pinned = (pinned as? DataResult.Ok)?.value.orEmpty(),
            onOpen = apps::open,
            favorites = favorites,
            modifier = modifier
        )
    }
}

/**
 * The apps, one per line. A tap opens one, a long press pins or unpins it and opens the menu. A line above says when that could not be
 * saved.
 *
 * @param groups the same apps by letter, to show a heading above each group, or null for a plain list. A heading is an
 * item of the list, as an app is.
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
    endSpace: Dp = 0.dp
) {
    val change = rememberFavoritesChange(favorites)
    val menu = LocalPressMenu.current
    Column(modifier) {
        if (change.failed) QuietLine(stringResource(R.string.save_failed))
        val key = { app: App -> "${app.packageName}/${app.activityName}" }
        val row = @Composable { app: App ->
            val isPinned = app in pinned
            AppRow(
                app = app,
                icons = icons,
                style = style,
                named = true,
                marked = isPinned,
                longClickLabel = stringResource(if (isPinned) R.string.unpin_app else R.string.pin_app),
                onClick = { onOpen(app) },
                onLongClick = {
                    change.last = favorites.toggle(app)
                    menu.open()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = endSpace)) {
            if (groups == null) items(apps, key) { row(it) }
            groups?.forEach { group ->
                item(key = group.initial, contentType = AppGroup::class) { InitialHeading(group.initial) }
                items(group.apps, key) { row(it) }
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
 * two modules of half width. At the smallest size each one is only its icon, when it has one, so that more of them fit.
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
    WholeItems(favorites.chunked(columns), key = { it.first().key }) { line ->
        Row(horizontalArrangement = Arrangement.spacedBy(if (named) BreuTheme.spacing.medium else 0.dp)) {
            line.forEach { row(it, named, Modifier.weight(1f)) }
            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun InitialHeading(initial: String) {
    val spoken = if (initial == OTHER_INITIALS) stringResource(R.string.other_initials) else initial
    Text(
        text = initial,
        style = BreuTheme.typography.sectionTitle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics {
                    heading()
                    contentDescription = spoken
                }.padding(top = BreuTheme.spacing.medium, bottom = BreuTheme.spacing.extraSmall)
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
    modifier: Modifier = Modifier
) = ListRow(
    name = app.label,
    named = named,
    clickLabel = null,
    longClickLabel = longClickLabel,
    onClick = onClick,
    onLongClick = onLongClick,
    start = {
        when (style) {
            AppStyle.ColorIcons -> AppIcon(app, icons, BreuTheme.colorPolicy)
            AppStyle.GrayIcons -> AppIcon(app, icons, ColorPolicy(inColor = emptySet()))
            AppStyle.TextOnly -> Unit
            AppStyle.Dots -> AppDot(app, icons, BreuTheme.colorPolicy)
            AppStyle.GrayDots -> AppDot(app, icons, ColorPolicy(inColor = emptySet()))
        }
    },
    mark = if (marked) ({ Mark(R.drawable.ic_pinned, stringResource(R.string.pinned)) }) else null,
    modifier = modifier
)

/** One item of a list of apps. Without its name on screen, screen readers still read it. */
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
    modifier: Modifier = Modifier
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
            .then(if (named) Modifier else Modifier.semantics { contentDescription = name })
            .minimumInteractiveComponentSize()
            .padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    start()
    if (named) {
        Text(
            text = name,
            style = BreuTheme.typography.body,
            // Large text needs the second line for names that fit in one otherwise.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
private fun AppIcon(app: App, icons: AppIconSource, colorPolicy: ColorPolicy) {
    val icon by produceState(initialValue = icons.cachedIcon(app), app, icons) {
        value = (icons.icon(app) as? DataResult.Ok)?.value
    }
    Box(Modifier.size(iconSize)) {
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

/** The outline keeps a color close to the background visible, and stands alone when the icon has no color. */
@Composable
private fun AppDot(app: App, icons: AppIconSource, colorPolicy: ColorPolicy) {
    val color by produceState(initialValue = icons.cachedMainColor(app), app, icons) { value = icons.mainColor(app) }
    val fill = (color as? DataResult.Ok)
        ?.let { colorPolicy.flatColor(ColorContent.AppDot, Color(it.value)) }
        ?: Color.Transparent
    Dot(fill)
}

@Composable
internal fun Dot(fill: Color) = Box(
    Modifier
        .size(BreuTheme.spacing.small + BreuTheme.spacing.extraSmall)
        .background(fill, CircleShape)
        .border(BreuTheme.spacing.line, MaterialTheme.colorScheme.outline, CircleShape)
)

internal val iconSize: Dp
    @Composable
    get() = BreuTheme.spacing.extraLarge + BreuTheme.spacing.small

/** A line of the list with an icon. */
private val rowHeight: Dp
    @Composable
    get() = iconSize + BreuTheme.spacing.small * 2

/** An icon and a word beside it, in text of the usual size. */
private val NameWidth = 100.dp
