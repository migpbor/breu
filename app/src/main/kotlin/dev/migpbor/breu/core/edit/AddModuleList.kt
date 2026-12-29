package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.ScreenTitle

/** Every module that the user can add. The ones already on the page are here too, since a page can hold several of a kind. */
@Composable
internal fun AddModuleList(modules: List<BreuModule>, onAdd: (BreuModule) -> Unit) {
    ScreenTitle(stringResource(R.string.add_module))
    Column {
        modules.forEach { module ->
            ModuleEntry(module) { onAdd(module) }
        }
    }
}

/** A module to choose, with what it is for. */
@Composable
internal fun ModuleEntry(module: BreuModule, onClick: () -> Unit) =
    Entry(stringResource(module.name), onClick, note = stringResource(module.description))
