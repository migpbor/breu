package dev.migpbor.breu.core.module

/** Puts a new module, with its default settings, at the end of the page. */
fun Layout.adding(pageId: String, moduleId: String): Layout {
    val instance = ModuleInstance(id = newInstanceId(moduleId), moduleId = moduleId)
    return changingPages { if (it.id == pageId) it.copy(modules = it.modules + instance) else it }
}

/** The id that the next module of this type gets. */
internal fun Layout.newInstanceId(moduleId: String): String = freeId(moduleId, taken = keptInstances.map { it.id })

/**
 * Puts the modules in [instanceIds] in that order, each with the rest of its stack. The others on the page, such as the
 * ones this version does not know, stay where they are.
 */
fun Layout.reordering(pageId: String, instanceIds: List<String>): Layout = changingPages { page ->
    if (page.id != pageId) return@changingPages page
    val places = page.modules.places().inOrder(instanceIds) { place -> place.find { it.id in instanceIds }?.id }
    page.copy(modules = places.flatten())
}

fun Layout.configuring(instanceId: String, change: (ModuleSettings) -> ModuleSettings): Layout = changingPages { page ->
    page.copy(modules = page.modules.map { if (it.id == instanceId) it.copy(settings = change(it.settings)) else it })
}

fun Layout.resizing(instanceId: String, size: ModuleSize): Layout = changingPages { it.resizing(instanceId, size) }

/** Changes the size of the place, also for the modules stacked with this one. */
fun Page.resizing(instanceId: String, size: ModuleSize): Page {
    val place = modules.placeOf(instanceId)
    return copy(modules = modules.map { if (it in place) it.copy(size = size) else it })
}

/** Remembers whether the user set the height of the place by hand, also for the modules stacked with this one. */
internal fun Layout.keepingHeight(instanceId: String, chosen: Boolean = true): Layout = changingPages { page ->
    val place = page.modules.placeOf(instanceId)
    page.copy(modules = page.modules.map { if (it in place) it.copy(heightChosen = chosen) else it })
}

/**
 * Takes the module, with its id, its settings and the rest of its stack, to the end of the page. Changes nothing when
 * the module is already there, or when either of them is gone.
 */
fun Layout.moving(instanceId: String, pageId: String): Layout {
    val instance = instances.find { it.id == instanceId }
    val target = pages.find { it.id == pageId }
    if (instance == null || target == null || instance in target.modules) return this
    val place = pageOf(instanceId)?.modules?.placeOf(instanceId).orEmpty()
    return removing(place).changingPages { if (it.id == pageId) it.copy(modules = it.modules + place) else it }
}

/** Puts an empty page, with a translated label, at the end. */
fun Layout.addingPage(): Layout = copy(pages = pages + Page(id = freeId("page", taken = keptPageIds)))

/** A blank [name] brings the translated label back. */
fun Layout.renaming(pageId: String, name: String): Layout =
    changingPages { if (it.id == pageId) it.copy(name = name.trim().ifEmpty { null }) else it }

/** Puts the pages in [pageIds] in that order. Any other page stays where it is. */
fun Layout.reorderingPages(pageIds: List<String>): Layout = copy(pages = pages.inOrder(pageIds) { it.id })

/** False for the only page. */
fun Layout.canDelete(pageId: String): Boolean = pages.any { it.id != pageId }

/** Deletes the page and its modules. Without the start page, the first one is. Changes nothing when it is the only page. */
fun Layout.deletingPage(pageId: String): Layout = if (canDelete(pageId)) {
    copy(pages = pages.filter { it.id != pageId }, start = start.takeIf { it != pageId })
} else {
    this
}

/** Makes this the page that Home opens, wherever it is moved to. Changes nothing when it is gone. */
fun Layout.startingAt(pageId: String): Layout = if (pages.any { it.id == pageId }) copy(start = pageId) else this

internal fun <T> List<T>.inOrder(ids: List<String>, id: (T) -> String?): List<T> {
    val moving = filter { id(it) in ids }.sortedBy { ids.indexOf(id(it)) }.iterator()
    return map { if (id(it) in ids) moving.next() else it }
}

fun Layout.removing(instanceId: String): Layout =
    changingPages { page -> page.copy(modules = page.modules.filter { it.id != instanceId }) }

internal fun Layout.removing(instances: List<ModuleInstance>): Layout =
    instances.fold(this) { layout, instance -> layout.removing(instance.id) }

internal fun Layout.changingPages(change: (Page) -> Page): Layout = copy(pages = pages.map(change))
