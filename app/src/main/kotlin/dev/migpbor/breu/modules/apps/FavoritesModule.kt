package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalStartSetupEntry
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.core.module.fillsPlace
import dev.migpbor.breu.core.module.position
import dev.migpbor.breu.core.module.positionSetting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.theme.BreuSpaces
import dev.migpbor.breu.ui.theme.Spaces

/**
 * The pinned apps and the folders, in the order of the user. A folder opens over the page, and Back, Home, a tap outside
 * or opening an app closes it.
 */
class FavoritesModule(
    private val apps: AppsSource,
    private val icons: AppIconSource,
    private val favorites: FavoritesSource
) : BreuModule {
    override val id = ModuleIds.FAVORITES
    override val name = R.string.favorites
    override val description = R.string.favorites_description
    override val settings = listOf(AppStyle.setting)
    override val position = positionSetting(key = "favorites_position")
    override val sharedSettings = listOf(position, AppMarkerChoice.setting)
    override val sizes = ModuleSizes(minimum = ModuleSize(6, ModuleWidth.Half), default = ModuleSize(9))
    override val permissions = emptySet<String>()

    /** The apps of every day are always in reach, as the app list is. */
    override val neverCloses = true
    override val setup = FavoritesSetup(AppPicker(apps, icons), favorites)

    private val entries = LastKnown(favorites.entries)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // The free space below the apps is of the module too, so that holding it opens the menu of the module.
        val whole = modifier.fillsPlace()
        // Null until the favorites are read. Stops listening while the module is not on screen.
        when (val current = entries.value()) {
            null -> Loading(whole)

            DataResult.Missing -> QuietLine(stringResource(R.string.no_favorites), whole, position.position())

            DataResult.Invalid ->
                SetupLine(stringResource(R.string.favorites_unreadable_tap), whole, position.position())

            is DataResult.Ok -> FavoriteRows(current.value, AppStyle.of(settings[AppStyle.setting]), whole)
        }
    }

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse? {
        val shown = (entries.value() as? DataResult.Ok)?.value ?: return null
        return rememberFavoriteSizes(shown, AppStyle.of(settings[AppStyle.setting]).hasIcon)
    }

    override fun hasEffect(setting: Setting<*>, settings: ModuleSettings) = AppStyle.hasEffect(setting, settings)

    override fun colorOf(settings: ModuleSettings) =
        AppStyle.colorIn(settings, icons = R.string.favorites_icons, markers = R.string.favorites_markers)

    @Composable
    override fun valueOf(settings: ModuleSettings): String = when (entries.value()) {
        DataResult.Missing -> stringResource(R.string.no_favorites_yet)
        else -> (summary(settings) as? ModuleSummary.Line)?.text.orEmpty()
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = when (val current = entries.value()) {
        null -> ModuleSummary.NameOnly

        DataResult.Missing -> ModuleSummary.Line(stringResource(R.string.no_favorites))

        DataResult.Invalid -> ModuleSummary.Line(stringResource(R.string.favorites_unreadable_tap))

        is DataResult.Ok -> {
            val count = remember(current.value) { current.value.countApps() }
            ModuleSummary.Line(pluralStringResource(R.plurals.favorite_apps, count, count))
        }
    }

    /** A line above says when a change made here could not be saved. */
    @Composable
    private fun FavoriteRows(entries: List<Favorite>, style: AppStyle, modifier: Modifier) {
        val change = rememberFavoritesChange(favorites)
        var openFolder by remember { mutableStateOf<String?>(null) }
        // Home pauses the launcher before it brings it back, and an app that opens does too.
        LifecycleResumeEffect(Unit) {
            onPauseOrDispose { openFolder = null }
        }
        val startAt = LocalStartSetupEntry.current
        val edit = { folder: Favorite.Folder -> startAt(FavoritesSetup.entryOf(folder)) }
        val menu = rememberAppMenu(apps, favorites, change, icons, style)
        val pinned = entries.filterIsInstance<Favorite.Pinned>().map { it.app }
        Column(modifier) {
            if (change.failed) QuietLine(stringResource(R.string.save_failed))
            FavoriteColumns(entries, canHideNames = style.hasIcon, position.position()) {
                    favorite,
                    named,
                    rowModifier
                ->
                when (favorite) {
                    is Favorite.Pinned -> AppRow(
                        app = favorite.app,
                        icons = icons,
                        style = style,
                        named = named,
                        marked = false,
                        onClick = { apps.open(favorite.app) },
                        onLongClick = { menu.open(favorite.app) },
                        modifier = rowModifier,
                        place = RowPlace.Favorites
                    )

                    is Favorite.Folder -> Box(rowModifier, propagateMinConstraints = true) {
                        FolderRow(
                            name = favorite.label,
                            style = style,
                            named = named,
                            onOpen = { openFolder = favorite.id },
                            onEdit = { edit(favorite) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (openFolder == favorite.id) {
                            OpenFolder(
                                name = favorite.label,
                                onEdit = {
                                    openFolder = null
                                    edit(favorite)
                                },
                                onClose = { openFolder = null }
                            ) {
                                // Over the page, so the spaces that the user chose for it are not here.
                                BreuSpaces(Spaces()) {
                                    if (favorite.apps.isEmpty()) {
                                        QuietLine(stringResource(R.string.empty_folder))
                                    } else {
                                        AppColumn(favorite.apps, icons, style, pinned, apps, favorites)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Also the ones in folders. An app can be in many places and counts once. */
private fun List<Favorite>.countApps(): Int = flatMap {
    when (it) {
        is Favorite.Pinned -> listOf(it.app)
        is Favorite.Folder -> it.apps
    }
}.distinct().size
