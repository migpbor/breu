package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.canDelete
import dev.migpbor.breu.core.nav.automaticLabel
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Every page, in order.
 *
 * @param onReorder saves the order, and calls the second argument if it could not be saved.
 */
@Composable
internal fun PageList(
    layout: Layout,
    onReorder: (ids: List<String>, onFailed: () -> Unit) -> Unit,
    onRename: (pageId: String) -> Unit,
    onDelete: (Page) -> Unit,
    onAdd: () -> Unit,
    onDone: () -> Unit
) {
    val saved = layout.pages.map { it.id }
    // Keeps the new order on screen after a move, until the saved one replaces it.
    val state = remember(saved) { ReorderState(saved, heights = emptyMap()) }
    val byId = layout.pages.associateBy { it.id }
    val startId = layout.pages.getOrNull(layout.startIndex)?.id
    Column {
        Title(stringResource(R.string.pages), onDone)
        Note(stringResource(R.string.pages_hint))
    }
    Column {
        state.order.forEachIndexed { index, id ->
            val page = byId.getValue(id)
            val name = page.label(index)
            val deletable = layout.canDelete(id)
            key(id) {
                EditRow(
                    name = name,
                    note = when {
                        !deletable -> stringResource(R.string.last_page)
                        id == startId -> stringResource(R.string.start_page)
                        else -> null
                    },
                    steps = listOf(-1, 1).filter { index + it in saved.indices },
                    onMove = {
                        state.move(id, it)
                        if (state.changed) onReorder(state.order, state::reset)
                    },
                    removeLabel = if (deletable) stringResource(R.string.delete_page_named, name) else null,
                    onRemove = { onDelete(page) },
                    clickLabel = stringResource(R.string.rename_page),
                    onClick = { onRename(id) },
                    role = Role.Button,
                    nameMaxLines = 1
                )
            }
        }
    }
    BreuButton(onClick = onAdd) { Text(stringResource(R.string.new_page)) }
}

/**
 * Asks before deleting a page with modules, since it cannot be undone.
 *
 * @param unknownModules how many of the modules this version does not have. The user never saw them on the page.
 */
@Composable
internal fun DeletePageQuestion(
    page: Page,
    index: Int,
    unknownModules: Int,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    val count = page.modules.size
    Text(
        text = stringResource(R.string.delete_page_question, page.label(index)),
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.semantics { heading() }
    )
    Column {
        Text(
            text = pluralStringResource(R.plurals.delete_page_modules, count, count),
            style = BreuTheme.typography.body
        )
        if (unknownModules > 0) Note(stringResource(R.string.modules_of_later_version, unknownModules))
    }
    Column {
        BreuButton(onClick = onDelete) { Text(stringResource(R.string.delete_page)) }
        BreuTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * The name of one page, and whether Home opens it. As everywhere in edit mode, each change is saved at once, so leaving in any way keeps it.
 *
 * @param onRename receives the text as typed, which can be blank.
 * @param onStart makes this the start page, or null when it already is.
 */
@Composable
internal fun PageNameForm(
    page: Page,
    index: Int,
    onRename: (String) -> Unit,
    onStart: (() -> Unit)?,
    onDone: () -> Unit
) {
    Title(stringResource(R.string.rename_page), onDone)
    NameField(
        name = page.name.orEmpty(),
        automaticName = page.automaticLabel(index),
        description = stringResource(R.string.page_name),
        startsFocused = true,
        onRename = onRename,
        onDone = onDone
    )
    Note(stringResource(R.string.page_name_hint))
    if (onStart == null) {
        Note(stringResource(R.string.is_start_page))
    } else {
        BreuTextButton(onClick = onStart) { Text(stringResource(R.string.make_start_page)) }
    }
}

@Composable
internal fun Title(text: String, onDone: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        text = text,
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.weight(1f).semantics { heading() }
    )
    BreuTextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
}
