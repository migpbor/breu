package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.ContentPosition

/**
 * The setting of a module whose content the user can move to another side, as [BreuModule.position]. The [key] and the
 * ids of the options are saved in the layout, so they must never change once released.
 */
fun positionSetting(key: String) = Setting.Choice(
    key = key,
    label = R.string.position,
    default = PositionOptions.first().id,
    batteryImpact = false,
    options = PositionOptions
)

/** The values of [BreuModule.sharedSettings], for the modules on screen. */
val LocalSharedSettings = staticCompositionLocalOf { ModuleSettings() }

/** What the user chose for this setting of [positionSetting]. */
@Composable
internal fun Setting.Choice.position(): ContentPosition = LocalSharedSettings.current.positionOf(this)

internal fun ModuleSettings.positionOf(setting: Setting.Choice): ContentPosition =
    ContentPosition.entries[setting.options.indexOfFirst { it.id == this[setting] }]

/** One for each [ContentPosition], in the same order. */
private val PositionOptions = listOf(
    Setting.Option(id = "left", R.string.position_left),
    Setting.Option(id = "center", R.string.position_center),
    Setting.Option(id = "right", R.string.position_right)
)
