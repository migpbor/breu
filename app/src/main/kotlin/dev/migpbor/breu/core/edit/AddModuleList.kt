package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme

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

/**
 * Says that no module has room on the page, before the list of modules.
 *
 * @param onNewPage adds a page and opens it.
 * @param onChooseAnyway goes on to the list. What is chosen there asks for another module to become smaller.
 */
@Composable
internal fun FullPageQuestion(onNewPage: () -> Unit, onChooseAnyway: () -> Unit, onCancel: () -> Unit) {
    Column {
        ScreenTitle(stringResource(R.string.page_full))
        Text(text = stringResource(R.string.page_full_hint), style = BreuTheme.typography.body)
    }
    Column {
        BreuButton(onClick = onNewPage) { Text(stringResource(R.string.new_page)) }
        Entry(
            label = stringResource(R.string.add_here_anyway),
            onClick = onChooseAnyway,
            note = stringResource(R.string.add_here_anyway_note)
        )
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/** A module to choose, with what it is for. */
@Composable
internal fun ModuleEntry(module: BreuModule, onClick: () -> Unit) =
    Entry(stringResource(module.name), onClick, note = stringResource(module.description))
