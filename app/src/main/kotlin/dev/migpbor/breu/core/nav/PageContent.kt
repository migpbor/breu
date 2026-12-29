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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import dev.migpbor.breu.core.module.LocalContentHeight
import dev.migpbor.breu.core.module.LocalPlaceHeight
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalSetupAsked
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.LocalStartSetupEntry
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.lines
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.ui.theme.ArrangedModule
import dev.migpbor.breu.ui.theme.BreuClosedLine
import dev.migpbor.breu.ui.theme.BreuModuleFrame
import dev.migpbor.breu.ui.theme.BreuOpenState
import dev.migpbor.breu.ui.theme.BreuPageEdges
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ModuleState
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.closesModules
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.openModules
import dev.migpbor.breu.ui.theme.pageContent
import dev.migpbor.breu.ui.theme.textScale
import kotlin.math.roundToInt

/**
 * The modules of one screen on a grid of [rows] rows, or one quiet line when there is none to show. It never scrolls.
 *
 * @param spaceBelow how much of the window, without the system bars, is below this in pixels. The keyboard covers that
 * first.
 * @param roomOnLeft what the page leaves empty there besides its margin.
 * @param menuOf the menu of a long press on a module.
 * @param changeOf saves a change that a module makes to its own settings.
 * @param opened the id of the place that the user opened, or null while the page is as it starts.
 * @param onOpen the user opens the place with this id, which closes the other one when the theme shows only one.
 * @param onSetupEntry starts the setup of a module at an entry, such as one of its folders.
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
    roomOnLeft: Dp = 0.dp,
    opened: String? = null,
    onOpen: (placeId: String) -> Unit = {},
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit = { _, _ -> }
) {
    val gap = BreuTheme.spacing.medium
    val slats = modulesAreSlats
    val margins = BreuTheme.margins.let { it.copy(left = it.left + roomOnLeft) }
    val inside = modifier.absolutePadding(left = margins.left, right = margins.right)
    // The margins are inside the slats, which reach the edges of the screen.
    val page = (if (slats && cells.isNotEmpty()) modifier else inside).pageContent(BreuTheme.margins.left)
    if (cells.isEmpty()) {
        val space = BreuTheme.spacing.large
        Box(
            modifier = page.padding(vertical = space),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.empty_page, stringResource(R.string.edit_page)),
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
    val stateOf = { cell: GridCell ->
        when {
            stacks.shownIn(cell).module.neverCloses -> ModuleState.NeverCloses
            isOpen(cell) -> ModuleState.Open
            else -> ModuleState.Closed
        }
    }
    val slatPlaces = if (!slats) {
        emptyList()
    } else {
        cells.map {
            SlatPlace(it.id, it.size.rows, stateOf(it), grows = !it.isStack && it.shown.module.growsWhenOpen)
        }
    }
    val lines = cells.lines().map { line ->
        GridLine(
            rowsOf = line.map { it.id to it.size.rows },
            rows = line.rows,
            width = line.first().size.width,
            closed = line.none(isOpen),
            // A theme that closes modules leaves the room at the bottom, and a stack is of all its modules.
            spreads = !tellsState && line.none { it.isStack }
        )
    }
    // How tall the content is of each place that says it. The room that it leaves is spread over the page.
    val contents = remember { mutableStateMapOf<String, Int>() }
    val spreading = lines.filter { it.spreads }.flatMap { line -> line.rowsOf.map { (id, _) -> id } }
    // The space above each place, and none for the first line. The frames read it when they draw.
    val gapsAbove = remember { mutableStateMapOf<String, Int>() }
    // The height of the place of the open slat, which may be taller than that.
    val openHeight = remember { mutableIntStateOf(0) }
    Layout(
        modifier = page.clipToBounds(),
        content = {
            // Behind the modules. A long press on the room around them is one on a module that leaves it.
            cells.filter { it.id in spreading && it.id in contents }.forEach { cell ->
                key(cell.id) {
                    Box(Modifier.then(RoomOf(cell.id)).opensMenu { menuOf(stacks.shownIn(cell).instance) })
                }
            }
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
                                LocalStartSetupEntry provides remember(onSetupEntry, instance) {
                                    { onSetupEntry(instance, it) }
                                },
                                LocalChangeSettings provides remember(changeOf, instance.id) { changeOf(instance) },
                                LocalSetupAsked provides cells.takeWhile { it.id != cell.id }.any {
                                    val shared = module.setup?.sharedId
                                    shared != null && stacks.shownIn(it).module.setup?.sharedId == shared
                                },
                                // Always the same one, because a new one would draw the whole module again.
                                LocalPressMenu provides remember(menuOf, instance.id) { menuOf(instance) },
                                LocalContentHeight provides remember(cell.id) {
                                    { height: Int -> if (contents[cell.id] != height) contents[cell.id] = height }
                                }.takeIf { cell.id in spreading }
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
                        val framed = @Composable {
                            // Inside the frame, which may draw in the gap between the modules. A slat cuts at its own
                            // edges, so that a list inside can reach them.
                            Box(if (slats) Modifier else Modifier.clipToBounds()) {
                                if (cell.isStack) {
                                    Stack(
                                        cell = cell,
                                        stacks = stacks,
                                        open = isOpen(cell),
                                        state = if (tellsState) spokenState(isOpen(cell)) else null,
                                        onStep = { openPlace?.let(onOpen) },
                                        content = content
                                    )
                                } else {
                                    content(cell.shown)
                                }
                            }
                        }
                        val state = stateOf(cell)
                        BreuPageEdges(margins) {
                            CompositionLocalProvider(
                                LocalPlaceHeight provides openHeight::intValue.takeIf {
                                    slats && state == ModuleState.Open
                                }
                            ) {
                                BreuModuleFrame(state, gapAbove = { gapsAbove[cell.id] }, framed)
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
        val placed = if (slats) {
            slatPlaces.find { it.state == ModuleState.Open }?.let { openHeight.intValue = grid.heightOf(it.rows) }
            grid.measureSlats(slatPlaces, measurables)
        } else {
            grid.measure(lines, measurables, contents)
        }
        placed.forEach { cell ->
            val above = cell.gapAbove
            when {
                above == gapsAbove[cell.id] -> Unit
                above == null -> gapsAbove.remove(cell.id)
                else -> gapsAbove[cell.id] = above
            }
        }
        val rooms = grid.measureRooms(placed, measurables)
        val bottomOfFocused = placed.filter { it.id == focused }.maxOfOrNull { it.top + it.placeable.height } ?: 0
        // Only the field being typed in moves out from under the keyboard.
        val shift = (bottomOfFocused - visible).coerceAtLeast(0)
        layout(constraints.maxWidth, constraints.maxHeight) {
            rooms.forEach { it.placeable.placeRelative(it.left, it.top) }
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
        wide = (summary as? ModuleSummary.Line)?.wide,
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
private fun spokenState(open: Boolean) = stringResource(if (open) R.string.module_open else R.string.module_closed)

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
 * @param spreads whether the page can use what its modules leave empty at the bottom.
 */
private data class GridLine(
    val rowsOf: List<Pair<String, Int>>,
    val rows: Int,
    val width: ModuleWidth,
    val closed: Boolean,
    val spreads: Boolean
)

/** @param grows whether the open module may be taller than its [rows], as [BreuModule.growsWhenOpen] says. */
private data class SlatPlace(val id: String, val rows: Int, val state: ModuleState, val grows: Boolean)

/** @param gapAbove up to the line above, or null in the first line. */
private class PlacedCell(
    val id: String,
    val placeable: Placeable,
    val left: Int,
    val top: Int,
    val gapAbove: Int? = null
) {
    val bottom get() = top + placeable.height
}

/** The measures of a page in pixels, without its margins. */
internal data class Grid(val width: Int, val height: Int, val rows: Int, val gap: Int) {
    /** The height of a row with the gap below it. */
    val row = (height + gap) / rows.toFloat()

    fun heightOf(rows: Int) = (rows * row).roundToInt() - gap

    /** The fewest rows that are [height] tall, or all of them when none is. */
    fun rowsFor(height: Int): Int = (1..rows).find { heightOf(it) >= height } ?: rows

    fun widthOf(width: ModuleWidth) = if (width == ModuleWidth.Half) (this.width - gap) / 2 else this.width
}

/**
 * Each line begins where the one above ends. On a page with a module that says how tall its content is
 * ([contents], by the id of the place), the room that is left does not stay in one block at the bottom: the top, the
 * bottom and the gaps of the page share it equally.
 */
private fun Grid.measure(
    lines: List<GridLine>,
    measurables: List<Measurable>,
    contents: Map<String, Int>
): List<PlacedCell> {
    val byId = measurables.associateBy { it.parentData }
    val placed = mutableListOf<List<PlacedCell>>()
    var top = 0
    var shares = false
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
        // A module that hides itself leaves no gap behind.
        val tallest = cells.maxOfOrNull { it.placeable.height } ?: 0
        if (tallest == 0) continue
        placed += cells
        val spreads = line.spreads && cells.any { it.id in contents }
        if (spreads) shares = true
        val used = if (spreads) {
            cells.maxOf {
                contents[it.id] ?: if (it.placeable.height ==
                    0
                ) {
                    0
                } else {
                    height
                }
            }
        } else {
            height
        }
        top += (if (line.closed) tallest else used) + gap
    }
    val left = (height + gap - top).coerceAtLeast(0)
    val share = if (shares) left / (placed.size + 1) else 0
    return placed.flatMapIndexed { index, cells ->
        val gapAbove = if (index == 0) null else gap + share
        cells.map { PlacedCell(it.id, it.placeable, it.left, top = it.top + share * (index + 1), gapAbove) }
    }
}

/**
 * One slat right below the other, each only as tall as what it shows. The closed ones and the ones that never close come
 * first, and the open one gets its place, or for one that grows all that they leave. The rest of the page stays empty
 * at the bottom.
 */
private fun Grid.measureSlats(slats: List<SlatPlace>, measurables: List<Measurable>): List<PlacedCell> {
    val byId = measurables.associateBy { it.parentData }
    fun measure(slat: SlatPlace, tallest: Int): Placeable = byId.getValue(slat.id)
        .measure(Constraints(minWidth = width, maxWidth = width, maxHeight = tallest.coerceAtLeast(0)))

    val (open, others) = slats.partition { it.state == ModuleState.Open }
    val placeables = others.associateTo(mutableMapOf()) { it.id to measure(it, heightOf(it.rows)) }
    // Above what is in the colors of the page, as in the other themes, as long as the open slat has its place.
    val gaps = slats.withIndex().count { (index, slat) -> index > 0 && slat.state == ModuleState.NeverCloses }
    var room = height - placeables.values.sumOf { it.height }
    open.forEach {
        // The gap below the place of a module is inside its slat.
        val own = heightOf(it.rows) + gap
        val slat = measure(it, if (it.grows) maxOf(room - gaps * gap, minOf(own, room)) else minOf(own, room))
        placeables[it.id] = slat
        room -= slat.height
    }
    val gapBetween = if (gaps == 0) 0 else (room / gaps).coerceIn(0, gap)
    var top = 0
    return slats.mapIndexed { index, slat ->
        val placeable = placeables.getValue(slat.id)
        if (index > 0 && slat.state == ModuleState.NeverCloses && placeable.height > 0) top += gapBetween
        PlacedCell(slat.id, placeable, left = 0, top = top).also { top += placeable.height }
    }
}

/**
 * The room of each module that leaves some, from its place on, and for the first one from the top of the page. Each one
 * is over the ones before. They end with the last module, because what is below it is of the page.
 */
private fun Grid.measureRooms(placed: List<PlacedCell>, measurables: List<Measurable>): List<PlacedCell> {
    val end = placed.maxOfOrNull { it.bottom }?.coerceAtMost(height) ?: 0
    val byRoom = measurables.associateBy { it.parentData }
    return placed.mapNotNull { cell -> byRoom[RoomOf(cell.id)]?.let { cell to it } }
        .mapIndexed { index, (cell, room) ->
            val left = if (index == 0) 0 else cell.left
            val top = if (index == 0) 0 else cell.top.coerceAtMost(end)
            PlacedCell(cell.id, room.measure(Constraints.fixed(width - left, end - top)), left, top)
        }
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

/** For the room that the module of a cell leaves. */
private data class RoomOf(private val id: String) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?) = this@RoomOf
}
