package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalSetupAsked
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.lines
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.ui.theme.ArrangedModule
import dev.migpbor.breu.ui.theme.BreuClosedLine
import dev.migpbor.breu.ui.theme.BreuModuleFrame
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.openModules
import dev.migpbor.breu.ui.theme.textScale
import kotlin.math.roundToInt

/**
 * The modules of one screen on a grid of [rows] rows, or one quiet line when there is none to show. It never scrolls.
 *
 * @param spaceBelow how much of the window, without the system bars, is below this in pixels. The keyboard covers that
 * first.
 * @param menuOf the menu of a long press on a module.
 */
@Composable
internal fun PageContent(
    cells: List<GridCell>,
    rows: Int,
    spaceBelow: () -> Int,
    stacks: Stacks,
    onSetUp: (ModuleInstance) -> Unit,
    menuOf: (ModuleInstance) -> PressMenu,
    modifier: Modifier = Modifier
) {
    if (cells.isEmpty()) {
        Box(modifier = modifier.padding(BreuTheme.spacing.large), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.empty_page),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    val gap = BreuTheme.spacing.medium
    var focused by remember { mutableStateOf<String?>(null) }
    val keyboard = WindowInsets.ime
    val systemBars = WindowInsets.systemBars
    val open = openModules(
        cells.map {
            val (instance, module) = stacks.shownIn(it)
            ArrangedModule(instance.id, module.neverCloses, module.asksToStartOpen)
        }
    )
    val isOpen = { cell: GridCell -> stacks.shownIn(cell).instance.id in open }
    val lines = cells.lines().map { line ->
        GridLine(
            rowsOf = line.map { it.id to it.size.rows },
            rows = line.rows,
            width = line.first().size.width,
            closed = line.none(isOpen)
        )
    }
    Layout(
        modifier = modifier.padding(horizontal = BreuTheme.spacing.medium).clipToBounds(),
        content = {
            cells.forEach { cell ->
                key(cell.id) {
                    Box(
                        Modifier
                            .then(CellId(cell.id))
                            .clipToBounds()
                            .opensMenu { menuOf(stacks.shownIn(cell).instance) }
                            .onFocusChanged {
                                if (it.hasFocus) {
                                    focused = cell.id
                                } else if (focused == cell.id) {
                                    focused = null
                                }
                            }
                    ) {
                        val content = @Composable { (instance, module): PlacedModule ->
                            CompositionLocalProvider(
                                LocalStartSetup provides { onSetUp(instance) },
                                LocalSetupAsked provides cells.takeWhile { it.id != cell.id }.any {
                                    val shared = module.setup?.sharedId
                                    shared != null && stacks.shownIn(it).module.setup?.sharedId == shared
                                },
                                // Always the same one, because a new one would draw the whole module again.
                                LocalPressMenu provides remember(menuOf, instance.id) { menuOf(instance) }
                            ) {
                                if (instance.id in open) {
                                    module.Content(instance.settings, Modifier.fillMaxWidth())
                                } else {
                                    Closed(module, instance.settings)
                                }
                            }
                        }
                        BreuModuleFrame {
                            if (cell.isStack) Stack(cell, stacks, isOpen(cell), content) else content(cell.shown)
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val covered = keyboard.getBottom(this) - systemBars.getBottom(this) - spaceBelow()
        val visible = constraints.maxHeight - covered.coerceIn(0, constraints.maxHeight)
        val grid = Grid(constraints.maxWidth, constraints.maxHeight, rows, gap = gap.roundToPx())
        val placed = grid.measure(lines, measurables)
        val bottomOfFocused = placed.filter { it.id == focused }.maxOfOrNull { it.top + it.placeable.height } ?: 0
        // Only the field being typed in moves out from under the keyboard.
        val shift = (bottomOfFocused - visible).coerceAtLeast(0)
        layout(constraints.maxWidth, constraints.maxHeight) {
            placed.forEach { it.placeable.placeRelative(it.left, it.top - shift) }
        }
    }
}

/** Only the summary of [module] runs, and nothing is drawn for one that hides itself. */
@Composable
private fun Closed(module: BreuModule, settings: ModuleSettings) = when (val summary = module.summary(settings)) {
    ModuleSummary.Hidden -> Unit
    ModuleSummary.NameOnly -> BreuClosedLine(stringResource(module.name), summary = null)
    is ModuleSummary.Line -> BreuClosedLine(stringResource(module.name), summary.text)
}

/**
 * @param rowsOf the id and the height of each place. The tallest one gives the [rows] of the line.
 * @param closed whether no place here is open. The line is then only as tall as what it shows.
 */
private data class GridLine(
    val rowsOf: List<Pair<String, Int>>,
    val rows: Int,
    val width: ModuleWidth,
    val closed: Boolean
)

private class PlacedCell(val id: String, val placeable: Placeable, val left: Int, val top: Int)

/** The measures of a page in pixels, without its margins. */
internal data class Grid(val width: Int, val height: Int, val rows: Int, val gap: Int) {
    /** The height of a row with the gap below it. */
    val row = (height + gap) / rows.toFloat()

    fun heightOf(rows: Int) = (rows * row).roundToInt() - gap

    fun widthOf(width: ModuleWidth) = if (width == ModuleWidth.Half) (this.width - gap) / 2 else this.width
}

private fun Grid.measure(lines: List<GridLine>, measurables: List<Measurable>): List<PlacedCell> {
    val byId = measurables.associateBy { it.parentData }
    val placed = mutableListOf<PlacedCell>()
    var top = 0
    for (line in lines) {
        val height = heightOf(line.rows)
        val cellWidth = widthOf(line.width)
        val cells = line.rowsOf.mapIndexedNotNull { index, (id, rows) ->
            val own = if (rows == line.rows) height else heightOf(rows)
            val placeable = byId[id]?.measure(
                Constraints(minWidth = cellWidth, maxWidth = cellWidth, maxHeight = own)
            )
            placeable?.let { PlacedCell(id, it, left = index * (width - cellWidth), top = top) }
        }
        placed += cells
        // A module that hides itself leaves no gap behind.
        val tallest = cells.maxOfOrNull { it.placeable.height } ?: 0
        if (tallest > 0) {
            top += (if (line.closed) tallest else height) + gap
        }
    }
    return placed
}

/**
 * The grid of a saved page, which always has [PAGE_ROWS], in a screen of this size without the system bars.
 *
 * @param navigation the bar below the page, or null when there is none.
 * @param index the alphabet index beside the page.
 */
@Composable
internal fun savedGrid(width: Dp, height: Dp, navigation: NavigationStyle?, index: IndexEdge): Grid {
    val strip = indexStrip(index)
    val bar = if (navigation == null) 0.dp else barHeight(navigation)
    val spacing = BreuTheme.spacing
    return with(LocalDensity.current) {
        Grid(
            width = (width - strip.left - strip.right - spacing.medium * 2).roundToPx(),
            height = (height - bar).roundToPx(),
            rows = PAGE_ROWS,
            gap = spacing.medium.roundToPx()
        )
    }
}

/**
 * How many rows a page can have in [height] and still show readable content in each: fewer than [PAGE_ROWS] with large
 * text or on a small screen.
 */
internal fun Density.readableRows(height: Dp, spacing: Spacing): Int =
    ((height + spacing.medium) / (spacing.medium + ReadableRow * textScale())).toInt().coerceIn(1, PAGE_ROWS)

/** Whether two modules can share the [width] of the screen. With very large text, each one takes a line of its own. */
internal fun Density.halvesAreReadable(width: Dp, spacing: Spacing): Boolean =
    (width - spacing.medium * 3) / 2 >= ReadableHalf * textScale()

/** One line that can be touched. Every minimum size in the modules counts on rows of at least this height. */
private val ReadableRow = 50.dp

/** An icon and a word beside it. */
private val ReadableHalf = 100.dp

private data class CellId(private val id: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = id
}
