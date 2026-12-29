package dev.migpbor.breu.core.module

/** The most modules that one stack holds, also counting the ones that this version does not know. */
const val STACK_MODULES = 3

/** The places of a page, in order: a module alone, or the modules of one stack where its first one is. */
internal fun List<ModuleInstance>.places(): List<List<ModuleInstance>> =
    withIndex().groupBy({ (index, instance) -> instance.stack ?: index }, { it.value }).values.toList()

/** The modules that share the place of [instanceId], with it. Empty when it is not here. */
internal fun List<ModuleInstance>.placeOf(instanceId: String): List<ModuleInstance> =
    places().find { place -> place.any { it.id == instanceId } }.orEmpty()

/**
 * Puts the module [instanceId] last in the place of [onto], which has [size], and shows it. Changes nothing when either
 * of them is gone, when they already share a place or when the stack is full.
 */
internal fun Layout.stacking(instanceId: String, onto: String, size: ModuleSize?): Layout {
    val instance = instances.find { it.id == instanceId } ?: return this
    val place = pageOf(onto)?.modules?.placeOf(onto).orEmpty()
    if (instance in place || place.size !in 1 until STACK_MODULES) return this
    val stack = place.first().stack ?: freeId("stack", taken = keptInstances.mapNotNull { it.stack })
    val heightChosen = place.first().heightChosen
    val stacked = (place + instance).map {
        it.copy(stack = stack, size = size, shown = it.id == instanceId, heightChosen = heightChosen)
    }
    return removing(instanceId).changingPlace(onto) { stacked }
}

/** Takes the module out of its stack, to a place of its own right after it and of the same size. */
internal fun Layout.unstacking(instanceId: String): Layout = changingPlace(instanceId) { place ->
    val (taken, others) = place.partition { it.id == instanceId }
    others + taken.map { it.alone() }
}

/** Puts the modules of one stack in the order of [instanceIds]. */
fun Layout.reorderingStack(instanceIds: List<String>): Layout =
    changingPlace(instanceIds.first()) { place -> place.inOrder(instanceIds) { it.id } }

/** Makes the module the visible one of its stack. */
fun Layout.showing(instanceId: String): Layout = changingPlace(instanceId) { place ->
    place.map { it.copy(shown = it.stack != null && it.id == instanceId) }
}

internal fun ModuleInstance.alone() = copy(stack = null, shown = false)

/**
 * This page with every stack in one piece, of two to [STACK_MODULES] modules and with one visible at most. The modules
 * beyond that stay, each in a place of its own.
 */
internal fun Page.withWholeStacks(): Page = copy(
    modules = modules.places().flatMap { place ->
        if (place.size == 1) {
            listOf(place.single().alone())
        } else {
            val stacked = place.take(STACK_MODULES)
            val shown = stacked.find { it.shown }
            stacked.map { it.copy(shown = it === shown) } + place.drop(STACK_MODULES).map { it.alone() }
        }
    }
)

private fun Layout.changingPlace(instanceId: String, change: (List<ModuleInstance>) -> List<ModuleInstance>): Layout =
    changingPages { page ->
        val changed = page.modules.places().flatMap { place ->
            if (place.any { it.id == instanceId }) change(place) else place
        }
        page.copy(modules = changed)
    }
