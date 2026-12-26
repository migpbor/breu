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
    if (page.id == pageId) page.copy(modules = page.modules.inOrder(instanceIds) { it.id }) else page
}

fun Layout.configuring(instanceId: String, change: (ModuleSettings) -> ModuleSettings): Layout = changingPages { page ->
    page.copy(modules = page.modules.map { if (it.id == instanceId) it.copy(settings = change(it.settings)) else it })
}

/**
 * Takes the module, with its id and settings, to the end of the page. Changes nothing when the module is already there,
 * or when either of them is gone.
 */
fun Layout.moving(instanceId: String, pageId: String): Layout {
    val instance = instances.find { it.id == instanceId }
    val target = pages.find { it.id == pageId }
    if (instance == null || target == null || instance in target.modules) return this
    return without(instanceId).changingPages { if (it.id == pageId) it.copy(modules = it.modules + instance) else it }
}

/** Puts an empty page, with a translated label, at the end. */
fun Layout.addingPage(): Layout = copy(pages = pages + Page(id = freeId("page", taken = pages.map { it.id })))

/** A blank [name] brings the translated label back. */
fun Layout.renaming(pageId: String, name: String): Layout =
    changingPages { if (it.id == pageId) it.copy(name = name.trim().ifEmpty { null }) else it }

/** Puts the pages in [pageIds] in that order. Any other page stays where it is. */
fun Layout.reorderingPages(pageIds: List<String>): Layout = copy(pages = pages.inOrder(pageIds) { it.id })

/** Why a page cannot be deleted. */
enum class PageLock { LastPage, LastAppAccess }

/** Null when the page can be deleted. */
fun Layout.lockOf(pageId: String): PageLock? {
    val rest = withoutPage(pageId)
    return when {
        rest.pages.isEmpty() -> PageLock.LastPage
        !rest.hasAppAccess -> PageLock.LastAppAccess
        else -> null
    }
}

/** Deletes the page and its modules. Changes nothing when [lockOf] gives a reason to keep it. */
fun Layout.deletingPage(pageId: String): Layout = if (lockOf(pageId) == null) withoutPage(pageId) else this

private fun Layout.withoutPage(pageId: String): Layout = copy(pages = pages.filter { it.id != pageId })

private fun <T> List<T>.inOrder(ids: List<String>, id: (T) -> String): List<T> {
    val moving = filter { id(it) in ids }.sortedBy { ids.indexOf(id(it)) }.iterator()
    return map { if (id(it) in ids) moving.next() else it }
}

private fun Layout.without(instanceId: String): Layout =
    changingPages { page -> page.copy(modules = page.modules.filter { it.id != instanceId }) }

private fun Layout.changingPages(change: (Page) -> Page): Layout = copy(pages = pages.map(change))
