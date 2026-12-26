package dev.migpbor.breu.core.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The pages [module] can move to: all of [pages] except the one it is on. */
@Composable
internal fun PageChoice(
    module: BreuModule,
    pages: List<Page>,
    currentPageId: String,
    onChoose: (pageId: String) -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.move_module, stringResource(module.name)),
            style = BreuTheme.typography.pageTitle,
            modifier = Modifier.semantics { heading() }
        )
        Note(stringResource(R.string.move_module_hint))
    }
    Column {
        pages.forEachIndexed { index, page ->
            if (page.id != currentPageId) PageRow(page.label(index)) { onChoose(page.id) }
        }
    }
}

@Composable
private fun PageRow(name: String, onClick: () -> Unit) = Box(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
            .padding(vertical = Spacing.small),
    contentAlignment = Alignment.CenterStart
) {
    Text(text = name, style = BreuTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
