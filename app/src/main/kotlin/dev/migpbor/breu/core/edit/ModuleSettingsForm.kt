package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.hasSettings
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.Option
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * The settings of one placed module, drawn from its schema.
 *
 * @param onSetUp starts the module's setup, which only some modules have.
 * The next ones are null where they do not apply, which hides their button.
 *
 * @param onResize opens the page to change the size of the module.
 * @param onMove opens the choice of another page.
 * @param onStack opens the choice of a module to share the place of this one.
 * @param onTakeOut gives the module a place of its own again.
 * @param place how large the module is on its page, in pixels.
 * @param shared the values that every module of the layout shares, which [onSharedChange] changes.
 */
@Composable
internal fun ModuleSettingsForm(
    placed: PlacedModule,
    onSetUp: () -> Unit,
    onResize: (() -> Unit)?,
    onMove: (() -> Unit)?,
    onStack: (() -> Unit)? = null,
    onTakeOut: (() -> Unit)? = null,
    shared: ModuleSettings = ModuleSettings(),
    onSharedChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit = {},
    place: IntSize? = null,
    onChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit
) {
    val (instance, module) = placed
    Text(
        text = stringResource(module.name),
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.semantics { heading() }
    )
    module.batteryNote?.let { Note(stringResource(it)) }
    if (!module.hasSettings) Note(stringResource(R.string.no_module_settings))
    module.settings.forEach { setting ->
        SettingControl(setting, instance.settings, onChange) {
            if (setting is Setting.Choice && place != null) module.noteOf(setting, instance.settings, place) else null
        }
    }
    module.sharedSettings.forEach { SettingControl(it, shared, onSharedChange) }
    module.setup?.let { BreuTextButton(onClick = onSetUp) { Text(stringResource(it.name)) } }
    if (onResize != null) BreuTextButton(onClick = onResize) { Text(stringResource(R.string.change_size)) }
    if (onMove != null) BreuTextButton(onClick = onMove) { Text(stringResource(R.string.move_to_page)) }
    if (onStack != null) BreuTextButton(onClick = onStack) { Text(stringResource(R.string.stack_here)) }
    if (onTakeOut != null) BreuTextButton(onClick = onTakeOut) { Text(stringResource(R.string.take_out_of_stack)) }
}

/**
 * @param values where the value of the [setting] is.
 * @param noteOnPage what the module says about the choice on its page.
 */
@Composable
private fun SettingControl(
    setting: Setting<*>,
    values: ModuleSettings,
    onChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit,
    noteOnPage: @Composable () -> String? = { null }
) = Column {
    when (setting) {
        is Setting.Toggle -> Toggle(
            label = stringResource(setting.label),
            checked = values[setting],
            onChange = { value -> onChange { it.with(setting, value) } }
        )

        is Setting.Choice -> Choice(
            setting = setting,
            selected = values[setting],
            noteOnPage = noteOnPage(),
            onSelect = { value -> onChange { it.with(setting, value) } }
        )
    }
    if (setting.batteryImpact) Note(stringResource(R.string.battery_note))
}

@Composable
private fun Choice(setting: Setting.Choice, selected: String, noteOnPage: String?, onSelect: (String) -> Unit) {
    Text(
        text = stringResource(setting.label),
        style = BreuTheme.typography.sectionTitle,
        modifier = Modifier.semantics { heading() }
    )
    setting.note?.let { Note(stringResource(it)) }
    noteOnPage?.let { Note(it) }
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
