package dev.migpbor.breu.core.module

/** Saves what the user changes in the layout, and lets each module that was removed or changed clean up after itself. */
class LayoutEditor(private val store: LayoutStore, private val registry: ModuleRegistry) {
    /**
     * Returns the modules that [change] added, or null when it could not be saved. A module that only moved to another
     * page was neither added nor removed.
     */
    suspend fun update(change: (Layout) -> Layout): List<PlacedModule>? {
        var added = emptyList<ModuleInstance>()
        var removed = emptyList<ModuleInstance>()
        var reconfigured = emptyList<Pair<ModuleInstance, ModuleInstance>>()
        val saved = store.update { before ->
            change(before).also { after ->
                added = after.instances.notIn(before)
                removed = before.instances.notIn(after)
                val old = before.instances.associateBy { it.id }
                reconfigured = after.instances.mapNotNull { new -> old[new.id]?.let { it to new } }
                    .filter { (old, new) -> old.settings != new.settings }
            }
        }
        if (!saved) return null
        removed.forEach { registry.find(it.moduleId)?.onRemoved(it.settings) }
        reconfigured.forEach { (old, new) -> registry.find(new.moduleId)?.onReconfigured(old.settings, new.settings) }
        return added.mapNotNull(registry::place)
    }

    /** Frees what modules still hold because Android stopped the app before a cleanup or in the middle of a setup. */
    suspend fun freeLeftovers() {
        // Without the saved layout, everything would look unused.
        val saved = store.saved() ?: return
        registry.modules.forEach { module ->
            module.freeLeftovers(inUse = saved.instances.filter { it.moduleId == module.id }.map { it.settings })
        }
    }
}

private fun List<ModuleInstance>.notIn(layout: Layout): List<ModuleInstance> {
    val ids = layout.instances.map { it.id }.toSet()
    return filter { it.id !in ids }
}
