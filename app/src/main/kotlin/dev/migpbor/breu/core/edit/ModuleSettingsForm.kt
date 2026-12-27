package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * The settings of one placed module, drawn from its schema.
 *
 * @param onSetUp starts the module's setup, which only some modules have.
 * @param onResize opens the page to change the size of the module.
 * @param onMove opens the choice of another page; null when there is no other, which hides the button.
 */
@Composable
internal fun ModuleSettingsForm(
    placed: PlacedModule,
    onSetUp: () -> Unit,
    onResize: () -> Unit,
    onMove: (() -> Unit)?,
    onChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit
) {
    val (instance, module) = placed
    Text(
        text = stringResource(module.name),
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.semantics { heading() }
    )
    module.batteryNote?.let { Note(stringResource(it)) }
    if (module.settings.isEmpty() && module.setup == null) Note(stringResource(R.string.no_module_settings))
    module.settings.forEach { setting ->
        Column {
            when (setting) {
                is Setting.Toggle -> Toggle(
                    label = stringResource(setting.label),
                    checked = instance.settings[setting],
                    onChange = { value -> onChange { it.with(setting, value) } }
                )

                is Setting.Choice -> Choice(
                    setting = setting,
                    selected = instance.settings[setting],
                    onSelect = { value -> onChange { it.with(setting, value) } }
                )
            }
            if (setting.batteryImpact) Note(stringResource(R.string.battery_note))
        }
    }
    module.setup?.let { TextButton(onClick = onSetUp) { Text(stringResource(it.name)) } }
    TextButton(onClick = onResize) { Text(stringResource(R.string.change_size)) }
    if (onMove != null) TextButton(onClick = onMove) { Text(stringResource(R.string.move_to_page)) }
}

@Composable
private fun Choice(setting: Setting.Choice, selected: String, onSelect: (String) -> Unit) {
    Text(
        text = stringResource(setting.label),
        style = BreuTheme.typography.sectionTitle,
        modifier = Modifier.semantics { heading() }
    )
    Column(modifier = Modifier.selectableGroup()) {
        setting.options.forEach { option ->
            Option(
                label = stringResource(option.label),
                selected = option.id == selected,
                onSelect = { onSelect(option.id) }
            )
        }
    }
}
