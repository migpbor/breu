package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * The modules of one stack: their order, which one is visible, and what the whole place can do.
 *
 * @param onShow makes a module the visible one, as a swipe on the page does.
 * @param onStack opens the choice of one more module; null when the stack is full, which hides the button.
 * @param onMove opens the choice of another page; null when there is no other.
 */
@Composable
internal fun StackEditor(
    cell: GridCell,
    onReorder: (ids: List<String>, onFailed: () -> Unit) -> Unit,
    onRemove: (instanceId: String) -> Unit,
    onConfigure: (instanceId: String) -> Unit,
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit,
    onShow: (instanceId: String) -> Unit,
    onStack: (() -> Unit)?,
    onResize: () -> Unit,
    onMove: (() -> Unit)?
) {
    Column {
        Text(
            text = stringResource(R.string.stack),
            style = BreuTheme.typography.pageTitle,
            modifier = Modifier.semantics { heading() }
        )
        Note(stringResource(R.string.stack_hint))
    }
    OrderedRows(
        rows = cell.modules.map {
            OrderedRow(it.instance.id, stringResource(it.module.name), entries = it.entries(onSetupEntry))
        },
        onReorder = { _, ids, onFailed -> onReorder(ids, onFailed) },
        onRemove = onRemove,
        onOpen = onConfigure
    )
    Column {
        val index = cell.modules.indexOf(cell.shown)
        val position =
            stringResource(
                R.string.stack_position,
                stringResource(cell.shown.module.name),
                index + 1,
                cell.modules.size
            )
        Text(
            text = stringResource(R.string.showing_module, position),
            style = BreuTheme.typography.body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        FlowRow {
            listOf(R.string.previous_module to -1, R.string.next_module to 1).forEach { (label, step) ->
                val target = cell.modules.getOrNull(index + step)
                BreuTextButton(onClick = { target?.let { onShow(it.instance.id) } }, enabled = target != null) {
                    Text(stringResource(label))
                }
            }
        }
    }
    Column {
        if (onStack != null) BreuTextButton(onClick = onStack) { Text(stringResource(R.string.stack_here)) }
        BreuTextButton(onClick = onResize) { Text(stringResource(R.string.change_size)) }
        if (onMove != null) BreuTextButton(onClick = onMove) { Text(stringResource(R.string.move_to_page)) }
    }
}

/**
 * What can share the place [name]: a module that is alone [onPage], which keeps its settings, or a new one.
 */
@Composable
internal fun StackChoice(
    name: String,
    onPage: List<PlacedModule>,
    modules: List<BreuModule>,
    onStack: (instanceId: String) -> Unit,
    onAdd: (BreuModule) -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.stack_with, name),
            style = BreuTheme.typography.pageTitle,
            modifier = Modifier.semantics { heading() }
        )
        Note(stringResource(R.string.stack_with_hint))
    }
    if (onPage.isNotEmpty()) {
        Column {
            SectionTitle(stringResource(R.string.modules_on_page))
            onPage.forEach { (instance, module) ->
                ChoiceRow(stringResource(module.name), stringResource(module.description)) { onStack(instance.id) }
            }
        }
    }
    Column {
        SectionTitle(stringResource(R.string.new_modules))
        modules.forEach { module ->
            ChoiceRow(stringResource(module.name), stringResource(module.description)) { onAdd(module) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(
    text = text,
    style = BreuTheme.typography.sectionTitle,
    modifier = Modifier.semantics { heading() }
)
