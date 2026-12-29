package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.LINE_ROWS
import dev.migpbor.breu.core.module.LocalChangeSettings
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
import dev.migpbor.breu.ui.theme.BreuOpenState
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.closesModules
import dev.migpbor.breu.ui.theme.openModules
import dev.migpbor.breu.ui.theme.pageContent
import dev.migpbor.breu.ui.theme.textScale
import kotlin.math.roundToInt

/**
 * The modules of one screen on a grid of [rows] rows, or one quiet line when there is none to show. It never scrolls.
 *
 * @param spaceBelow how much of the window, without the system bars, is below this in pixels. The keyboard covers that
 * first.
 * @param menuOf the menu of a long press on a module.
 * @param changeOf saves a change that a module makes to its own settings.
 * @param opened the id of the place that the user opened, or null while the page is as it starts.
 * @param onOpen the user opens the place with this id, which closes the other one when the theme shows only one.
 */
@Composable
internal fun PageContent(
    cells: List<GridCell>,
    rows: Int,
    spaceBelow: () -> Int,
    stacks: Stacks,
    onSetUp: (ModuleInstance) -> Unit,
    menuOf: (ModuleInstance) -> PressMenu,
    changeOf: (ModuleInstance) -> ((ModuleSettings) -> ModuleSettings) -> Unit,
    modifier: Modifier = Modifier,
    opened: String? = null,
    onOpen: (placeId: String) -> Unit = {}
) {
    val gap = BreuTheme.spacing.medium
    val margins = BreuTheme.margins
    val page = modifier.absolutePadding(left = margins.left, right = margins.right).pageContent(margins.left)
    if (cells.isEmpty()) {
        val space = BreuTheme.spacing.large
        Box(
            modifier = page.padding(vertical = space),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.empty_page),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    var focused by remember { mutableStateOf<String?>(null) }
    val keyboard = WindowInsets.ime
    val systemBars = WindowInsets.systemBars
    val open = openModules(
        cells.map {
            val (instance, module) = stacks.shownIn(it)
            ArrangedModule(instance.id, module.neverCloses, module.asksToStartOpen)
        },
        opened = cells.find { it.id == opened }?.let { stacks.shownIn(it).instance.id }
    )
    val isOpen = { cell: GridCell -> stacks.shownIn(cell).instance.id in open }
    // Read before a stack changes its module, so that the page stays as it is, whatever the next one asks for.
    val openPlace = cells.find { isOpen(it) && !stacks.shownIn(it).module.neverCloses }?.id
    // With every module open there is nothing to say about it.
    val tellsState = closesModules
    val lines = cells.lines().map { line ->
        GridLine(
            rowsOf = line.map { it.id to it.size.rows },
            rows = line.rows,
            width = line.first().size.width,
            closed = line.none(isOpen)
        )
    }
    Layout(
        modifier = page.clipToBounds(),
        content = {
            cells.forEach { cell ->
                key(cell.id) {
                    Box(
                        Modifier
                            .then(CellId(cell.id))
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
                                LocalChangeSettings provides remember(changeOf, instance.id) { changeOf(instance) },
                                LocalSetupAsked provides cells.takeWhile { it.id != cell.id }.any {
                                    val shared = module.setup?.sharedId
                                    shared != null && stacks.shownIn(it).module.setup?.sharedId == shared
                                },
                                // Always the same one, because a new one would draw the whole module again.
                                LocalPressMenu provides remember(menuOf, instance.id) { menuOf(instance) }
                            ) {
                                val full = @Composable { module.Content(instance.settings, Modifier.fillMaxWidth()) }
                                when {
                                    instance.id !in open ->
                                        Closed(module, instance.settings, onOpen = { onOpen(cell.id) })

                                    // The marks of a stack say it.
                                    tellsState && !cell.isStack -> WithOpenState(stringResource(module.name), full)

                                    else -> full()
                                }
                            }
                        }
                        BreuModuleFrame {
                            // Inside the frame, which may draw in the gap between the modules.
                            Box(Modifier.clipToBounds()) {
                                if (cell.isStack) {
                                    Stack(
                                        cell = cell,
                                        stacks = stacks,
                                        open = isOpen(cell),
                                        state = if (tellsState) stateOf(isOpen(cell)) else null,
                                        onStep = { openPlace?.let(onOpen) },
                                        content = content
                                    )
                                } else {
                                    content(cell.shown)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        // Only then does the keyboard matter, which also opens for the search over the page.
        val covered =
            if (focused == null) 0 else keyboard.getBottom(this) - systemBars.getBottom(this) - spaceBelow()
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

/** Only the summary of [module] runs, and nothing is drawn for one that hides itself. A tap on the line opens it. */
@Composable
private fun Closed(module: BreuModule, settings: ModuleSettings, onOpen: () -> Unit) {
    val summary = module.summary(settings)
    if (summary == ModuleSummary.Hidden) return
    BreuClosedLine(
        name = stringResource(module.name),
        summary = (summary as? ModuleSummary.Line)?.text,
        modifier = Modifier.combinedClickable(
            onClickLabel = stringResource(R.string.open_module),
            role = Role.Button,
            onLongClickLabel = stringResource(R.string.open_menu),
            // The line must not take the long press of the page.
            onLongClick = LocalPressMenu.current::open,
            onClick = onOpen
        )
    )
}

@Composable
private fun stateOf(open: Boolean) = stringResource(if (open) R.string.module_open else R.string.module_closed)

/** The [content] of an open module, as if it were alone, and its state for screen readers unless it hides itself. */
@Composable
private fun WithOpenState(name: String, content: @Composable () -> Unit) = Layout(
    content = {
        Box { content() }
        BreuOpenState(name)
    }
) { (module, state), constraints ->
    val placed = module.measure(constraints)
    val told = state.measure(Constraints.fixedWidth(placed.width))
    layout(placed.width, placed.height) {
        placed.place(0, 0)
        if (placed.height > 0) told.place(0, 0)
    }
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

    /** The fewest rows that are [height] tall, or all of them when none is. */
    fun rowsFor(height: Int): Int = (1..rows).find { heightOf(it) >= height } ?: rows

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
            width = pageWidth(width, strip).roundToPx(),
            height = (height - bar).roundToPx(),
            rows = PAGE_ROWS,
            gap = spacing.medium.roundToPx()
        )
    }
}

/**
 * The grid that the pages are drawn with, which has fewer rows than [savedGrid] with large text or on a small screen.
 *
 * @param hasBar whether there are dots, tabs or the shortcut button below the page.
 */
@Composable
internal fun drawnGrid(width: Dp, height: Dp, navigation: NavigationStyle, index: IndexEdge, hasBar: Boolean): Grid {
    val rows = LocalDensity.current.readableRows(height - barHeight(navigation), BreuTheme.spacing)
    return savedGrid(width, height, navigation.takeIf { hasBar }, index).copy(rows = rows)
}

/** What the margins of the page and the [strip] leave of the [width] of the screen for the modules. */
@Composable
internal fun pageWidth(width: Dp, strip: IndexStrip): Dp =
    width - strip.left - BreuTheme.margins.left - BreuTheme.margins.right

/**
 * How many rows a page can have in [height] and still show readable content in each: fewer than [PAGE_ROWS] with large
 * text or on a small screen. Always whole lines of [LINE_ROWS].
 */
internal fun Density.readableRows(height: Dp, spacing: Spacing): Int =
    ((height + spacing.medium) / (spacing.medium + ReadableRow * textScale())).toInt()
        .coerceIn(1, PAGE_ROWS / LINE_ROWS) * LINE_ROWS

/**
 * Whether two modules can share the [width] of the page, without its margins. With very large text, each one takes a
 * line of its own.
 */
internal fun Density.halvesAreReadable(width: Dp, spacing: Spacing): Boolean =
    (width - spacing.medium) / 2 >= ReadableHalf * textScale()

/** One line that can be touched, of [LINE_ROWS]. Every minimum size in the modules counts on at least this height. */
private val ReadableRow = 50.dp

/** An icon and a word beside it. */
private val ReadableHalf = 100.dp

private data class CellId(private val id: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = id
}
