package dev.migpbor.breu.core.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** Every module that the user can add. The ones already on the page are here too, since a page can hold several of a kind. */
@Composable
internal fun AddModuleList(modules: List<BreuModule>, onAdd: (BreuModule) -> Unit) {
    Text(
        text = stringResource(R.string.add_module),
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.semantics { heading() }
    )
    Column {
        modules.forEach { module ->
            ChoiceRow(stringResource(module.name), stringResource(module.description)) { onAdd(module) }
        }
    }
}

/** One of several things to do, with a quiet line that explains it. */
@Composable
internal fun ChoiceRow(name: String, note: String, onClick: () -> Unit) = Column(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.small)
) {
    Text(text = name, style = BreuTheme.typography.body)
    Note(note)
}
