package dev.migpbor.breu.core.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout as MeasuredLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.LINE_ROWS
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.cells
import dev.migpbor.breu.core.module.lines
import dev.migpbor.breu.core.module.resizing
import dev.migpbor.breu.core.module.rows
import dev.migpbor.breu.core.module.rowsMissing
import dev.migpbor.breu.core.nav.Grid
import dev.migpbor.breu.core.nav.StackMarks
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.core.nav.readableRows
import dev.migpbor.breu.core.nav.savedGrid
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.SectionTitle
import dev.migpbor.breu.ui.theme.BreuModuleFrame
import dev.migpbor.breu.ui.theme.BreuPreview
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The whole [page], smaller than it is, to change how much room each module takes. The modules are drawn at their real
 * size and then scaled, and do not react to touches. While the user drags, only the lines beside them change: a module, and with
 * it a widget, gets its new size once, after the drag.
 *
 * @param screen the size that the page has here, with its margins.
 * @param button the size of the shortcut button below the page, or null while it is off.
 * @param selectedId the module to resize; the first one when it is not on the page.
 * @param onResize saves the size, or asks when there is no room, and calls the last argument if it was not saved.
 */
@Composable
internal fun ResizeScreen(
    layout: Layout,
    page: Page,
    registry: ModuleRegistry,
    screen: DpSize,
    button: ButtonSize?,
    selectedId: String?,
    onSelect: (instanceId: String) -> Unit,
    onResize: (instanceId: String, size: ModuleSize, onFailed: () -> Unit) -> Unit,
    onDone: () -> Unit
) = BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val saved = remember(page, registry) { registry.cells(page) }
    val selected =
        saved.find { cell -> selectedId?.let { it in cell } == true } ?: saved.firstOrNull()
            ?: return@BoxWithConstraints
    val grid = savedGrid(
        screen.width,
        screen.height,
        layout.navigation.takeIf { layout.pages.size > 1 || button != null },
        layout.index,
        button
    )
    val density = LocalDensity.current
    val minimumRows = remember(selected, grid, density) { grid.minimumRows(selected, density) }
    val canBeHalf = remember(selected, grid, density) { grid.fitsHalf(selected, density) }
    // Stays on screen after a drop, until the saved size replaces it.
    val state = remember(page, selected.id, minimumRows) { ResizeState(page, registry, selected, minimumRows) }
    val save = { size: ModuleSize ->
        state.show(size)
        if (size != selected.size) onResize(selected.id, size, state::reset)
    }
    val shown = state.cells

    val preview = @Composable { modifier: Modifier ->
        PagePreview(
            saved = saved,
            shown = shown,
            grid = grid,
            selectedId = selected.id,
            actionsOf = { cell ->
                // Only the selected module can change, so that the line and what is read are of the same one.
                if (cell.id == selected.id) steps(state.size, minimumRows, save) else emptyList()
            },
            onSelect = onSelect,
            onDrag = { state.drag(it) },
            onDrop = { save(state.drop()) },
            modifier = modifier
        )
    }
    val landscape = maxWidth > maxHeight
    val controls = @Composable { SizeControls(selected, state.size, minimumRows, canBeHalf, save) }
    val rowsOnScreen = readableRows(with(density) { grid.height.toDp() }, BreuTheme.spacing, BreuTheme.textScale)

    val heading = @Composable {
        Column(modifier = Modifier.padding(top = BreuTheme.spacing.large)) {
            Title(stringResource(R.string.resize_modules), onDone = onDone)
            if (rowsOnScreen < PAGE_ROWS) Note(stringResource(R.string.resize_large_text))
        }
    }
    if (landscape) {
        Column {
            heading()
            Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)) {
                preview(Modifier.weight(1f))
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
            }
        }
    } else {
        PreviewBetween(heading, preview = { preview(Modifier) }, controls, screenHeight = constraints.maxHeight)
    }
}

/** The [preview] takes the height that the texts leave. Large ones leave too little, and then all of it scrolls. */
@Composable
private fun PreviewBetween(
    heading: @Composable () -> Unit,
    preview: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    screenHeight: Int
) = MeasuredLayout(
    contents = listOf(heading, preview, controls),
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
) { (above, page, below), constraints ->
    val first = above.first().measure(constraints)
    val last = below.first().measure(constraints)
    val height = maxOf(screenHeight - first.height - last.height, screenHeight / 2)
    val between = page.first().measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(constraints.maxWidth, first.height + height + last.height) {
        first.place(0, 0)
        between.place(0, first.height)
        last.place(0, first.height + height)
    }
}

/** The name and the size of the module, and the buttons that change it without dragging. */
@Composable
private fun SizeControls(
    cell: GridCell,
    size: ModuleSize,
    minimumRows: Int,
    canBeHalf: Boolean,
    onResize: (ModuleSize) -> Unit
) = Column(modifier = Modifier.padding(bottom = BreuTheme.spacing.medium)) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        SectionTitle(cell.label())
        Note(size.label())
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)) {
        val entry = @Composable { label: Int, enabled: Boolean, next: ModuleSize ->
            Entry(stringResource(label), onClick = { onResize(next) }, fillsWidth = false, enabled = enabled)
        }
        entry(R.string.smaller, size.rows > minimumRows, size.oneLineLower(minimumRows))
        entry(R.string.larger, size.rows < PAGE_ROWS, size.oneLineTaller())
        if (size.width == ModuleWidth.Half) {
            entry(R.string.use_full_width, true, size.copy(width = ModuleWidth.Full))
        } else {
            entry(R.string.use_half_width, canBeHalf, size.copy(width = ModuleWidth.Half))
        }
    }
}

/** What screen readers offer on the module itself. */
@Composable
private fun steps(size: ModuleSize, minimumRows: Int, onResize: (ModuleSize) -> Unit): List<CustomAccessibilityAction> {
    val smaller = stringResource(R.string.smaller)
    val larger = stringResource(R.string.larger)
    return listOfNotNull(
        (larger to size.oneLineTaller()).takeIf { size.rows < PAGE_ROWS },
        (smaller to size.oneLineLower(minimumRows)).takeIf { size.rows > minimumRows }
    ).map { (label, next) ->
        CustomAccessibilityAction(label) {
            onResize(next)
            true
        }
    }
}

/**
 * @param saved the modules as they are saved, which gives the size they are drawn at.
 * @param shown the same ones with the places they would take now.
 */
@Composable
private fun PagePreview(
    saved: List<GridCell>,
    shown: List<GridCell>,
    grid: Grid,
    selectedId: String,
    actionsOf: @Composable (GridCell) -> List<CustomAccessibilityAction>,
    onSelect: (String) -> Unit,
    onDrag: (rows: Float) -> Unit,
    onDrop: () -> Unit,
    modifier: Modifier
) = BoxWithConstraints(
    // Room for the lines, and for the handle of the last module.
    modifier = modifier.fillMaxWidth().padding(top = BreuTheme.spacing.small, bottom = BreuTheme.spacing.large),
    contentAlignment = Alignment.TopCenter
) {
    val scale = minOf(1f, constraints.maxWidth / grid.width.toFloat(), constraints.maxHeight / grid.height.toFloat())
    val places = remember(shown, grid, scale) { grid.places(shown, scale) }
    val savedSizes = saved.associate { it.id to IntSize(grid.widthOf(it.size.width), grid.heightOf(it.size.rows)) }
    val density = LocalDensity.current
    val touch = LocalMinimumInteractiveComponentSize.current
    Box(with(density) { Modifier.size((grid.width * scale).toDp(), (grid.height * scale).toDp()) }) {
        shown.forEach { cell ->
            val place = places.getValue(cell.id)
            key(cell.id) {
                PreviewModule(
                    cell = cell,
                    contentSize = savedSizes.getValue(cell.id),
                    scale = scale,
                    selected = cell.id == selectedId,
                    actions = actionsOf(cell),
                    onSelect = { onSelect(cell.id) },
                    modifier =
                        Modifier
                            .offset { place.topLeft }
                            .size(with(density) { place.width.toDp() }, with(density) { place.height.toDp() })
                )
            }
        }
        val selected = places.getValue(selectedId)
        Handle(
            onDrag = { onDrag(it / (grid.row * scale)) },
            onDrop = onDrop,
            modifier =
                Modifier
                    .offset {
                        val half = touch.roundToPx() / 2
                        IntOffset(selected.center.x - half, selected.bottom - half)
                    }.size(touch)
        )
    }
}

@Composable
private fun PreviewModule(
    cell: GridCell,
    contentSize: IntSize,
    scale: Float,
    selected: Boolean,
    actions: List<CustomAccessibilityAction>,
    onSelect: () -> Unit,
    modifier: Modifier
) = Box(modifier = modifier) {
    val (instance, module) = cell.shown
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.module_and_size, cell.label(), cell.size.label())
    Box(modifier = Modifier.clipToBounds().scaled(contentSize, scale).clearAndSetSemantics {}) {
        BreuPreview {
            BreuModuleFrame {
                Box {
                    module.Content(instance.settings, Modifier.fillMaxWidth())
                    if (cell.isStack) {
                        StackMarks(cell.modules.size, current = cell.modules.indexOf(cell.shown), description = null)
                    }
                }
            }
        }
    }
    // Over the module, so that it gets no touches.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .requiredSize(maxWidth + BreuTheme.spacing.small, maxHeight + BreuTheme.spacing.small)
                    .selectable(selected = selected, onClick = onSelect)
                    .semantics {
                        contentDescription = description
                        customActions = actions
                    }
        )
        // How much room it takes, also where it is empty. It stays out of the content.
        Box(
            Modifier
                .offset(x = -BreuTheme.spacing.small)
                .width(if (selected) BreuTheme.spacing.extraSmall else BreuTheme.spacing.line)
                .fillMaxHeight()
                .background(if (selected) colors.onBackground else colors.outline)
        )
    }
}

/** Dragging it moves the bottom edge of the selected module. Screen readers have the buttons instead. */
@Composable
private fun Handle(onDrag: (Float) -> Unit, onDrop: () -> Unit, modifier: Modifier) = Box(
    modifier =
        modifier
            .testTag("resize handle")
            .draggable(
                state = rememberDraggableState(onDrag),
                orientation = Orientation.Vertical,
                onDragStopped = { onDrop() }
            ),
    contentAlignment = Alignment.Center
) {
    val colors = MaterialTheme.colorScheme
    Icon(
        painter = painterResource(R.drawable.ic_drag_handle),
        contentDescription = null,
        tint = colors.background,
        modifier = Modifier.background(colors.onBackground, BreuTheme.shapes.other)
    )
}

/** Measures at [size], as on the page, and draws it [scale] times as large from the top left corner. */
private fun Modifier.scaled(size: IntSize, scale: Float) = layout { measurable, constraints ->
    val content = measurable.measure(
        Constraints(minWidth = size.width, maxWidth = size.width, maxHeight = size.height)
    )
    layout(constraints.maxWidth, constraints.maxHeight) {
        content.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** Where each module goes, [scale] times as large as on the page. */
private fun Grid.places(cells: List<GridCell>, scale: Float): Map<String, IntRect> = buildMap {
    var rowsAbove = 0
    cells.lines().forEach { line ->
        line.forEachIndexed { index, cell ->
            val width = widthOf(cell.size.width)
            val left = (index * (this@places.width - width) * scale).roundToInt()
            val top = (rowsAbove * row * scale).roundToInt()
            val size = IntSize((width * scale).roundToInt(), (heightOf(cell.size.rows) * scale).roundToInt())
            put(cell.id, IntRect(IntOffset(left, top), size))
        }
        rowsAbove += line.rows
    }
}

/** The next whole line. A button moves the edge by a line, and a finger by a row. */
private fun ModuleSize.oneLineTaller() = copy(rows = ((rows / LINE_ROWS + 1) * LINE_ROWS).coerceAtMost(PAGE_ROWS))

private fun ModuleSize.oneLineLower(minimumRows: Int) =
    copy(rows = ((rows - 1) / LINE_ROWS * LINE_ROWS).coerceAtLeast(minimumRows))

@Composable
private fun ModuleSize.label() = pluralStringResource(
    if (width == ModuleWidth.Half) R.plurals.size_half_width else R.plurals.size_full_width,
    PAGE_ROWS,
    rows,
    PAGE_ROWS
)

/** The fewest rows the user can give the module, which a module that is already lower keeps. */
internal fun Grid.minimumRows(cell: GridCell, density: Density): Int {
    val content = with(density) { cell.smallestContents().maxOf { it.height.toPx() } }
    val needed = ceil((content + gap) / row).toInt()
    return maxOf(cell.sizes.minimum.rows, minOf(maxOf(needed, cell.minimumRows), cell.size.rows))
}

private fun Grid.fitsHalf(cell: GridCell, density: Density): Boolean {
    val content = with(density) { cell.smallestContents().maxOf { it.width.toPx() } }
    return cell.sizes.minimum.width == ModuleWidth.Half && content <= widthOf(ModuleWidth.Half)
}

private fun GridCell.smallestContents() = modules.map { (instance, module) ->
    module.smallestContent(instance.settings)
}

/** The size of the [selected] module of [page] while its edge is dragged and until the new one is saved. */
private class ResizeState(
    private val page: Page,
    private val registry: ModuleRegistry,
    private val selected: GridCell,
    private val minimumRows: Int
) {
    /** What is on screen, which never takes more rows than the page has. */
    var size by mutableStateOf(selected.size)
        private set

    val cells: List<GridCell>
        get() = if (size == selected.size) registry.cells(page) else registry.cells(page.resizing(selected.id, size))

    /** In rows, from where the edge was. */
    private var distance = 0f

    fun drag(rows: Float) {
        distance += rows
        show(wanted())
    }

    /** The size the finger asked for, also when the page has no room for it. */
    fun drop(): ModuleSize = wanted().also { distance = 0f }

    /** Shows [wanted], or the closest size to it that fits. */
    fun show(wanted: ModuleSize) {
        size = generateSequence(wanted) { it.copy(rows = it.rows - 1) }
            .takeWhile { it.rows >= minOf(wanted.rows, selected.size.rows) }
            .find { registry.rowsMissing(page.resizing(selected.id, it)) == 0 } ?: selected.size
    }

    fun reset() {
        size = selected.size
    }

    private fun wanted() = selected.size.copy(
        rows = (selected.size.rows + distance.roundToInt()).coerceIn(minimumRows, PAGE_ROWS)
    )
}
