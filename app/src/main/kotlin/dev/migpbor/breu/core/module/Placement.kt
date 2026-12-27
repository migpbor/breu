package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable

/** A change that gives a module a place or a size, for which its page may have no room. */
@Serializable
sealed interface Placement {
    @Serializable
    data class Add(val moduleId: String, val pageId: String) : Placement

    @Serializable
    data class Move(val instanceId: String, val pageId: String) : Placement

    /** @param order as in [reordering]. */
    @Serializable
    data class Reorder(val instanceId: String, val pageId: String, val order: List<String>) : Placement

    @Serializable
    data class Resize(val instanceId: String, val size: ModuleSize) : Placement
}

/** This layout after [placement], also when the page then has more rows than fit. */
fun Layout.placing(placement: Placement, registry: ModuleRegistry): Layout = when (placement) {
    is Placement.Add -> addingWithSize(placement, registry)
    is Placement.Move -> moving(placement.instanceId, placement.pageId)
    is Placement.Reorder -> reordering(placement.pageId, placement.order)
    is Placement.Resize -> resizing(placement.instanceId, placement.size)
}

/** A new module starts with its default size, or lower when that is all the room there is, down to its minimum. */
private fun Layout.addingWithSize(placement: Placement.Add, registry: ModuleRegistry): Layout {
    val added = adding(placement.pageId, placement.moduleId)
    val id = subjectOf(placement)
    val sizes = registry.find(placement.moduleId)?.sizes
    val page = added.pageOf(id)
    if (sizes == null || sizes.fillsPage || page == null) return added
    val rows = (sizes.default.rows downTo sizes.minimum.rows)
        .find { registry.rowsMissing(page.resizing(id, sizes.default.copy(rows = it))) == 0 }
    return added.resizing(id, sizes.default.copy(rows = rows ?: sizes.minimum.rows))
}

/** The id that the module of [placement] has after it. */
fun Layout.subjectOf(placement: Placement): String = when (placement) {
    is Placement.Add -> newInstanceId(placement.moduleId)
    is Placement.Move -> placement.instanceId
    is Placement.Reorder -> placement.instanceId
    is Placement.Resize -> placement.instanceId
}

fun Layout.pageOf(instanceId: String): Page? = pages.find { page -> page.modules.any { it.id == instanceId } }

/** Whether [placement] would leave its page with more rows than fit, or with even more than it already has. */
fun Layout.lacksRoomFor(placement: Placement, registry: ModuleRegistry): Boolean {
    val page = placing(placement, registry).pageOf(subjectOf(placement)) ?: return false
    val before = pages.find { it.id == page.id }?.let(registry::rowsMissing) ?: 0
    return registry.rowsMissing(page) > before
}

/** How many rows the modules on [page] take beyond the ones it has. */
fun ModuleRegistry.rowsMissing(page: Page): Int = (cells(page).lines().sumOf { it.rows } - PAGE_ROWS).coerceAtLeast(0)

/** The modules of one line, which can become [rows] tall. Two of half width shrink together, or it would free nothing. */
data class Shrink(val cells: List<GridCell>, val rows: Int)

/**
 * What can become smaller on [page] to free the rows that are missing, without the line of [subject]. Each one frees
 * all of them, or as many as it can.
 */
fun ModuleRegistry.shrinks(page: Page, subject: String, minimumRows: (GridCell) -> Int): List<Shrink> {
    val missing = rowsMissing(page)
    return cells(page).lines().filter { line -> line.none { it.id == subject } }.mapNotNull { line ->
        val rows = maxOf(line.rows - missing, line.maxOf(minimumRows))
        if (rows < line.rows) Shrink(line, rows) else null
    }
}

/** Makes each module in [rows] at most that tall. */
fun Layout.shrinking(rows: Map<String, Int>, registry: ModuleRegistry): Layout =
    pages.flatMap(registry::cells).fold(this) { layout, cell ->
        val limit = rows[cell.id]
        if (limit == null || limit >= cell.size.rows) layout else layout.resizing(cell.id, cell.size.copy(rows = limit))
    }

/** Puts the module of [placement] alone on a new page, right after the page that has no room for it. */
fun Layout.placingOnNewPage(placement: Placement, registry: ModuleRegistry): Layout {
    val after = placing(placement, registry)
    val subject = subjectOf(placement)
    val placed = after.instances.find { it.id == subject } ?: return this
    // Alone on its page, a new module has room for its default size.
    val instance = if (placement is Placement.Add) placed.copy(size = null) else placed
    val index = after.pages.indexOfFirst { placed in it.modules }
    val page = Page(id = freeId("page", taken = pages.map { it.id }), modules = listOf(instance))
    val others = removing(subject).pages
    return copy(pages = others.take(index + 1) + page + others.drop(index + 1))
}
