package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.hasSettings
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.settings.SectionTitle
import dev.migpbor.breu.ui.settings.SettingOptions
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.settings.labelOf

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
 * @param shared the values that every module of the layout shares. Each one has a screen of its own, which
 * [onOpenShared] opens, because it is not only about this module.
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
    onOpenShared: (Setting.Choice) -> Unit = {},
    place: IntSize? = null,
    onChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit
) {
    val (instance, module) = placed
    ScreenTitle(stringResource(module.name))
    module.batteryNote?.let { Note(stringResource(it)) }
    if (!module.hasSettings) Note(stringResource(R.string.no_module_settings))
    module.settings.forEach { setting ->
        SettingControl(setting, instance.settings, onChange) {
            if (setting is Setting.Choice && place != null) module.noteOf(setting, instance.settings, place) else null
        }
    }
    if (module.sharedSettings.isNotEmpty()) {
        Column {
            module.sharedSettings.forEach {
                OpenEntry(stringResource(it.label), it.labelOf(shared[it]), onClick = { onOpenShared(it) })
            }
        }
    }
    val actions = listOfNotNull(
        module.setup?.let { it.name to onSetUp },
        onResize?.let { R.string.change_size to it },
        onMove?.let { R.string.move_to_page to it },
        onStack?.let { R.string.stack_here to it },
        onTakeOut?.let { R.string.take_out_of_stack to it }
    )
    if (actions.isEmpty()) return
    // Apart from the settings, because none of these is about how the module looks.
    Column {
        SectionTitle(stringResource(R.string.actions))
        actions.forEach { (label, onClick) -> Entry(stringResource(label), onClick) }
    }
}

/** @param noteOnPage what the module says about the choice on its page. */
@Composable
private fun SettingControl(
    setting: Setting<*>,
    values: ModuleSettings,
    onChange: (change: (ModuleSettings) -> ModuleSettings) -> Unit,
    noteOnPage: @Composable () -> String?
) = Column {
    when (setting) {
        is Setting.Toggle -> {
            Toggle(
                label = stringResource(setting.label),
                checked = values[setting],
                onChange = { value -> onChange { it.with(setting, value) } }
            )
            if (setting.batteryImpact) Note(stringResource(R.string.battery_note))
        }

        is Setting.Choice -> {
            SectionTitle(stringResource(setting.label))
            SettingOptions(setting, values[setting], noteOnPage()) { value -> onChange { it.with(setting, value) } }
        }
    }
}
