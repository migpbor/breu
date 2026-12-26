package dev.migpbor.breu.core.edit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.canRemove
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.core.module.reordering
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.DismissibleNote
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

@Composable
internal fun PageEditor(
    layout: Layout,
    pageIndex: Int,
    modules: List<PlacedModule>,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onAdd: () -> Unit,
    onConfigure: (instanceId: String) -> Unit,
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
            TextButton(onClick = onClose) { Text(stringResource(R.string.done)) }
        }
        Note(stringResource(if (modules.isEmpty()) R.string.edit_empty_page else R.string.edit_hint))
    }
    if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
    if (modules.isNotEmpty()) {
        ModuleRows(
            modules = modules,
            canRemove = layout::canRemove,
            onReorder = { ids, onFailed -> onChange({ it.reordering(page.id, ids) }, onFailed) },
            onRemove = { id -> onChange({ it.removing(id) }, {}) },
            onConfigure = onConfigure
        )
    }
    Column {
        Button(onClick = onAdd) { Text(stringResource(R.string.add_module)) }
        TextButton(onClick = onOpenPages) { Text(stringResource(R.string.pages)) }
        TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.launcher_settings)) }
    }
}

@Composable
private fun ModuleRows(
    modules: List<PlacedModule>,
    canRemove: (String) -> Boolean,
    onReorder: (ids: List<String>, onFailed: () -> Unit) -> Unit,
    onRemove: (String) -> Unit,
    onConfigure: (String) -> Unit
) {
    val saved = modules.map { it.instance.id }
    val heights = remember { mutableMapOf<String, Int>() }
    // Keeps the new order on screen after a drop, until the saved one replaces it.
    val state = remember(saved) { ReorderState(saved, heights) }
    val byId = modules.associateBy { it.instance.id }
    val save = { if (state.changed) onReorder(state.order, state::reset) }

    Column {
        state.order.forEachIndexed { index, id ->
            val placed = byId.getValue(id)
            key(id) {
                ModuleRow(
                    name = stringResource(placed.module.name),
                    dragged = state.dragged == id,
                    removable = canRemove(id),
                    steps = listOf(-1, 1).filter { index + it in saved.indices },
                    onDrag = { state.drag(id, it) },
                    onDrop = {
                        state.drop()
                        save()
                    },
                    onMove = {
                        state.move(id, it)
                        save()
                    },
                    onRemove = { onRemove(id) },
                    onConfigure = { onConfigure(id) },
                    modifier = Modifier.onSizeChanged { heights[id] = it.height }
                )
            }
        }
    }
}

/**
 * With large text the buttons go below the name, which would have no room beside them.
 *
 * @param steps where the module can go from here: -1 for up, 1 for down. Screen readers also offer them as actions on
 * the name.
 */
@Composable
private fun ModuleRow(
    name: String,
    dragged: Boolean,
    removable: Boolean,
    steps: List<Int>,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val touchSize = LocalMinimumInteractiveComponentSize.current
    val moves = steps.map { step ->
        CustomAccessibilityAction(stringResource(if (step < 0) R.string.move_up else R.string.move_down)) {
            onMove(step)
            true
        }
    }
    val buttons = @Composable {
        MoveButton(R.drawable.ic_move_up, stringResource(R.string.move_module_up, name), -1 in steps) { onMove(-1) }
        MoveButton(R.drawable.ic_move_down, stringResource(R.string.move_module_down, name), 1 in steps) { onMove(1) }
        if (removable) {
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.remove_module, name))
            }
        }
    }
    val buttonsBelow = LocalDensity.current.fontScale >= LARGE_TEXT
    Column(
        modifier = modifier.fillMaxWidth().background(if (dragged) colors.surfaceContainerHigh else Color.Transparent)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(touchSize)
                        .testTag("drag $name")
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
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClickLabel = stringResource(R.string.open_module_settings), onClick = onConfigure)
                        .semantics { customActions = moves }
                        .heightIn(min = touchSize)
                        .padding(vertical = Spacing.small),
                verticalArrangement = Arrangement.Center
            ) {
                Text(text = name, style = BreuTheme.typography.body)
                if (!removable) Note(stringResource(R.string.last_app_access))
            }
            if (!buttonsBelow) buttons()
        }
        if (buttonsBelow) Row(modifier = Modifier.align(Alignment.End)) { buttons() }
    }
}

/** Stays in its place, disabled, when the module cannot go further. */
@Composable
private fun MoveButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) =
    IconButton(onClick = onClick, enabled = enabled) { Icon(painterResource(icon), description) }

/** The font scale from which the name of a module needs the whole width. */
private const val LARGE_TEXT = 1.3f
