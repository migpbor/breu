package dev.migpbor.breu.core.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.lines
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.theme.ArrangedModule
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ModuleState
import dev.migpbor.breu.ui.theme.Spaces
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.closedSlatHeight
import dev.migpbor.breu.ui.theme.closesModules
import dev.migpbor.breu.ui.theme.gapBetweenModules
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.openModules
import dev.migpbor.breu.ui.theme.openSlatSpace
import dev.migpbor.breu.ui.theme.withLines
import kotlin.math.ceil

// Loose spacing needs room that a full page does not have. Here the page finds out how much of it fits without losing
// anything that it shows with the spacing of the theme, before it draws any module.

/** Which modules of a page are open, and its places from the top down: [slats] in a theme that has them, or [lines]. */
internal class PageArrangement(val open: Set<String>, val lines: List<GridLine>, val slats: List<SlatPlace>)

/**
 * @param shownIn the visible module of a place.
 * @param opened the id of the place that the user opened, or null while the page is as it starts.
 */
@Composable
internal fun arrangementOf(
    cells: List<GridCell>,
    shownIn: (GridCell) -> PlacedModule,
    opened: String? = null
): PageArrangement {
    val open = openModules(
        cells.map {
            val (instance, module) = shownIn(it)
            ArrangedModule(instance.id, module.neverCloses, module.asksToStartOpen)
        },
        opened = cells.find { it.id == opened }?.let { shownIn(it).instance.id }
    )
    val closes = closesModules
    val slats = if (!modulesAreSlats) {
        emptyList()
    } else {
        cells.map {
            val shown = shownIn(it)
            val state = shown.stateIn(open)
            SlatPlace(
                id = it.id,
                rows = it.size.rows,
                state = state,
                grows = !it.isStack && it.shown.module.growsWhenOpen,
                isList = !it.isStack && state == ModuleState.NeverCloses
            )
        }
    }
    val density = LocalDensity.current
    val lines = cells.lines().map { line ->
        // The size of a stack is of all its modules, and a height that the user set by hand never changes.
        val alone = line.singleOrNull()?.takeIf { !closes && !it.isStack && !it.shown.instance.heightChosen }
        val full = alone?.shown?.module?.let { module ->
            key(alone.id) { module.fullForm() }?.let {
                // Rounded up, or the module would have no room for it.
                val size = with(density) { IntSize(ceil(it.width.toPx()).toInt(), ceil(it.height.toPx()).toInt()) }
                FullForm(size, rows = module.sizes.default.rows)
            }
        }
        val useful = alone?.shown?.let { (instance, module) ->
            key(alone.id) { module.usefulHeight(instance.settings) }
        }
        GridLine(
            rowsOf = line.map { it.id to it.size.rows },
            rows = line.rows,
            width = line.first().size.width,
            closed = line.none { shownIn(it).instance.id in open },
            // A theme that closes modules leaves the room at the bottom, and a stack is of all its modules.
            spreads = !closes && line.none { it.isStack },
            full = full,
            useful = useful
        )
    }
    return PageArrangement(open, lines, slats)
}

/** @param open the ids of the modules that show their full content. */
internal fun PlacedModule.stateIn(open: Set<String>): ModuleState = when {
    module.neverCloses -> ModuleState.NeverCloses
    instance.id in open -> ModuleState.Open
    else -> ModuleState.Closed
}

/**
 * How a page is drawn with the spaces that the user chose.
 *
 * @param spaces the largest that fit, and never more than the chosen ones.
 * @param heights of each place in pixels, by its id. Empty when every one has the height of its rows, as in the theme.
 */
internal data class PagePlan(val spaces: Spaces, val heights: Map<String, Int> = emptyMap())

/**
 * The plan for a page with these [wanted] spaces. Tight ones always fit. Loose ones take the room that the modules can
 * spare: each still shows everything that it shows with the spacing of the theme. The space between modules comes
 * first, and the lines get what it leaves.
 *
 * It must be called where [BreuTheme.spacing] is still the one of the theme.
 *
 * @param grid of the whole page. In a theme of slats, [margins] are the ones inside them.
 */
@Composable
internal fun planOf(
    cells: List<GridCell>,
    shownIn: (GridCell) -> PlacedModule,
    arrangement: PageArrangement,
    grid: Grid,
    margins: Dp,
    wanted: Spaces
): PagePlan {
    val slats = modulesAreSlats
    // Slats are as tall as what they show, also when they are tight. A module on a line keeps its height.
    if (cells.isEmpty() || wanted == Spaces() || (slats && !wanted.isLoose)) return PagePlan(wanted)
    // The space of a stack is of all its modules, so only one that is alone in its place says how it uses it.
    val uses = cells.associate { cell ->
        val (instance, module) = shownIn(cell)
        val asks = !cell.isStack && instance.id in arrangement.open
        cell.id to if (asks) key(cell.id) { module.heightUse(instance.settings) } else null
    }
    val closedHeight = closedSlatHeight()
    // Whether each closed one is large, or null for one that hides itself.
    val closed = if (!slats) {
        emptyMap()
    } else {
        cells.filter { shownIn(it).stateIn(arrangement.open) == ModuleState.Closed }.associate {
            val (instance, module) = shownIn(it)
            val summary = key(it.id) { module.summary(instance.settings) }
            it.id to
                if (summary == ModuleSummary.Hidden) null else (summary as? ModuleSummary.Line)?.wide?.large == true
        }
    }
    val theme = BreuTheme.themeSpacing
    val density = LocalDensity.current
    // The arrangement is new each time, but its parts have equal ones.
    val places = arrangement.lines to arrangement.slats
    return remember(places, uses, closed, closedHeight, grid, margins, wanted, theme, density) {
        val needs = if (slats) {
            SlatNeeds(arrangement.slats, uses, closed, closedHeight, grid, density, theme, margins)
        } else {
            LineNeeds(arrangement.lines, uses, grid, density, theme)
        }
        val asTheme = Spaces(minOf(wanted.modules, 1f), minOf(wanted.lines, 1f))
        val withGap = stepsTo(wanted.modules).map { asTheme.copy(modules = it) }.firstOrNull(needs::fit) ?: asTheme
        val best = stepsTo(wanted.lines).map { withGap.copy(lines = it) }.firstOrNull(needs::fit) ?: withGap
        PagePlan(best, needs.heightsWith(best))
    }
}

/**
 * The least of the spaces that the pages of [layout] have, which are the chosen ones where every page has room for them.
 *
 * @param screen without the system bars.
 * @param button the size of the shortcut button below the pages, or null while it is off.
 */
@Composable
internal fun leastSpaces(layout: Layout, registry: ModuleRegistry, screen: DpSize, button: ButtonSize?): Spaces {
    val wanted = layout.spaces
    if (!wanted.isLoose) return wanted
    val density = LocalDensity.current
    val theme = BreuTheme.themeSpacing
    val grid = drawnGrid(
        screen.width,
        screen.height,
        layout.navigation,
        layout.index,
        hasMarks = layout.pages.size > 1,
        button = button
    )
    val halves = !modulesAreSlats && halvesAreReadable(with(density) { grid.width.toDp() }, theme, BreuTheme.textScale)
    val screens = remember(layout, registry, grid.rows, halves) { layout.screens(registry, grid.rows, halves) }
    val plans = screens.map {
        key(it.id) {
            planOf(it.cells, GridCell::shown, arrangementOf(it.cells, GridCell::shown), grid, margins = 0.dp, wanted)
        }
    }
    return Spaces(
        modules = plans.minOfOrNull { it.spaces.modules } ?: wanted.modules,
        lines = plans.minOfOrNull { it.spaces.lines } ?: wanted.lines
    )
}

/** From the [wanted] factor down to the one of the theme. A tight one has no other. */
private fun stepsTo(wanted: Float): Sequence<Float> = if (wanted <= 1f) {
    sequenceOf(wanted)
} else {
    (STEPS downTo 0).asSequence().map { 1f + (wanted - 1f) * it / STEPS }
}

private const val STEPS = 16

private interface Needs {
    fun fit(spaces: Spaces): Boolean

    /** Of each place, with [spaces] that [fit]. */
    fun heightsWith(spaces: Spaces): Map<String, Int>
}

/** @param wanted never less than [least]. */
private class Height(val id: String, val least: Int, val wanted: Int)

/** The [heights] that together are at most [room], where each gives some of what it can spare. */
private fun shrunk(heights: List<Height>, room: Int): Map<String, Int> {
    val over = heights.sumOf { it.wanted } - room
    val spare = heights.sumOf { it.wanted - it.least }
    if (over <= 0 || spare == 0) return heights.associate { it.id to it.wanted }
    return heights.associate {
        // Rounded up, so that they fit together.
        val cut = ceil((it.wanted - it.least) * over.toDouble() / spare).toInt()
        it.id to (it.wanted - cut).coerceAtLeast(it.least)
    }
}

/** For a theme whose modules are on lines, one or two on each. */
private class LineNeeds(
    private val lines: List<GridLine>,
    private val uses: Map<String, HeightUse?>,
    private val grid: Grid,
    private val density: Density,
    private val theme: Spacing
) : Needs {
    /** The place of each module with the spacing of the theme. */
    private val places: Map<String, IntSize> = run {
        val shared = grid.shareOut(lines, usedBy = ::usedBy)
        lines.flatMap { line ->
            line.rowsOf.map { (id, rows) ->
                val height = if (rows == line.rows) shared.getValue(line) else grid.heightOf(rows)
                id to IntSize(grid.widthOf(line.width), height)
            }
        }.toMap()
    }

    private fun usedBy(line: GridLine, height: Int): Int = line.rowsOf.maxOf { (id, rows) ->
        val place = IntSize(grid.widthOf(line.width), if (rows == line.rows) height else grid.heightOf(rows))
        val use = uses[id]
        when {
            use == null -> height
            use.least(place, theme) == 0 -> 0
            else -> use.used(place)?.takeIf { line.spreads } ?: height
        }
    }

    private fun leastOf(id: String, spacing: Spacing): Int {
        val place = places.getValue(id)
        return uses[id]?.least(place, spacing) ?: place.height
    }

    private fun gapOf(spaces: Spaces) = with(density) { theme.gapBetweenModules(spaces.modules).roundToPx() }

    /** What the gaps leave for the modules. One that hides itself has none. */
    private fun roomWith(spaces: Spaces): Int {
        val shown = lines.count { line -> line.rowsOf.any { (id, _) -> leastOf(id, theme) > 0 } }
        return grid.height - gapOf(spaces) * (shown - 1).coerceAtLeast(0)
    }

    override fun fit(spaces: Spaces): Boolean {
        val spacing = theme.withLines(spaces.lines)
        return lines.sumOf { line -> line.rowsOf.maxOf { (id, _) -> leastOf(id, spacing) } } <= roomWith(spaces)
    }

    override fun heightsWith(spaces: Spaces): Map<String, Int> {
        val spacing = theme.withLines(spaces.lines)
        val wanted = lines.map { line ->
            val least = line.rowsOf.maxOf { (id, _) -> leastOf(id, spacing) }
            val own = line.rowsOf.maxOf { (id, _) -> if (leastOf(id, theme) == 0) 0 else places.getValue(id).height }
            Height(line.rowsOf.first().first, least, maxOf(own, least))
        }
        val heights = shrunk(wanted, roomWith(spaces))
        return lines.flatMap { line ->
            val height = heights.getValue(line.rowsOf.first().first)
            line.rowsOf.map { (id, rows) ->
                val own = if (rows == line.rows) height else places.getValue(id).height
                id to own.coerceIn(minOf(leastOf(id, spacing), height), height)
            }
        }.toMap()
    }
}

/** For a theme of slats, where a closed one is only as tall as its line and the open one gets what the others leave. */
private class SlatNeeds(
    private val slats: List<SlatPlace>,
    private val uses: Map<String, HeightUse?>,
    private val closed: Map<String, Boolean?>,
    private val closedHeight: (large: Boolean, gap: Dp) -> Int,
    private val grid: Grid,
    private val density: Density,
    private val theme: Spacing,
    margins: Dp
) : Needs {
    private val width = grid.width - with(density) { margins.roundToPx() }
    private val lists = slats.filter { it.isList }
    private val open = slats.filter { !it.isList && it.state == ModuleState.Open }
    private val gaps = slats.withIndex().count { (index, it) -> index > 0 && it.state == ModuleState.NeverCloses }

    /** The place of each module that is not closed, with the spacing of the theme and without the space of its slat. */
    private val places: Map<String, IntSize> = buildMap {
        val gap = grid.gap
        var room = grid.height - keptWith(Spaces()) - lists.sumOf { grid.heightOf(it.rows) }
        open.forEach {
            val own = grid.heightOf(it.rows) + gap
            val given = if (it.grows) maxOf(room - gaps * gap, minOf(own, room)) else minOf(own, room)
            val place = IntSize(width, (given - 2 * spaceWith(Spaces())).coerceAtLeast(0))
            put(it.id, place)
            room -= (uses[it.id]?.used(place) ?: place.height) + 2 * spaceWith(Spaces())
        }
        room = (room - gaps * gap).coerceAtLeast(0)
        val shares = slats.any { it.state == ModuleState.Closed }
        lists.forEach {
            put(it.id, IntSize(width, grid.heightOf(it.rows) + if (shares) room / lists.size else 0))
        }
    }

    private fun gapWith(spaces: Spaces) = theme.gapBetweenModules(spaces.modules)

    private fun spaceWith(spaces: Spaces) = with(density) { openSlatSpace(theme, gapWith(spaces)).roundToPx() }

    /** Of the slats that keep their height: the closed ones, and a stack that never closes. */
    private fun keptWith(spaces: Spaces) = (slats - lists.toSet() - open.toSet()).sumOf { keptOf(it, spaces) }

    private fun keptOf(slat: SlatPlace, spaces: Spaces): Int = if (slat.state == ModuleState.Closed) {
        closed[slat.id]?.let { closedHeight(it, gapWith(spaces)) } ?: 0
    } else {
        grid.heightOf(slat.rows)
    }

    private fun leastOf(slat: SlatPlace, spaces: Spaces): Int {
        val place = places.getValue(slat.id)
        val own = if (slat.isList) minOf(place.height, grid.heightOf(slat.rows)) else place.height
        return uses[slat.id]?.least(place, theme.withLines(spaces.lines)) ?: own
    }

    private fun openWith(spaces: Spaces) = open.sumOf { slat ->
        leastOf(slat, spaces).let { if (it == 0) 0 else it + 2 * spaceWith(spaces) }
    }

    private fun roomForLists(spaces: Spaces): Int =
        grid.height - keptWith(spaces) - openWith(spaces) - gaps * with(density) { gapWith(spaces).roundToPx() }

    override fun fit(spaces: Spaces): Boolean = lists.sumOf { leastOf(it, spaces) } <= roomForLists(spaces)

    override fun heightsWith(spaces: Spaces): Map<String, Int> {
        val ofLists = lists.map {
            val least = leastOf(it, spaces)
            Height(it.id, least, maxOf(least, grid.heightOf(it.rows)))
        }
        val ofOthers = slats.filterNot { it.isList }.associate { slat ->
            slat.id to if (slat in open) {
                maxOf(leastOf(slat, spaces) + 2 * spaceWith(spaces), if (slat.grows) 0 else grid.heightOf(slat.rows))
            } else {
                keptOf(slat, spaces)
            }
        }
        return ofOthers + shrunk(ofLists, roomForLists(spaces))
    }
}
