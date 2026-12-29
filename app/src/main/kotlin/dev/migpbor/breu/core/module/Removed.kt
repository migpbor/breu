package dev.migpbor.breu.core.module

import dev.migpbor.breu.data.puttingBack
import kotlinx.serialization.Serializable

/**
 * The last module or page that the user removed, with what it takes to put it back. Its modules count as still in the
 * layout until [Layout.endingRemoval], so they keep what they hold of the system, such as a widget.
 */
@Serializable
data class Removed(
    /** Tells this removal from every other one, also from one of the same module after an undo. */
    val key: String,
    /** The page that was deleted, or the page of the module from before it left. */
    val page: Page,
    /** The module that left, or null when the whole page did. */
    val instanceId: String? = null,
    /** The ids of all pages from before, in order. Empty for a module. */
    val pageOrder: List<String> = emptyList(),
    /** Whether Home opened the page because the user chose it. */
    val wasStart: Boolean = false
) {
    internal val instances: List<ModuleInstance>
        get() = if (instanceId == null) page.modules else page.modules.filter { it.id == instanceId }
}

/** Removes the module and keeps it, in place of an older one, for [undoingRemoval]. Changes nothing when it is gone. */
fun Layout.removingModule(instanceId: String, key: String): Layout {
    val page = pageOf(instanceId) ?: return this
    return removing(instanceId).copy(removed = Removed(key, page, instanceId))
}

/** As [removingModule], for a page with its modules. Changes nothing for the only page. */
fun Layout.removingPage(pageId: String, key: String): Layout {
    val page = pages.find { it.id == pageId }
    if (page == null || !canDelete(pageId)) return this
    val removed = Removed(key, page, pageOrder = pages.map { it.id }, wasStart = start == pageId)
    return deletingPage(pageId).copy(removed = removed)
}

/** Nobody can undo the removal with this [key] any more. Changes nothing when another one took its place. */
fun Layout.endingRemoval(key: String): Layout = if (removed?.key == key) copy(removed = null) else this

/**
 * Puts back what the removal with this [key] took, in the same place and with the same size and settings. What changed
 * since then stays. Changes nothing when that removal has ended.
 */
fun Layout.undoingRemoval(key: String, registry: ModuleRegistry): Layout {
    val removed = removed?.takeIf { it.key == key } ?: return this
    val back = if (removed.instanceId == null) {
        copy(
            pages = pages.puttingBack(removed.page, removed.pageOrder) { it.id },
            start = if (removed.wasStart && start == null) removed.page.id else start
        )
    } else {
        puttingBackModule(removed.page, removed.instances.single(), registry)
    }
    return back.copy(removed = null)
}

/** @param before the page of [instance] from before it left. */
private fun Layout.puttingBackModule(before: Page, instance: ModuleInstance, registry: ModuleRegistry): Layout {
    val index = pages.indexOfFirst { it.id == before.id }
    val page = pages.getOrNull(index) ?: return this
    val back = page.with(instance, before)
    // Something else took its room meanwhile.
    if (registry.rowsMissing(back) > registry.rowsMissing(page)) {
        val own = Page(id = freeId("page", taken = keptPageIds), modules = listOf(instance.alone()))
        return copy(pages = pages.take(index + 1) + own + pages.drop(index + 1))
    }
    return copy(pages = pages.map { if (it.id == back.id) back else it })
}

/** In its stack again when any module of it is still here, or else in a place of its own. */
private fun Page.with(instance: ModuleInstance, before: Page): Page {
    val shared = before.modules.placeOf(instance.id)
    val place = shared.filter { it.id != instance.id }
        .firstNotNullOfOrNull { other -> modules.placeOf(other.id).ifEmpty { null } }
        ?.takeIf { it.size < STACK_MODULES }
        .orEmpty()
    val order = before.modules.map { it.id }
    if (place.isEmpty()) return copy(modules = modules.puttingBack(instance.alone(), order) { it.id })
    val stack = place.first().stack ?: instance.stack
    // A module that was left alone does not say any more that it was the visible one.
    val shown = instance.takeIf { it.shown } ?: place.find { it.shown } ?: shared.find { it.shown }
    fun ModuleInstance.stacked() = copy(stack = stack, shown = id == shown?.id)
    val back = instance.copy(size = place.first().size, heightChosen = place.first().heightChosen)
    val others = modules.map { if (it in place) it.stacked() else it }
    return copy(modules = others.puttingBack(back.stacked(), order) { it.id }).withWholeStacks()
}
