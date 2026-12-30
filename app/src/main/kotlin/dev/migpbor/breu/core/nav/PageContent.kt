package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.LINE_ROWS
import dev.migpbor.breu.core.module.LocalChangeSettings
import dev.migpbor.breu.core.module.LocalContentHeight
import dev.migpbor.breu.core.module.LocalOpenScreen
import dev.migpbor.breu.core.module.LocalPlaceHeight
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalSetupAsked
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.LocalStartSetupEntry
import dev.migpbor.breu.core.module.LocalTypingPlace
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.TypingPlace
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.theme.BreuClosedLine
import dev.migpbor.breu.ui.theme.BreuModuleFrame
import dev.migpbor.breu.ui.theme.BreuOpenState
import dev.migpbor.breu.ui.theme.BreuPageEdges
import dev.migpbor.breu.ui.theme.BreuSpaces
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.LocalSpaces
import dev.migpbor.breu.ui.theme.ModuleState
import dev.migpbor.breu.ui.theme.PageMargins
import dev.migpbor.breu.ui.theme.Spaces
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.closesModules
import dev.migpbor.breu.ui.theme.cutInMargins
import dev.migpbor.breu.ui.theme.modulesAreSlats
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
 * @param onOpenScreen a module opens its own screen, for what the second argument says.
 * @param spaces the ones that the user chose. A page without room for loose ones has the largest that fit.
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
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit = { _, _ -> },
    onOpenScreen: (ModuleInstance, about: String) -> Unit = { _, _ -> },
    spaces: Spaces = Spaces()
) {
    val margins = BreuTheme.margins.let { it.copy(left = it.left + roomOnLeft) }
    val inside = modifier.absolutePadding(left = margins.left, right = margins.right)
    if (cells.isEmpty()) {
        val space = BreuTheme.spacing.large
        Box(
            modifier = inside.pageContent(BreuTheme.margins.left).padding(vertical = space),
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
    // The margins are inside the slats, which reach the edges of the screen.
    val page = (if (modulesAreSlats) modifier else inside).pageContent(BreuTheme.margins.left)
    val placed = @Composable { plan: PagePlan, place: Modifier ->
        BreuSpaces(plan.spaces) {
            PlacedModules(
                cells = cells,
                rows = rows,
                spaceBelow = spaceBelow,
                stacks = stacks,
                onSetUp = onSetUp,
                menuOf = menuOf,
                changeOf = changeOf,
                margins = margins,
                heights = plan.heights,
                modifier = place,
                opened = opened,
                onOpen = onOpen,
                onSetupEntry = onSetupEntry,
                onOpenScreen = onOpenScreen
            )
        }
    }
    if (spaces == Spaces()) return placed(PagePlan(spaces), page)
    BoxWithConstraints(page, propagateMinConstraints = true) {
        val grid = Grid(constraints.maxWidth, constraints.maxHeight, rows, gap = themeGap())
        val arrangement = arrangementOf(cells, stacks::shownIn, opened)
        placed(planOf(cells, stacks::shownIn, arrangement, grid, margins.left + margins.right, spaces), Modifier)
    }
}

@Composable
private fun themeGap(): Int = with(LocalDensity.current) { BreuTheme.themeSpacing.medium.roundToPx() }

/** The modules of a screen that has some, where [BreuTheme.moduleGap] is already the gap between them. */
@Composable
private fun PlacedModules(
    cells: List<GridCell>,
    rows: Int,
    spaceBelow: () -> Int,
    stacks: Stacks,
    onSetUp: (ModuleInstance) -> Unit,
    menuOf: (ModuleInstance) -> PressMenu,
    changeOf: (ModuleInstance) -> ((ModuleSettings) -> ModuleSettings) -> Unit,
    margins: PageMargins,
    heights: Map<String, Int>,
    modifier: Modifier,
    opened: String?,
    onOpen: (placeId: String) -> Unit,
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit,
    onOpenScreen: (ModuleInstance, about: String) -> Unit
) {
    val gap = BreuTheme.moduleGap
    val gapBeside = themeGap()
    val slats = modulesAreSlats
    var focused by remember { mutableStateOf<String?>(null) }
    val keyboard = WindowInsets.ime
    val focus = LocalFocusManager.current
    val systemBars = WindowInsets.systemBars
    val arrangement = arrangementOf(cells, stacks::shownIn, opened)
    val open = arrangement.open
    val isOpen = { cell: GridCell -> stacks.shownIn(cell).instance.id in open }
    // Read before a stack changes its module, so that the page stays as it is, whatever the next one asks for.
    val openPlace = cells.find { isOpen(it) && !stacks.shownIn(it).module.neverCloses }?.id
    // With every module open there is nothing to say about it.
    val tellsState = closesModules
    val slatPlaces = arrangement.slats
    val lines = arrangement.lines
    // How tall the content is of each place that says it. The room that it leaves is spread over the page.
    val contents = remember { mutableStateMapOf<String, Int>() }
    val spreading = if (slats) {
        slatPlaces.filter { it.isList }.map { it.id }
    } else {
        lines.filter { it.spreads }.flatMap { line -> line.rowsOf.map { (id, _) -> id } }
    }
    // The space above each place, and none for the first line. The frames read it when they draw.
    val gapsAbove = remember { mutableStateMapOf<String, Int>() }
    // The height of the place of the open slat, which may be taller than that.
    val openHeight = remember { mutableIntStateOf(0) }
    val typing = remember { mutableMapOf<String, TypingPlace>() }
    Layout(
        modifier = modifier.cutInMargins(margins),
        content = {
            // Behind the modules. A long press on the room around them is one on a module that leaves it.
            cells.filter { it.id in spreading && it.id in contents }.forEach { cell ->
                key(cell.id) {
                    Box(Modifier.then(RoomOf(cell.id)).opensMenu { menuOf(stacks.shownIn(cell).instance) })
                }
            }
            cells.forEach { cell ->
                key(cell.id) {
                    val typingHere = remember { typing.getOrPut(cell.id, ::TypingPlace) }
                    Box(
                        Modifier
                            .then(CellId(cell.id))
                            .onPlaced(typingHere::placeModule)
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
                                LocalOpenScreen provides remember(onOpenScreen, instance, focus) {
                                    { about: String ->
                                        // The page stays below, and what is typed must not go on there.
                                        focus.clearFocus()
                                        onOpenScreen(instance, about)
                                    }
                                },
                                LocalChangeSettings provides remember(changeOf, instance.id) { changeOf(instance) },
                                LocalSetupAsked provides cells.takeWhile { it.id != cell.id }.any {
                                    val shared = module.setup?.sharedId
                                    shared != null && stacks.shownIn(it).module.setup?.sharedId == shared
                                },
                                // Always the same one, because a new one would draw the whole module again.
                                LocalTypingPlace provides typingHere,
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
                                    tellsState && !cell.isStack -> WithOpenState(
                                        spokenName(module, instance.settings),
                                        full
                                    )

                                    else -> full()
                                }
                            }
                        }
                        val framed = @Composable {
                            // Inside the frame, which may draw in the gap between the modules. A slat cuts at its own
                            // edges, so that a list inside can reach them.
                            val cut = when {
                                slats -> Modifier
                                stacks.shownIn(cell).module.drawsInMargins -> Modifier.cutInMargins(margins)
                                else -> Modifier.clipToBounds()
                            }
                            Box(cut) {
                                if (cell.isStack) {
                                    // Its place is of all its modules, so its lines stay as the theme has them.
                                    BreuSpaces(Spaces(modules = LocalSpaces.current.modules)) {
                                        Stack(
                                            cell = cell,
                                            stacks = stacks,
                                            open = isOpen(cell),
                                            state = if (tellsState) spokenState(isOpen(cell)) else null,
                                            onStep = { openPlace?.let(onOpen) },
                                            content = content
                                        )
                                    }
                                } else {
                                    content(cell.shown)
                                }
                            }
                        }
                        val state = stacks.shownIn(cell).stateIn(open)
                        BreuPageEdges(margins) {
                            CompositionLocalProvider(
                                LocalPlaceHeight provides openHeight::intValue.takeIf {
                                    slats && state == ModuleState.Open
                                }
                            ) {
                                BreuModuleFrame(
                                    state = state,
                                    gapAbove = { gapsAbove[cell.id] },
                                    keepsColors = stacks.shownIn(cell).module.bringsItsColors,
                                    content = framed
                                )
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
        val grid = Grid(constraints.maxWidth, constraints.maxHeight, rows, gap.roundToPx(), gapBeside)
        val placed = if (slats) {
            slatPlaces.find { it.state == ModuleState.Open }?.let { openHeight.intValue = grid.heightOf(it.rows) }
            grid.measureSlats(slatPlaces, measurables, heights)
        } else {
            grid.measure(lines, measurables, contents, heights)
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
        // Only the field being typed in moves out from under the keyboard.
        val shift = placed.find { it.id == focused }
            ?.let { shiftFor(it.top, it.bottom, typing[it.id]?.fieldBottom, visible) } ?: 0
        placed.forEach {
            typing[it.id]?.covered = if (it.id == focused) (it.bottom - shift - visible).coerceAtLeast(0) else 0
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            rooms.forEach { it.placeable.placeRelative(it.left, it.top) }
            placed.forEach { it.placeable.placeRelative(it.left, it.top - shift) }
        }
    }
}

/**
 * How far the page moves up while the user types in the module between [top] and [bottom].
 *
 * @param field how far the bottom of the field is from [top], or null when the module does not say it, and then its
 * bottom counts. A module that says it may be taller than what the keyboard leaves, so its top stays on screen, and with
 * a field that is in sight nothing moves.
 * @param visible how much of the page is above the keyboard.
 */
internal fun shiftFor(top: Int, bottom: Int, field: Int?, visible: Int): Int {
    val whole = (bottom - visible).coerceAtLeast(0)
    if (field == null) return whole
    val forField = (top + field - visible).coerceAtLeast(0)
    return if (forField == 0) 0 else maxOf(forField, minOf(whole, top))
}

/** Only the summary of [module] runs, and nothing is drawn for one that hides itself. A tap on the line opens it. */
@Composable
private fun Closed(module: BreuModule, settings: ModuleSettings, onOpen: () -> Unit) {
    val summary = module.summary(settings)
    if (summary == ModuleSummary.Hidden) return
    BreuClosedLine(
        name = spokenName(module, settings),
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

/** The one of what the module shows, such as a widget, or else the one of its type. */
@Composable
private fun spokenName(module: BreuModule, settings: ModuleSettings) =
    module.nameOf(settings) ?: stringResource(module.name)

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
 * @param full the form that the page gives its only module when there is room, or null.
 * @param useful the tallest that its only module can use, by its width, or null when it does not say it.
 */
internal data class GridLine(
    val rowsOf: List<Pair<String, Int>>,
    val rows: Int,
    val width: ModuleWidth,
    val closed: Boolean,
    val spreads: Boolean,
    val full: FullForm?,
    val useful: ((width: Int) -> Int)?
)

/**
 * The full form of a module.
 *
 * @param size what it needs, in pixels.
 * @param rows what the module takes at most to have it, as long as that is not lower than [size].
 */
internal data class FullForm(val size: IntSize, val rows: Int)

/**
 * @param grows whether the open module may be taller than its [rows], as [BreuModule.growsWhenOpen] says.
 * @param isList whether it never closes, and so gets the room that the closed ones leave.
 */
internal data class SlatPlace(
    val id: String,
    val rows: Int,
    val state: ModuleState,
    val grows: Boolean,
    val isList: Boolean
)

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

/**
 * The measures of a page in pixels, without its margins.
 *
 * @param gap between two lines.
 * @param gapBeside between two modules of half width.
 */
internal data class Grid(val width: Int, val height: Int, val rows: Int, val gap: Int, val gapBeside: Int = gap) {
    /** The height of a row with the gap below it. */
    val row = (height + gap) / rows.toFloat()

    fun heightOf(rows: Int) = (rows * row).roundToInt() - gap

    /** The fewest rows that are [height] tall, or all of them when none is. */
    fun rowsFor(height: Int): Int = (1..rows).find { heightOf(it) >= height } ?: rows

    fun widthOf(width: ModuleWidth) = if (width == ModuleWidth.Half) (this.width - gapBeside) / 2 else this.width
}

/** A line of the page with what was measured of it, and the height that it [used] without the gap below it. */
private class MeasuredLine(val placeables: List<Placeable?>, val used: Int)

/**
 * How tall each line can be, when it does not have a height of its own. A module with a [FullForm] gets it from the room
 * that the others leave, and what is left after that goes to the ones that say how tall they can get, from the first one
 * on. The heights that [usedBy] gives, once for each line, are what it takes of the one that it gets.
 */
internal fun Grid.shareOut(lines: List<GridLine>, usedBy: (GridLine, height: Int) -> Int): Map<GridLine, Int> {
    val given = mutableMapOf<GridLine, Int>()

    // A module that hides itself leaves no gap behind.
    fun give(line: GridLine, height: Int): Int {
        given[line] = height
        val used = usedBy(line, height)
        return if (used == 0) 0 else used + gap
    }

    fun usefulTo(line: GridLine) = line.useful?.invoke(widthOf(line.width))

    // What a module cannot use goes to the others.
    fun ownHeight(line: GridLine) = minOf(heightOf(line.rows), usefulTo(line) ?: Int.MAX_VALUE)

    val growing = lines.filter { it.full != null || it.useful != null }
    val usual = (lines - growing.toSet()).sumOf { give(it, heightOf(it.rows)) }
    var left = height + gap - usual - growing.sumOf { ownHeight(it) + gap }
    val heights = growing.associateWithTo(mutableMapOf(), ::ownHeight)
    // Each module is measured only once, so one whose height can still change waits for the room of the others.
    growing.filter { it.full != null }.forEach { line ->
        val own = ownHeight(line)
        val tallest = own + left.coerceAtLeast(0)
        val full = line.full?.takeIf { it.size.width <= width && it.size.height in own + 1..tallest }
        val tall = if (full == null) own else maxOf(full.size.height, heightOf(full.rows)).coerceAtMost(tallest)
        if (line.useful == null) {
            left += own + gap - give(line, tall)
        } else {
            val capped = minOf(tall, maxOf(usefulTo(line) ?: tall, full?.size?.height ?: 0))
            heights[line] = capped
            left += own - capped
        }
    }
    growing.filter { it.useful != null }.forEach { line ->
        val own = heights.getValue(line)
        val more = ((usefulTo(line) ?: own) - own).coerceIn(0, left.coerceAtLeast(0))
        left += own + gap - give(line, own + more)
    }
    return given
}

/**
 * Each line begins where the one above ends, with the height that [shareOut] gives it, or the one in [heights], by the id
 * of each place, where a plan has one. On a page with a module that says how tall its content is ([contents], by the id
 * of the place), the rest of the room does not stay in one block at the bottom: the top, the bottom and the gaps of the
 * page share it equally, or only the first two when the user wants the modules close together.
 */
private fun Grid.measure(
    lines: List<GridLine>,
    measurables: List<Measurable>,
    contents: Map<String, Int>,
    heights: Map<String, Int>
): List<PlacedCell> {
    val byId = measurables.associateBy { it.parentData }
    fun spreads(line: GridLine) = line.spreads && line.rowsOf.any { (id, _) -> id in contents }
    fun measure(line: GridLine, height: Int): MeasuredLine {
        val cellWidth = widthOf(line.width)
        val placeables = line.rowsOf.map { (id, rows) ->
            val own = heights[id] ?: if (rows == line.rows) height else heightOf(rows)
            byId[id]?.measure(Constraints(minWidth = cellWidth, maxWidth = cellWidth, maxHeight = own))
        }
        val tallest = placeables.maxOfOrNull { it?.height ?: 0 } ?: 0
        val used = when {
            line.closed || tallest == 0 -> tallest

            spreads(line) -> line.rowsOf.zip(placeables).maxOf { (place, placeable) ->
                contents[place.first] ?: if (placeable == null || placeable.height == 0) 0 else height
            }

            else -> height
        }
        return MeasuredLine(placeables, used)
    }

    val measured = mutableMapOf<GridLine, MeasuredLine>()
    if (heights.isEmpty()) {
        shareOut(lines) { line, height -> measure(line, height).also { measured[line] = it }.used }
    } else {
        lines.forEach { line -> measured[line] = measure(line, line.rowsOf.maxOf { (id, _) -> heights.getValue(id) }) }
    }
    val left = height + gap - measured.values.sumOf { if (it.used == 0) 0 else it.used + gap }

    val shown = lines.filter { measured.getValue(it).used > 0 }
    val room = if (shown.any(::spreads)) left.coerceAtLeast(0) else 0
    // The user wants tight modules together, so the room is only above and below them.
    val isTight = gap < gapBeside
    val share = if (isTight) 0 else room / (shown.size + 1)
    var top = if (isTight) room / 2 else share
    return shown.flatMapIndexed { index, line ->
        val result = measured.getValue(line)
        val gapAbove = if (index == 0) null else gap + share
        val cells = line.rowsOf.zip(result.placeables).mapIndexedNotNull { place, (cell, placeable) ->
            placeable?.let { PlacedCell(cell.first, it, left = place * (width - widthOf(line.width)), top, gapAbove) }
        }
        top += result.used + gap + share
        cells
    }
}

/**
 * One slat right below the other, each only as tall as what it shows. The open one gets its place, or for one that grows
 * all that the others leave. When a module is closed, the lists share the room that is left, each in the middle of its
 * part. Without a list that room is spread below the slats, so it never stays in one block at the bottom.
 *
 * @param heights of a plan, by the id of the place, instead of the ones of their rows.
 */
private fun Grid.measureSlats(
    slats: List<SlatPlace>,
    measurables: List<Measurable>,
    heights: Map<String, Int>
): List<PlacedCell> {
    val byId = measurables.associateBy { it.parentData }
    fun measure(slat: SlatPlace, tallest: Int): Placeable = byId.getValue(slat.id)
        .measure(Constraints(minWidth = width, maxWidth = width, maxHeight = tallest.coerceAtLeast(0)))

    fun heightOf(slat: SlatPlace) = heights[slat.id] ?: heightOf(slat.rows)

    val lists = slats.filter { it.isList }
    val (open, others) = slats.filterNot { it.isList }.partition { it.state == ModuleState.Open }
    val placeables = others.associateTo(mutableMapOf()) { it.id to measure(it, heightOf(it)) }
    // Above what is in the colors of the page, as in the other themes, as long as the open slat has its place.
    val gaps = slats.withIndex().count { (index, slat) -> index > 0 && slat.state == ModuleState.NeverCloses }
    var room = height - placeables.values.sumOf { it.height } - lists.sumOf { heightOf(it) }
    open.forEach {
        // The gap below the place of a module is inside its slat.
        val own = heights[it.id] ?: (heightOf(it.rows) + gap)
        val slat = measure(it, if (it.grows) maxOf(room - gaps * gap, minOf(own, room)) else minOf(own, room))
        placeables[it.id] = slat
        room -= slat.height
    }
    val gapBetween = if (gaps == 0) 0 else (room / gaps).coerceIn(0, gap)
    room = (room - gaps * gapBetween).coerceAtLeast(0)
    val spreads = slats.any { it.state == ModuleState.Closed }
    // How tall the part of each list is.
    val parts = mutableMapOf<String, Int>()
    lists.forEachIndexed { index, list ->
        val share = if (spreads) room / (lists.size - index) else 0
        val part = heightOf(list) + share
        val slat = measure(list, part)
        placeables[list.id] = slat
        // One that hides itself leaves its part to the others.
        room += if (slat.height == 0) heightOf(list) else -share
        if (slat.height > 0) parts[list.id] = part
    }
    val shown = placeables.values.count { it.height > 0 }
    val below = if (spreads && parts.isEmpty() && shown > 0) room / shown else 0
    var top = 0
    return slats.mapIndexed { index, slat ->
        val placeable = placeables.getValue(slat.id)
        if (index > 0 && slat.state == ModuleState.NeverCloses && placeable.height > 0) top += gapBetween
        val part = parts[slat.id] ?: placeable.height
        val start = top + (part - placeable.height) / 2
        if (placeable.height > 0) top += part + below
        PlacedCell(slat.id, placeable, left = 0, top = start)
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
 * @param button the size of the shortcut button in that bar, or null while it is off.
 */
@Composable
internal fun savedGrid(
    width: Dp,
    height: Dp,
    navigation: NavigationStyle?,
    index: IndexEdge,
    button: ButtonSize? = null
): Grid {
    val strip = indexStrip(index)
    val bar = if (navigation == null) 0.dp else barHeight(navigation, button)
    val spacing = BreuTheme.themeSpacing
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
 * @param hasMarks whether there are dots or tabs below the page.
 * @param button the size of the shortcut button there, or null while it is off.
 */
@Composable
internal fun drawnGrid(
    width: Dp,
    height: Dp,
    navigation: NavigationStyle,
    index: IndexEdge,
    hasMarks: Boolean,
    button: ButtonSize?
): Grid {
    val rows = LocalDensity.current.readableRows(height - barHeight(navigation, button), BreuTheme.themeSpacing)
    val bar = navigation.takeIf { hasMarks || button != null }
    return savedGrid(width, height, bar, index, button).copy(rows = rows)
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
