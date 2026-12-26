package dev.migpbor.breu.core.module

import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppSearch
import dev.migpbor.breu.modules.apps.AppSearchModule
import dev.migpbor.breu.modules.apps.FavoritesModule
import dev.migpbor.breu.modules.clock.ClockModule
import dev.migpbor.breu.modules.reading.CurrentBookModule
import dev.migpbor.breu.modules.reading.RecentBooksModule
import dev.migpbor.breu.modules.widget.WidgetModule

/** The modules this version of the app knows. */
class ModuleRegistry(val modules: List<BreuModule>) {
    private val byId = modules.associateBy { it.id }

    init {
        require(byId.size == modules.size) { "Two modules have the same id" }
    }

    fun find(moduleId: String): BreuModule? = byId[moduleId]

    /** The modules to render on [page], in order. Unknown ones are skipped. */
    fun resolve(page: Page): List<PlacedModule> = page.modules.mapNotNull(::place)

    /** Null when this version does not know the module. */
    fun place(instance: ModuleInstance): PlacedModule? = find(instance.moduleId)?.let { PlacedModule(instance, it) }
}

data class PlacedModule(val instance: ModuleInstance, val module: BreuModule)

/** Every module of the app. Register new ones here. */
fun appModules(
    apps: AppsSource,
    icons: AppIconSource,
    favorites: FavoritesSource,
    clock: ClockSource,
    widgets: WidgetSource,
    folders: FoldersSource,
    books: KoreaderBooksSource,
    koreader: KoreaderApp
): ModuleRegistry {
    val search = AppSearch()
    return ModuleRegistry(
        listOf(
            AppSearchModule(apps, icons, favorites, search),
            FavoritesModule(apps, icons, favorites, search),
            AppListModule(apps, icons, favorites, search),
            ClockModule(clock),
            CurrentBookModule(folders, books, koreader),
            RecentBooksModule(folders, books, koreader),
            WidgetModule(widgets)
        )
    )
}
