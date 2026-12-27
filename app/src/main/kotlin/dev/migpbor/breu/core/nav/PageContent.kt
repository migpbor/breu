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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.LocalPageHolder
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.PageHolder
import dev.migpbor.breu.core.module.PageHolders
import dev.migpbor.breu.core.module.lines
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import kotlin.math.roundToInt

/**
 * The modules of one screen on a grid of [rows] rows, or one quiet line when there is none to show. It never scrolls.
 *
 * @param spaceBelow how much of the window, without the system bars, is below this in pixels. The keyboard covers that
 * first.
 */
@Composable
internal fun PageContent(
    cells: List<GridCell>,
    rows: Int,
    spaceBelow: () -> Int,
    onSetUp: (ModuleInstance) -> Unit,
    modifier: Modifier = Modifier
) {
    if (cells.isEmpty()) {
        Box(modifier = modifier.padding(Spacing.large), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.empty_page),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    val holders = remember { PageHolders() }
    val holding = holders.growing.filterKeys { id -> cells.any { it.id == id } }
    var focused by remember { mutableStateOf<String?>(null) }
    val keyboard = WindowInsets.ime
    val systemBars = WindowInsets.systemBars
    val lines = cells.filter { holding.isEmpty() || it.id in holding }.lines().map { line ->
        GridLine(
            rowsOf = line.map { it.id to it.size.rows },
            rows = line.rows,
            half = line.first().size.width == ModuleWidth.Half,
            grows = line.any { holding[it.id] == true }
        )
    }
    Layout(
        modifier = modifier.padding(horizontal = Spacing.medium).clipToBounds(),
        content = {
            cells.forEach { (placed, _) ->
                val (instance, module) = placed
                key(instance.id) {
                    if (holding.isEmpty() || instance.id in holding) {
                        CompositionLocalProvider(
                            LocalStartSetup provides { onSetUp(instance) },
                            LocalPageHolder provides remember { PageHolder(instance.id, holders) }
                        ) {
                            Box(
                                Modifier
                                    .then(CellId(instance.id))
                                    .clipToBounds()
                                    .onFocusChanged {
                                        if (it.hasFocus) {
                                            focused = instance.id
                                        } else if (focused == instance.id) {
                                            focused = null
                                        }
                                    }
                            ) {
                                module.Content(instance.settings, Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val covered = keyboard.getBottom(this) - systemBars.getBottom(this) - spaceBelow()
        val visible = constraints.maxHeight - covered.coerceIn(0, constraints.maxHeight)
        val grid = Grid(
            row = (constraints.maxHeight + PageGap.toPx()) / rows,
            gap = PageGap.roundToPx(),
            width = constraints.maxWidth
        )
        val placed = grid.measure(lines, measurables, visible.takeIf { holding.isNotEmpty() })
        val bottomOfFocused = placed.filter { it.id == focused }.maxOfOrNull { it.top + it.placeable.height } ?: 0
        // Only the field being typed in moves out from under the keyboard.
        val shift = (bottomOfFocused - visible).coerceAtLeast(0)
        layout(constraints.maxWidth, constraints.maxHeight) {
            placed.forEach { it.placeable.placeRelative(it.left, it.top - shift) }
        }
    }
}

/** @param rowsOf the id and the height of each module. The tallest one gives the [rows] of the line. */
private data class GridLine(val rowsOf: List<Pair<String, Int>>, val rows: Int, val half: Boolean, val grows: Boolean)

private class PlacedCell(val id: String, val placeable: Placeable, val left: Int, val top: Int)

/** @param row the height of a row with the gap below it. */
private class Grid(private val row: Float, private val gap: Int, private val width: Int) {
    private fun heightOf(rows: Int) = (rows * row).roundToInt() - gap

    /** @param held the height that the growing lines fill, or null while no module holds the page. */
    fun measure(lines: List<GridLine>, measurables: List<Measurable>, held: Int?): List<PlacedCell> {
        val byId = measurables.associateBy { it.parentData }
        val growing = lines.count { it.grows }
        val fixed = lines.filterNot { it.grows }.sumOf { heightOf(it.rows) + gap }
        val placed = mutableListOf<PlacedCell>()
        var top = 0
        for (line in lines) {
            val height = if (held != null && line.grows) {
                ((held - fixed + gap) / growing - gap).coerceAtLeast(0)
            } else {
                heightOf(line.rows)
            }
            val cellWidth = if (line.half) (width - gap) / 2 else width
            val cells = line.rowsOf.mapIndexedNotNull { index, (id, rows) ->
                val own = if (rows == line.rows) height else heightOf(rows)
                val placeable = byId[id]?.measure(
                    Constraints(minWidth = cellWidth, maxWidth = cellWidth, maxHeight = own)
                )
                placeable?.let { PlacedCell(id, it, left = index * (width - cellWidth), top = top) }
            }
            placed += cells
            // A module that hides itself leaves no gap behind.
            if (cells.any { it.placeable.height > 0 }) {
                top += height + gap
            }
        }
        return placed
    }
}

/**
 * How many rows a page can have in [height] and still show readable content in each: fewer than [PAGE_ROWS] with large
 * text or on a small screen.
 */
internal fun Density.readableRows(height: Dp): Int =
    ((height + PageGap) / (PageGap + ReadableRow * textScale())).toInt().coerceIn(1, PAGE_ROWS)

/** Whether two modules can share the [width] of the screen. With very large text, each one takes a line of its own. */
internal fun Density.halvesAreReadable(width: Dp): Boolean =
    (width - Spacing.medium * 2 - PageGap) / 2 >= ReadableHalf * textScale()

/** How much larger than usual the user made the text. */
private fun Density.textScale() = 16.sp.toDp() / 16.dp

private val PageGap = Spacing.medium

/** One line that can be touched. Every minimum size in the modules counts on rows of at least this height. */
private val ReadableRow = 50.dp

/** An icon and a word beside it. */
private val ReadableHalf = 100.dp

private data class CellId(private val id: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = id
}
