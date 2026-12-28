package dev.migpbor.breu.core.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.DismissibleNote
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

@Composable
internal fun PageEditor(
    layout: Layout,
    pageIndex: Int,
    cells: List<GridCell>,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onPlace: (Placement, onFailed: () -> Unit) -> Unit,
    onResize: () -> Unit,
    onAdd: () -> Unit,
    onConfigure: (GridCell) -> Unit,
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit,
    onOpenPages: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit
) {
    val page = layout.pages[pageIndex]
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.edit_page_title, page.label(pageIndex)),
                style = BreuTheme.typography.pageTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            BreuTextButton(onClick = onClose) { Text(stringResource(R.string.done)) }
        }
        Note(stringResource(if (cells.isEmpty()) R.string.edit_empty_page else R.string.edit_hint))
    }
    if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
    if (cells.isNotEmpty()) {
        OrderedRows(
            rows = cells.map { cell ->
                val note = if (cell.isStack) stringResource(R.string.stack) else null
                // Its modules are removed one by one, so that no tap removes them all.
                val entries = if (cell.isStack) emptyList() else cell.shown.entries(onSetupEntry)
                OrderedRow(cell.id, cell.label(), note, removable = !cell.isStack, entries = entries)
            },
            onReorder = { id, ids, onFailed -> onPlace(Placement.Reorder(id, page.id, ids), onFailed) },
            onRemove = { id -> onChange({ it.removing(id) }, {}) },
            onOpen = { id -> cells.find { it.id == id }?.let(onConfigure) }
        )
    }
    Column {
        BreuButton(onClick = onAdd) { Text(stringResource(R.string.add_module)) }
        if (cells.isNotEmpty()) {
            BreuTextButton(onClick = onResize) { Text(stringResource(R.string.resize_modules)) }
        }
        BreuTextButton(onClick = onOpenPages) { Text(stringResource(R.string.pages)) }
        BreuTextButton(onClick = onOpenSettings) { Text(stringResource(R.string.launcher_settings)) }
    }
}

/** @param entries what else the row leads to, as buttons below the name. */
internal data class OrderedRow(
    val id: String,
    val name: String,
    val note: String? = null,
    val removable: Boolean = true,
    val entries: List<RowEntry> = emptyList()
)

internal class RowEntry(@param:StringRes val label: Int, val onClick: () -> Unit)

/** The same ones that the menu of the module has on the page. */
internal fun PlacedModule.entries(onOpen: (ModuleInstance, SetupEntry) -> Unit): List<RowEntry> =
    module.setup?.entries.orEmpty().map { RowEntry(it.label) { onOpen(instance, it) } }

/** The places of a page or the modules of a stack, which the user puts in order by dragging or with buttons. */
@Composable
internal fun OrderedRows(
    rows: List<OrderedRow>,
    onReorder: (movedId: String, ids: List<String>, onFailed: () -> Unit) -> Unit,
    onRemove: (String) -> Unit,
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
                    onRemove = { onRemove(id) },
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
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.background(
            color = if (dragged) colors.surfaceContainerHigh else Color.Transparent,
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
            onClick = onOpen
        ) {
            Box(
                modifier =
                    Modifier
                        .size(LocalMinimumInteractiveComponentSize.current)
                        .testTag("drag ${row.name}")
                        .draggable(
                            state = rememberDraggableState(onDrag),
                            orientation = Orientation.Vertical,
                            onDragStopped = { onDrop() }
                        ),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_drag_handle),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant
                )
            }
        }
        if (row.entries.isNotEmpty()) {
            // Below the name, which starts after the handle.
            FlowRow(Modifier.padding(start = LocalMinimumInteractiveComponentSize.current)) {
                row.entries.forEach { BreuTextButton(onClick = it.onClick) { Text(stringResource(it.label)) } }
            }
        }
    }
}
