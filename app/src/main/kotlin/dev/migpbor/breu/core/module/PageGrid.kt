package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable

/** A page is exactly one screen, divided into this many rows of the same height. */
const val PAGE_ROWS = 10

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

/** A module with the size it is drawn at. */
data class GridCell(val placed: PlacedModule, val size: ModuleSize) {
    val id: String
        get() = placed.instance.id

    internal val minimumRows: Int
        get() = placed.module.sizes.minimum.rows
}

/** The modules that this version knows on [page], each with its own size or the default one. */
fun ModuleRegistry.cells(page: Page): List<GridCell> {
    val cells = resolve(page).map { placed ->
        val (instance, module) = placed
        GridCell(placed, module.sizes.closestTo(instance.size ?: module.firstSize(instance.settings)))
    }
    val free = PAGE_ROWS - cells.lines().sumOf { it.rows }
    val filling = cells.lastOrNull { it.placed.module.sizes.fillsPage && it.placed.instance.size == null }
    if (free <= 0 || filling == null) return cells
    return cells.map { if (it === filling) it.withRows(it.size.rows + free) else it }
}

/** From top to bottom. A line has one module, or two of half width. */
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
        val needed = line.maxOf { it.minimumRows }.coerceAtMost(rows)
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
    while (lines.sumOf { it.rows } > rows) {
        val tallest = lines.indices
            // Alone on a screen with fewer rows than its minimum, a module takes the whole screen.
            .filter { i -> lines[i].rows > lines[i].maxOf { it.minimumRows } || lines.size == 1 }
            .maxByOrNull { lines[it].rows } ?: break
        val height = lines[tallest].rows - 1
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
    val ids = pages.map { it.id }.toMutableList()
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
    val places = screens.flatMapIndexed { screen, cells -> cells.map { it.id to (screen to it) } }.toMap()
    val result = List(maxOf(screens.size, 1)) { mutableListOf<ModuleInstance>() }
    var screen = 0
    modules.forEach { instance ->
        // An unknown module stays with the one before it.
        val place = places[instance.id]
        if (place != null) screen = place.first
        result[screen] += place?.second?.sized(instance) ?: instance
    }
    return result
}

private fun GridCell.sized(instance: ModuleInstance): ModuleInstance {
    val automatic = instance.size == null && placed.module.sizes.fillsPage
    return if (automatic) instance else instance.copy(size = size)
}
