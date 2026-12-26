package dev.migpbor.breu.core.module

import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppSearch
import dev.migpbor.breu.modules.apps.AppSearchModule

/** The modules this version of the app knows. */
class ModuleRegistry(val modules: List<BreuModule>) {
    private val byId = modules.associateBy { it.id }

    init {
        require(byId.size == modules.size) { "Two modules have the same id" }
    }

    fun find(moduleId: String): BreuModule? = byId[moduleId]

    /** The modules to render on [page], in order. Unknown ones are skipped. */
    fun resolve(page: Page): List<PlacedModule> = page.modules.mapNotNull { instance ->
        find(instance.moduleId)?.let { PlacedModule(instance, it) }
    }
}

data class PlacedModule(val instance: ModuleInstance, val module: BreuModule)

/** Every module of the app. Register new ones here. */
fun appModules(apps: AppsSource, icons: AppIconSource): ModuleRegistry {
    val search = AppSearch()
    return ModuleRegistry(
        listOf(
            AppSearchModule(apps, icons, search),
            AppListModule(apps, icons, search)
        )
    )
}
