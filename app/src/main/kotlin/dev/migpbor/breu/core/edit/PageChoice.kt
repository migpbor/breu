package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.ScreenTitle

/** The pages the place [name] can move to: all of [pages] except the one it is on. */
@Composable
internal fun PageChoice(name: String, pages: List<Page>, currentPageId: String, onChoose: (pageId: String) -> Unit) {
    Column {
        ScreenTitle(stringResource(R.string.move_module, name))
        Note(stringResource(R.string.move_module_hint))
    }
    Column {
        pages.forEachIndexed { index, page ->
            if (page.id != currentPageId) Entry(page.label(index), onClick = { onChoose(page.id) }, maxLines = 1)
        }
    }
}
