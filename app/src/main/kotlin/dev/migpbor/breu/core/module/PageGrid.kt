package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable

/** How many rows make a line that can be touched. The smallest size of a module is in whole lines. */
const val LINE_ROWS = 3

/** A page is exactly one screen, divided into this many rows of the same height. */
const val PAGE_ROWS = 10 * LINE_ROWS

@Serializable
enum class ModuleWidth { Full, Half }

/** The place a module takes on its page. Two modules of half width in a row share a line, as tall as the tallest. */
@Serializable
data class ModuleSize(val rows: Int, val width: ModuleWidth = ModuleWidth.Full)

/**
 * The sizes that a type of module works at.
 *
 * @param minimum still shows readable content. Its width is half only when the module also works at half width.
 * @param fillsPage while an instance has no size, it takes every row that the others on its page leave free.
 */
data class ModuleSizes(val minimum: ModuleSize, val default: ModuleSize, val fillsPage: Boolean = false) {
    init {
        require(minimum.rows in 1..PAGE_ROWS && default.rows in minimum.rows..PAGE_ROWS) { "Not a valid size" }
        require(minimum.width == ModuleWidth.Half || default.width == ModuleWidth.Full) { "It does not work at half" }
    }

    /** The closest size that the module works at. */
    fun closestTo(size: ModuleSize) = ModuleSize(
        rows = size.rows.coerceIn(minimum.rows, PAGE_ROWS),
        width = if (minimum.width == ModuleWidth.Full) ModuleWidth.Full else size.width
    )
}

/** The sizes that all of these work at, as one stack: the largest minimum. */
private fun List<ModuleSizes>.together(): ModuleSizes = singleOrNull() ?: ModuleSizes(
    minimum = ModuleSize(
        rows = maxOf { it.minimum.rows },
        width = if (all { it.minimum.width == ModuleWidth.Half }) ModuleWidth.Half else ModuleWidth.Full
    ),
    default = ModuleSize(maxOf { it.default.rows })
)

/** A place on a page with the size it is drawn at. It has one module, or the ones of a stack in their order. */
data class GridCell(val modules: List<PlacedModule>, val size: ModuleSize) {
    /** The id of its first module. */
    val id: String
        get() = modules.first().instance.id

    val isStack: Boolean
        get() = modules.size > 1

    /** The only one to draw. The others of a stack do nothing. */
    val shown: PlacedModule
        get() = modules.find { it.instance.shown } ?: modules.first()

    /** What its modules work at together. */
    internal val sizes: ModuleSizes
        get() = modules.map { it.module.sizes }.together()

    internal val minimumRows: Int
        get() = modules.maxOf { it.module.minimumRows(it.instance.settings) }

    /** Whether it takes the rows that the others leave free. Never a stack. */
    internal val isAutomatic: Boolean
        get() = sizes.fillsPage && modules.all { it.instance.size == null }

    operator fun contains(instanceId: String): Boolean = modules.any { it.instance.id == instanceId }
}

/** The places of the modules that this version knows on [page], each with its own size or the default one. */
fun ModuleRegistry.cells(page: Page): List<GridCell> {
    val cells = cellsBeforeFilling(page)
    val free = PAGE_ROWS - cells.lines().sumOf { it.rows }
    val filling = cells.lastOrNull { it.isAutomatic }
    if (free <= 0 || filling == null) return cells
    return cells.map { if (it === filling) it.withRows(it.size.rows + free) else it }
}

/** A module that fills its page has here only the rows that it needs. */
private fun ModuleRegistry.cellsBeforeFilling(page: Page): List<GridCell> =
    page.modules.places().map { it.mapNotNull(::place) }.filter { it.isNotEmpty() }.map { modules ->
        val (instance, module) = modules.first()
        val size = modules.firstNotNullOfOrNull { it.instance.size } ?: module.firstSize(instance.settings)
        GridCell(modules, modules.map { it.module.sizes }.together().closestTo(size))
    }

/** How many rows of [page] a new module can take, also the ones that a module filling the page has only until then. */
fun ModuleRegistry.freeRows(page: Page): Int =
    (PAGE_ROWS - cellsBeforeFilling(page).lines().sumOf { it.rows }).coerceAtLeast(0)

/** From top to bottom. A line has one place, or two of half width. */
internal fun List<GridCell>.lines(): List<List<GridCell>> = fold(emptyList()) { lines, cell ->
    val last = lines.lastOrNull()?.singleOrNull()
    if (last?.size?.width == ModuleWidth.Half && cell.size.width == ModuleWidth.Half) {
        lines.dropLast(1) + listOf(listOf(last, cell))
    } else {
        lines + listOf(listOf(cell))
    }
}

internal val List<GridCell>.rows: Int
    get() = maxOf { it.size.rows }

/**
 * Divides these modules, in order, into screens of [rows] rows. Modules first shrink, the tallest one first and never
 * below their minimum, and only those that still do not fit go to the next screen.
 */
internal fun List<GridCell>.fit(rows: Int): List<List<GridCell>> {
    val screens = mutableListOf<MutableList<List<GridCell>>>()
    var free = 0
    for (line in lines()) {
        val needed = line.maxOf { minOf(it.minimumRows, it.size.rows) }.coerceAtMost(rows)
        if (screens.isEmpty() || needed > free) {
            screens += mutableListOf<List<GridCell>>()
            free = rows
        }
        screens.last() += line
        free -= needed
    }
    return screens.map { it.shrunkTo(rows).flatten() }
}

private fun List<List<GridCell>>.shrunkTo(rows: Int): List<List<GridCell>> {
    val lines = toMutableList()
    // Whole lines stay whole, so that modules as tall as each other do not end up a little different.
    val step = if (rows % LINE_ROWS == 0 && all { it.rows % LINE_ROWS == 0 }) LINE_ROWS else 1
    while (lines.sumOf { it.rows } > rows) {
        val tallest = lines.indices
            // Alone on a screen with fewer rows than its minimum, a module takes the whole screen.
            .filter { i -> lines[i].rows > lines[i].maxOf { it.minimumRows } || lines.size == 1 }
            .maxByOrNull { lines[it].rows } ?: break
        val height = lines[tallest].rows - step
        lines[tallest] = lines[tallest].map { it.withRows(minOf(it.size.rows, height)) }
    }
    return lines
}

internal fun GridCell.atFullWidth() = copy(size = size.copy(width = ModuleWidth.Full))

private fun GridCell.withRows(rows: Int) = copy(size = size.copy(rows = rows))

/**
 * This layout with a size in every module that [registry] knows, and no page with more rows than it has. Modules that
 * do not fit move, in order, to a new page right after theirs. Always the same for the same layout, and nothing changes
 * when everything already fits. A module that fills its page and one that this version does not know stay without a size.
 */
fun Layout.fitted(registry: ModuleRegistry): Layout {
    val ids = keptPageIds.toMutableList()
    val fitted = pages.flatMap { page ->
        page.fitted(registry).mapIndexed { index, modules ->
            if (index == 0) {
                page.copy(modules = modules)
            } else {
                Page(id = freeId("page", taken = ids).also(ids::add), modules = modules)
            }
        }
    }
    return copy(pages = fitted)
}

private fun Page.fitted(registry: ModuleRegistry): List<List<ModuleInstance>> {
    val screens = registry.cells(this).fit(PAGE_ROWS)
    val cells = screens.flatMapIndexed { screen, cells ->
        cells.flatMap { cell -> cell.modules.map { it.instance.id to (screen to cell) } }
    }.toMap()
    val result = List(maxOf(screens.size, 1)) { mutableListOf<ModuleInstance>() }
    var screen = 0
    modules.places().forEach { place ->
        // An unknown module stays with its stack, or else with the one before it.
        val found = place.firstNotNullOfOrNull { cells[it.id] }
        if (found != null) screen = found.first
        result[screen] += place.map { found?.second?.sized(it) ?: it }
    }
    return result
}

private fun GridCell.sized(instance: ModuleInstance): ModuleInstance =
    if (isAutomatic) instance else instance.copy(size = size)
