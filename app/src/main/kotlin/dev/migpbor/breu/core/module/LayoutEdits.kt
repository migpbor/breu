package dev.migpbor.breu.core.module

/** False for the last module that reaches the apps. */
fun Layout.canRemove(instanceId: String): Boolean = without(instanceId).hasAppAccess

/** Changes nothing when the module is the last one that reaches the apps. */
fun Layout.removing(instanceId: String): Layout = if (canRemove(instanceId)) without(instanceId) else this

/** Puts a new module, with its default settings, at the end of the page. */
fun Layout.adding(pageId: String, moduleId: String): Layout {
    val instance = ModuleInstance(id = freeId(moduleId, taken = instances.map { it.id }), moduleId = moduleId)
    return changingPages { if (it.id == pageId) it.copy(modules = it.modules + instance) else it }
}

/**
 * Puts the modules in [instanceIds] in that order. The others on the page, such as the ones this version does not know,
 * stay where they are.
 */
fun Layout.reordering(pageId: String, instanceIds: List<String>): Layout = changingPages { page ->
    if (page.id != pageId) return@changingPages page
    val moving = page.modules.filter { it.id in instanceIds }.sortedBy { instanceIds.indexOf(it.id) }.iterator()
    page.copy(modules = page.modules.map { if (it.id in instanceIds) moving.next() else it })
}

fun Layout.configuring(instanceId: String, change: (ModuleSettings) -> ModuleSettings): Layout = changingPages { page ->
    page.copy(modules = page.modules.map { if (it.id == instanceId) it.copy(settings = change(it.settings)) else it })
}

/** Puts an empty page, with a translated label, at the end. */
fun Layout.addingPage(): Layout = copy(pages = pages + Page(id = freeId("page", taken = pages.map { it.id })))

/** A blank [name] brings the translated label back. */
fun Layout.renaming(pageId: String, name: String): Layout =
    changingPages { if (it.id == pageId) it.copy(name = name.trim().ifEmpty { null }) else it }

private fun Layout.without(instanceId: String): Layout =
    changingPages { page -> page.copy(modules = page.modules.filter { it.id != instanceId }) }

private fun Layout.changingPages(change: (Page) -> Page): Layout = copy(pages = pages.map(change))
