package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable

/** A change that gives a module a place or a size, for which its page may have no room. */
@Serializable
sealed interface Placement {
    /** Whether it is about a whole stack, and not about one module that comes into it or leaves it. */
    val takesWholePlace: Boolean
        get() = true

    /** @param onto a module whose place the new one shares; null for a place of its own. */
    @Serializable
    data class Add(val moduleId: String, val pageId: String, val onto: String? = null) : Placement {
        override val takesWholePlace
            get() = false
    }

    @Serializable
    data class Move(val instanceId: String, val pageId: String) : Placement

    /** @param order as in [reordering]. */
    @Serializable
    data class Reorder(val instanceId: String, val pageId: String, val order: List<String>) : Placement

    @Serializable
    data class Resize(val instanceId: String, val size: ModuleSize) : Placement

    /**
     * New [settings] of a module.
     *
     * @param rows the height that they need, or null when the height stays as it is.
     * @param freesHeight whether the height follows the settings again, after the user had set it by hand.
     */
    @Serializable
    data class Configure(
        val instanceId: String,
        val settings: ModuleSettings,
        val rows: Int?,
        val freesHeight: Boolean = false
    ) : Placement

    /** Puts a module that is already in the layout in the place of [onto]. */
    @Serializable
    data class Stack(val instanceId: String, val onto: String) : Placement {
        override val takesWholePlace
            get() = false
    }

    /** Takes a module out of its stack. */
    @Serializable
    data class Unstack(val instanceId: String) : Placement {
        override val takesWholePlace
            get() = false
    }
}

/** This layout after [placement], also when the page then has more rows than fit. */
fun Layout.placing(placement: Placement, registry: ModuleRegistry): Layout = when (placement) {
    is Placement.Add -> if (placement.onto == null) {
        addingWithSize(placement, registry)
    } else {
        adding(placement.pageId, placement.moduleId)
            .stacking(subjectOf(placement), placement.onto, sizeOf(placement.onto, registry))
    }

    is Placement.Move -> moving(placement.instanceId, placement.pageId)

    is Placement.Reorder -> reordering(placement.pageId, placement.order)

    is Placement.Resize -> {
        val before = sizeOf(placement.instanceId, registry)?.rows
        val resized = resizing(placement.instanceId, placement.size)
        if (placement.size.rows == before) resized else resized.keepingHeight(placement.instanceId)
    }

    is Placement.Configure -> {
        val size = sizeOf(placement.instanceId, registry)
        val configured = configuring(placement.instanceId) { placement.settings }
            .let { if (placement.freesHeight) it.keepingHeight(placement.instanceId, chosen = false) else it }
        if (placement.rows == null || size == null) {
            configured
        } else {
            configured.resizing(placement.instanceId, size.copy(rows = placement.rows))
        }
    }

    is Placement.Stack -> stacking(placement.instanceId, placement.onto, sizeOf(placement.onto, registry))

    is Placement.Unstack -> unstackingWithSize(placement.instanceId, registry)
}

/**
 * What [change] does to the settings of a module, with the height that they then need. The height stays when the user
 * set it by hand, and in a stack, where it belongs to every module.
 *
 * @param rowsFor the rows that the settings after a change need, or null when they need the same height as before.
 */
fun Layout.configuration(
    instanceId: String,
    rowsFor: (before: ModuleSettings, after: ModuleSettings) -> Int?,
    change: (ModuleSettings) -> ModuleSettings
): Placement.Configure? {
    val instance = instances.find { it.id == instanceId } ?: return null
    val settings = change(instance.settings)
    val keepsHeight = instance.heightChosen || instance.stack != null
    return Placement.Configure(
        instanceId,
        settings,
        rows = if (keepsHeight) null else rowsFor(instance.settings, settings)
    )
}

/**
 * Gives a module the height that its settings need, which then follows them again. Null when the height is not one that
 * the user set by hand, or belongs to a stack.
 *
 * @param rowsFor the rows that some settings need, or null when the height does not follow them.
 */
fun Layout.adjustingHeight(instanceId: String, rowsFor: (ModuleSettings) -> Int?): Placement.Configure? {
    val instance = instances.find { it.id == instanceId }?.takeIf { it.heightChosen && it.stack == null } ?: return null
    return Placement.Configure(
        instanceId,
        instance.settings,
        rows = rowsFor(instance.settings) ?: return null,
        freesHeight = true
    )
}

/** A new module starts with its default size, or lower when that is all the room there is, down to its minimum. */
private fun Layout.addingWithSize(placement: Placement.Add, registry: ModuleRegistry): Layout {
    val added = adding(placement.pageId, placement.moduleId)
    val id = subjectOf(placement)
    val sizes = registry.find(placement.moduleId)?.sizes
    if (sizes == null || sizes.fillsPage) return added
    return added.resizingToFit(id, sizes.default, sizes.minimum.rows, registry)
}

/** A module that leaves a stack keeps its size, or gets lower like a new one. */
private fun Layout.unstackingWithSize(instanceId: String, registry: ModuleRegistry): Layout {
    val size = sizeOf(instanceId, registry)
    val apart = unstacking(instanceId)
    val sizes = apart.instances.find { it.id == instanceId }?.let { registry.find(it.moduleId) }?.sizes
    if (size == null || sizes == null) return apart
    return apart.resizingToFit(instanceId, size, sizes.minimum.rows, registry)
}

/** Gives the module [size], or as many rows as there is room for, down to [minimum]. */
private fun Layout.resizingToFit(id: String, size: ModuleSize, minimum: Int, registry: ModuleRegistry): Layout {
    val page = pageOf(id) ?: return this
    val rows = (size.rows downTo minimum).find { registry.rowsMissing(page.resizing(id, size.copy(rows = it))) == 0 }
    return resizing(id, size.copy(rows = rows ?: minimum))
}

/** The size that the place of the module is drawn at. */
private fun Layout.sizeOf(instanceId: String, registry: ModuleRegistry): ModuleSize? =
    pageOf(instanceId)?.let(registry::cells)?.find { instanceId in it }?.size

/** The id that the module of [placement] has after it. */
fun Layout.subjectOf(placement: Placement): String = when (placement) {
    is Placement.Add -> newInstanceId(placement.moduleId)
    is Placement.Move -> placement.instanceId
    is Placement.Reorder -> placement.instanceId
    is Placement.Resize -> placement.instanceId
    is Placement.Configure -> placement.instanceId
    is Placement.Stack -> placement.instanceId
    is Placement.Unstack -> placement.instanceId
}

fun Layout.pageOf(instanceId: String): Page? = pages.find { page -> page.modules.any { it.id == instanceId } }

/** Whether [placement] would leave its page with more rows than fit, or with even more than it already has. */
fun Layout.lacksRoomFor(placement: Placement, registry: ModuleRegistry): Boolean {
    val page = placing(placement, registry).pageOf(subjectOf(placement)) ?: return false
    val before = pages.find { it.id == page.id }?.let(registry::rowsMissing) ?: 0
    return registry.rowsMissing(page) > before
}

/** Whether no module that the user can add has room on this page, not even at its smallest size. */
fun Layout.isFull(pageId: String, registry: ModuleRegistry): Boolean =
    registry.addable.all { lacksRoomFor(Placement.Add(it.id, pageId), registry) }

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
    return cells(page).lines().filter { line -> line.none { subject in it } }.mapNotNull { line ->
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

/** Puts the module of [placement] alone, or its whole stack, on a new page right after the page that has no room. */
fun Layout.placingOnNewPage(placement: Placement, registry: ModuleRegistry): Layout {
    val subject = subjectOf(placement)
    val after = placing(placement, registry)
    val index = after.pages.indexOfFirst { page -> page.modules.any { it.id == subject } }
    if (index < 0) return this
    val place = after.pages[index].modules.placeOf(subject)
    val moved = if (placement.takesWholePlace) {
        place
    } else {
        // Alone on its page, a new module has room for its default size, and another one for the size it had.
        val before = instances.find { it.id == subject }
        place.filter { it.id == subject }.map {
            it.alone().copy(size = before?.size, heightChosen = before?.heightChosen == true)
        }
    }
    val page = Page(id = freeId("page", taken = keptPageIds), modules = moved)
    val others = removing(moved).pages
    return copy(pages = others.take(index + 1) + page + others.drop(index + 1))
}
