package dev.migpbor.breu.modules.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import kotlinx.coroutines.flow.first

/** What holding an app opens, the same in every place that shows apps. Nothing changes until the user chooses. */
internal class AppMenu(
    private val apps: AppsSource,
    private val favorites: FavoritesSource,
    private val change: FavoritesChange,
    private val menu: PressMenu
) {
    fun open(app: App) = menu.openFor { itemsFor(app) }

    private suspend fun itemsFor(app: App): List<MenuItem> {
        val offers = apps.offers(app)
        val entries = when (val saved = favorites.entries.first()) {
            is DataResult.Ok -> saved.value
            DataResult.Missing, DataResult.Invalid -> emptyList()
        }
        val isPinned = entries.any { it is Favorite.Pinned && it.app.isSameAs(app) }
        val folders = entries.filterIsInstance<Favorite.Folder>().filter { folder ->
            folder.apps.none { it.isSameAs(app) }
        }
        return buildList {
            offers.shortcuts.forEach { add(MenuItem(it.label) { apps.openShortcut(app, it) }) }
            if (isPinned) {
                add(MenuItem(R.string.unpin_app) { unpin(app) })
            } else {
                add(MenuItem(R.string.pin_app) { change.last = favorites.pin(app) })
            }
            if (folders.isNotEmpty()) add(MenuItem(R.string.add_to_folder, more = folders.map { it.itemFor(app) }))
            add(MenuItem(R.string.app_info) { apps.openInfo(app) })
            if (offers.canUninstall) add(MenuItem(R.string.uninstall_app) { apps.uninstall(app) })
        }
    }

    private fun unpin(app: App) {
        val removal = favorites.unpin(app)
        change.last = removal.job
        menu.offerUndo(R.string.unpinned, isDone = removal::wasSaved) { change.last = removal.undo() }
    }

    private fun Favorite.Folder.itemFor(app: App): MenuItem {
        val add: () -> Unit = { change.last = favorites.addToFolder(id, app) }
        return if (name.isBlank()) MenuItem(R.string.folder, add) else MenuItem(name, add)
    }
}

/** An update of the app changes the rest of it. */
private fun App.isSameAs(other: App) = packageName == other.packageName && activityName == other.activityName

/** @param change where the list says that a change made from this menu could not be saved. */
@Composable
internal fun rememberAppMenu(apps: AppsSource, favorites: FavoritesSource, change: FavoritesChange): AppMenu {
    val menu = LocalPressMenu.current
    return remember(apps, favorites, change, menu) { AppMenu(apps, favorites, change, menu) }
}
