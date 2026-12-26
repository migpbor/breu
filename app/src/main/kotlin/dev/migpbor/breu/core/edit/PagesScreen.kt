package dev.migpbor.breu.core.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PageLock
import dev.migpbor.breu.core.module.lockOf
import dev.migpbor.breu.core.nav.automaticLabel
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import kotlinx.coroutines.launch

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
    Column {
        Title(stringResource(R.string.pages), onDone)
        Note(stringResource(R.string.pages_hint))
    }
    Column {
        state.order.forEachIndexed { index, id ->
            val page = byId.getValue(id)
            val name = page.label(index)
            val lock = layout.lockOf(id)
            key(id) {
                EditRow(
                    name = name,
                    note = lock?.let { stringResource(it.reason) },
                    steps = listOf(-1, 1).filter { index + it in saved.indices },
                    onMove = {
                        state.move(id, it)
                        if (state.changed) onReorder(state.order, state::reset)
                    },
                    removeLabel = if (lock == null) stringResource(R.string.delete_page_named, name) else null,
                    onRemove = { onDelete(page) },
                    clickLabel = stringResource(R.string.rename_page),
                    onClick = { onRename(id) },
                    role = Role.Button,
                    nameMaxLines = 1
                )
            }
        }
    }
    Button(onClick = onAdd) { Text(stringResource(R.string.new_page)) }
}

private val PageLock.reason: Int
    @StringRes get() = when (this) {
        PageLock.LastPage -> R.string.last_page
        PageLock.LastAppAccess -> R.string.last_app_access_page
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
        Button(onClick = onDelete) { Text(stringResource(R.string.delete_page)) }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * The name of one page. As everywhere in edit mode, each change is saved at once, so leaving in any way keeps it.
 *
 * @param onRename receives the text as typed, which can be blank.
 */
@Composable
internal fun PageNameForm(page: Page, index: Int, onRename: (String) -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state = rememberTextFieldState(page.name.orEmpty())
    val currentOnRename by rememberUpdatedState(onRename)
    DisposableEffect(state) {
        var saved = state.text.toString()
        val save = {
            val typed = state.text.toString()
            if (typed != saved) {
                saved = typed
                currentOnRename(typed)
            }
        }
        val typing = scope.launch { snapshotFlow { state.text.toString() }.collect { save() } }
        onDispose {
            typing.cancel()
            // The last letters, when the screen closes before the flow sees them.
            save()
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    val description = stringResource(R.string.page_name)
    val colors = MaterialTheme.colorScheme

    Title(stringResource(R.string.rename_page), onDone)
    Column {
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = description },
            textStyle = BreuTheme.typography.body.copy(color = colors.onBackground),
            cursorBrush = SolidColor(colors.onBackground),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            onKeyboardAction = { onDone() },
            decorator = { field ->
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                            .padding(vertical = Spacing.small),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = page.automaticLabel(index),
                            style = BreuTheme.typography.body,
                            color = colors.onSurfaceVariant
                        )
                    }
                    field()
                }
            }
        )
        HorizontalDivider(thickness = Spacing.line, color = colors.outline)
    }
    Note(stringResource(R.string.page_name_hint))
}

@Composable
private fun Title(text: String, onDone: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        text = text,
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.weight(1f).semantics { heading() }
    )
    TextButton(onClick = onDone) { Text(stringResource(R.string.done)) }
}
