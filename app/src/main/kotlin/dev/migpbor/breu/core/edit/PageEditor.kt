package dev.migpbor.breu.core.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.DismissibleNote
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * The modules of one page, and what can be done with all of them.
 *
 * @param back the name of the screen that [onClose] goes to.
 * @param freeRows how many rows a new module can take, or null when none has room.
 * @param onOpenPages null where the pages are the way back, as [onOpenSettings] for the settings of Breu.
 */
@Composable
internal fun PageEditor(
    layout: Layout,
    pageIndex: Int,
    cells: List<GridCell>,
    back: String,
    freeRows: Int?,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    onRemove: (instanceId: String, name: String) -> Unit,
    onPlace: (Placement, onFailed: () -> Unit) -> Unit,
    onResize: () -> Unit,
    onAdd: () -> Unit,
    onConfigure: (GridCell) -> Unit,
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit,
    onOpenPages: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onClose: () -> Unit
) {
    val page = layout.pages[pageIndex]
    val name = page.label(pageIndex)
    ScreenHeader(
        title = name,
        back = back,
        onBack = onClose,
        maxLines = 2,
        description = stringResource(R.string.edit_page_title, name),
        onDone = onClose
    )
    if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
    if (cells.isEmpty()) {
        Note(stringResource(R.string.edit_empty_page))
    } else {
        // The line is bright beside the module that also matters most on the page.
        val focus = cells.find { it.shown.module.asksToStartOpen }
        OrderedRows(
            rows = cells.map { cell ->
                // The modules of a stack are removed one by one, so that no tap removes them all.
                if (cell.isStack) {
                    OrderedRow(cell.id, cell.label(), stringResource(R.string.stack), cell == focus, removable = false)
                } else {
                    cell.shown.row(onSetupEntry).copy(inFocus = cell == focus)
                }
            },
            onReorder = { id, ids, onFailed -> onPlace(Placement.Reorder(id, page.id, ids), onFailed) },
            onRemove = onRemove,
            onOpen = { id -> cells.find { it.id == id }?.let(onConfigure) }
        )
    }
    Column {
        OpenEntry(
            label = stringResource(R.string.add_module),
            value = if (freeRows == null) {
                stringResource(R.string.page_full)
            } else {
                pluralStringResource(R.plurals.free_rows, freeRows, freeRows)
            },
            onClick = onAdd
        )
        if (cells.isNotEmpty()) OpenEntry(stringResource(R.string.resize_modules), value = null, onResize)
        if (onOpenPages != null) OpenEntry(stringResource(R.string.pages), value = null, onOpenPages)
        if (onOpenSettings != null) {
            OpenEntry(stringResource(R.string.launcher_settings), value = null, onOpenSettings)
        }
    }
    if (cells.isNotEmpty()) Note(stringResource(R.string.edit_hint))
}

/** With what is chosen for the module below its name. */
@Composable
internal fun PlacedModule.row(onSetupEntry: (ModuleInstance, SetupEntry) -> Unit) = OrderedRow(
    id = instance.id,
    name = stringResource(module.name),
    note = module.valueOf(instance.settings),
    entries = entries(onSetupEntry)
)

/**
 * @param inFocus whether the line of the page is bright beside it.
 * @param entries what else the row leads to, as buttons below the name.
 */
internal data class OrderedRow(
    val id: String,
    val name: String,
    val note: String? = null,
    val inFocus: Boolean = false,
    val removable: Boolean = true,
    val entries: List<RowEntry> = emptyList()
)

internal class RowEntry(@param:StringRes val label: Int, val onClick: () -> Unit)

/** The same ones that the menu of the module has on the page. */
internal fun PlacedModule.entries(onOpen: (ModuleInstance, SetupEntry) -> Unit): List<RowEntry> =
    module.setup?.entries.orEmpty().map { RowEntry(it.label) { onOpen(instance, it) } }

/** The places of a page or the modules of a stack, which the user puts in order by holding and dragging or with buttons. */
@Composable
internal fun OrderedRows(
    rows: List<OrderedRow>,
    onReorder: (movedId: String, ids: List<String>, onFailed: () -> Unit) -> Unit,
    onRemove: (id: String, name: String) -> Unit,
    onOpen: (String) -> Unit
) {
    val saved = rows.map { it.id }
    val heights = remember { mutableMapOf<String, Int>() }
    // Keeps the new order on screen after a drop, until the saved one replaces it.
    val state = remember(saved) { ReorderState(saved, heights) }
    val byId = rows.associateBy { it.id }
    val save = { id: String -> if (state.changed) onReorder(id, state.order, state::reset) }

    Column {
        state.order.forEachIndexed { index, id ->
            val row = byId.getValue(id)
            key(id) {
                EditedRow(
                    row = row,
                    dragged = state.dragged == id,
                    steps = listOf(-1, 1).filter { index + it in saved.indices },
                    onDrag = { state.drag(id, it) },
                    onDrop = {
                        state.drop()
                        save(id)
                    },
                    onMove = {
                        state.move(id, it)
                        save(id)
                    },
                    onRemove = { onRemove(id, row.name) },
                    onOpen = { onOpen(id) },
                    modifier = Modifier.onSizeChanged { heights[id] = it.height }
                )
            }
        }
    }
}

@Composable
private fun EditedRow(
    row: OrderedRow,
    dragged: Boolean,
    steps: List<Int>,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.mattersNow(MattersNow.Focus.takeIf { row.inFocus }).background(
            color = if (dragged) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
            shape = BreuTheme.shapes.other
        )
    ) {
        EditRow(
            name = row.name,
            note = row.note,
            steps = steps,
            onMove = onMove,
            removeLabel = if (row.removable) stringResource(R.string.remove_module, row.name) else null,
            onRemove = onRemove,
            clickLabel = stringResource(R.string.open_module_settings),
            onClick = onOpen,
            nameModifier = Modifier.testTag("drag ${row.name}").heldAndDragged(onDrag, onDrop)
        )
        if (row.entries.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)) {
                row.entries.forEach { Entry(stringResource(it.label), it.onClick, fillsWidth = false) }
            }
        }
    }
}

/** Holding the row takes it, with the same vibration as a menu. The finger then moves it and does nothing else. */
@Composable
private fun Modifier.heldAndDragged(onDrag: (Float) -> Unit, onDrop: () -> Unit): Modifier {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    return pointerInput(haptics) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnDrag(0f)
            },
            onDragEnd = { currentOnDrop() },
            onDragCancel = { currentOnDrop() },
            onDrag = { change, distance ->
                change.consume()
                currentOnDrag(distance.y)
            }
        )
    }
}
