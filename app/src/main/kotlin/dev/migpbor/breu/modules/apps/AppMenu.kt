package dev.migpbor.breu.modules.apps

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalUndoOffers
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.NameQuestion
import dev.migpbor.breu.core.module.OwnMenu
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.UndoOffers
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.Removal
import java.util.UUID
import kotlinx.coroutines.flow.first

/** What holding an app opens, the same in every place that shows apps. Nothing changes until the user chooses. */
internal class AppMenu(
    private val apps: AppsSource,
    private val favorites: FavoritesSource,
    private val change: FavoritesChange,
    private val icons: AppIconSource,
    private val style: AppStyle,
    private val menu: PressMenu,
    private val undo: UndoOffers
) {
    fun open(app: App) = menu.openFor { menuOf(app) }

    private suspend fun menuOf(app: App): OwnMenu {
        val offers = apps.offers(app)
        val entries = when (val saved = favorites.entries.first()) {
            is DataResult.Ok -> saved.value
            DataResult.Missing, DataResult.Invalid -> emptyList()
        }
        val isPinned = entries.any { it is Favorite.Pinned && it.app.isSameAs(app) }
        val folders = entries.filterIsInstance<Favorite.Folder>().filter { folder ->
            folder.apps.none { it.isSameAs(app) }
        }
        val shortcuts = offers.shortcuts.map { MenuItem(it.label) { apps.openShortcut(app, it) } }
        val items = buildList {
            if (isPinned) {
                add(MenuItem(R.string.unpin_app) { unpin(app) })
            } else {
                add(MenuItem(R.string.pin_app) { change.last = favorites.pin(app) })
            }
            add(MenuItem(R.string.add_to_folder, more = folders.map { it.itemFor(app) } + newFolderFor(app)))
            add(MenuItem(R.string.app_info) { apps.openInfo(app) })
            if (offers.canUninstall) add(MenuItem(R.string.uninstall_app) { apps.uninstall(app) })
        }
        return OwnMenu(app.label, mark = { AppMarker(app, icons, style.markerColors) }, shortcuts, items)
    }

    private fun unpin(app: App) = offerUndo(R.string.unpinned, favorites.unpin(app))

    private fun offerUndo(@StringRes text: Int, removal: Removal) = undo.offer(text, removal, change)

    private fun Favorite.Folder.itemFor(app: App): MenuItem {
        val add = { offerUndo(R.string.moved_to_folder, favorites.moveToFolder(id, app)) }
        return if (name.isBlank()) MenuItem(R.string.folder, add) else MenuItem(name, add)
    }

    private fun newFolderFor(app: App) = MenuItem(
        R.string.new_folder,
        NameQuestion(R.string.folder_name, automaticName = R.string.folder) { name ->
            val id = UUID.randomUUID().toString()
            offerUndo(R.string.moved_to_folder, favorites.moveToNewFolder(id, name, app))
        }
    )
}

/**
 * Offers to undo [removal] once it is saved, and tells [change] about both. An app that was not a favorite leaves no
 * place, so there is nothing to undo.
 */
internal fun UndoOffers.offer(@StringRes text: Int, removal: Removal, change: FavoritesChange) {
    change.last = removal.job
    offer(text, isDone = removal::wasSaved) { change.last = removal.undo() }
}

/** An update of the app changes the rest of it. */
private fun App.isSameAs(other: App) = packageName == other.packageName && activityName == other.activityName

/**
 * @param change where the list says that a change made from this menu could not be saved.
 * @param style of the list, which says whether the marker in the menu is in color.
 */
@Composable
internal fun rememberAppMenu(
    apps: AppsSource,
    favorites: FavoritesSource,
    change: FavoritesChange,
    icons: AppIconSource,
    style: AppStyle
): AppMenu {
    val menu = LocalPressMenu.current
    val undo = LocalUndoOffers.current
    return remember(apps, favorites, change, icons, style, menu, undo) {
        AppMenu(apps, favorites, change, icons, style, menu, undo)
    }
}
