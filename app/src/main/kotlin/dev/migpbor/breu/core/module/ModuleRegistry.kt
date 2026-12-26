package dev.migpbor.breu.core.module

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
val AppModules = ModuleRegistry(emptyList())
