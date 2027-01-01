package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.data.export.ExportResult
import dev.migpbor.breu.data.export.ExportedData
import dev.migpbor.breu.data.export.ImportCheck
import dev.migpbor.breu.data.export.ImportContents
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Goes back to the pages of a new install, and brings the ones from before back. Each asks first. Also saves what the user
 * made in a file, and puts what such a file has in the place of what is on the phone.
 *
 * @param exported how the last export ended, or null.
 * @param imported how the last import or its way back ended, or null.
 * @param fileToImport what the chosen file has, while it waits for the answer of the user, or null.
 */
@Composable
fun RestoreScreen(
    isDefaultLayout: Boolean,
    onRestoreLayout: () -> Unit,
    canUndoRestore: Boolean,
    onUndoRestore: () -> Unit,
    exported: ExportResult?,
    onExport: () -> Unit,
    imported: ImportResult?,
    onImport: () -> Unit,
    fileToImport: ImportContents?,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    canUndoImport: Boolean,
    onUndoImport: () -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var question by rememberSaveable { mutableStateOf<LayoutQuestion?>(null) }
    ScreenFrame(saveFailures, modifier) {
        if (fileToImport != null) {
            BackHandler(onBack = onCancelImport)
            ScreenColumn {
                ImportQuestionForm(fileToImport, losesOlder = canUndoImport, onConfirmImport, onCancelImport)
            }
            return@ScreenFrame
        }
        val asked = question
        if (asked != null) {
            BackHandler { question = null }
            ScreenColumn {
                LayoutQuestionForm(
                    question = asked,
                    losesOlder = asked == LayoutQuestion.Restore && canUndoRestore,
                    onConfirm = {
                        question = null
                        when (asked) {
                            LayoutQuestion.Restore -> onRestoreLayout()
                            LayoutQuestion.Undo -> onUndoRestore()
                            LayoutQuestion.UndoImport -> onUndoImport()
                        }
                    },
                    onCancel = { question = null }
                )
            }
            return@ScreenFrame
        }
        BackHandler(onBack = onClose)
        ScreenColumn {
            ScreenHeader(stringResource(R.string.restore), back = stringResource(R.string.settings), onClose)
            Column {
                Entry(
                    label = stringResource(R.string.restore_layout),
                    onClick = { question = LayoutQuestion.Restore },
                    enabled = !isDefaultLayout
                )
                if (canUndoRestore) {
                    Entry(
                        label = stringResource(R.string.undo_restore),
                        onClick = { question = LayoutQuestion.Undo },
                        note = stringResource(R.string.undo_restore_note)
                    )
                }
                Entry(
                    label = stringResource(R.string.export),
                    onClick = onExport,
                    note = stringResource(R.string.export_note)
                )
                ResultLine(exported?.inWords())
                Entry(
                    label = stringResource(R.string.import_file),
                    onClick = onImport,
                    note = stringResource(R.string.import_note)
                )
                if (canUndoImport) {
                    Entry(
                        label = stringResource(R.string.undo_import),
                        onClick = { question = LayoutQuestion.UndoImport },
                        note = stringResource(R.string.undo_import_note)
                    )
                }
                ResultLine(imported?.inWords())
            }
        }
    }
}

/** Always there, because screen readers only hear what changes inside a region that is already on screen. */
@Composable
private fun ResultLine(text: String?) = Box(
    modifier = Modifier.fillMaxWidth().heightIn(min = BreuTheme.spacing.line).semantics {
        liveRegion = LiveRegionMode.Polite
    }
) {
    if (text != null) {
        Text(
            text = text,
            style = BreuTheme.typography.body,
            modifier = Modifier.padding(vertical = BreuTheme.spacing.small)
        )
    }
}

@Composable
private fun ExportResult.inWords(): String = when (this) {
    ExportResult.Saved -> stringResource(R.string.export_saved)

    ExportResult.Cancelled -> stringResource(R.string.export_cancelled)

    ExportResult.NoPicker -> stringResource(R.string.export_no_picker)

    is ExportResult.NotSaved ->
        stringResource(if (isFileLeft) R.string.export_failed_file_left else R.string.export_failed)

    is ExportResult.Unreadable -> stringResource(R.string.export_unreadable, data.names())
}

@Composable
private fun ImportResult.inWords(): String = when (this) {
    ImportResult.Imported -> stringResource(R.string.import_done)

    ImportResult.Undone -> stringResource(R.string.undo_import_done)

    ImportResult.Cancelled -> stringResource(R.string.import_cancelled)

    ImportResult.NoPicker -> stringResource(R.string.import_no_picker)

    is ImportResult.BadFile -> stringResource(
        when (check) {
            ImportCheck.Newer -> R.string.import_newer
            ImportCheck.TooLarge -> R.string.import_too_large
            ImportCheck.NotOpened -> R.string.import_not_opened
            ImportCheck.Invalid, is ImportCheck.Valid -> R.string.import_invalid
        }
    )

    is ImportResult.Unreadable -> stringResource(R.string.import_unreadable, data.names())

    ImportResult.NothingKept -> stringResource(R.string.undo_import_gone)

    is ImportResult.NotSaved ->
        stringResource(if (isPutBack) R.string.import_failed else R.string.import_failed_halfway)
}

@Composable
private fun List<ExportedData>.names(): String = map { stringResource(it.label) }.joinToString()

private val ExportedData.label
    get() = when (this) {
        ExportedData.Layout -> R.string.export_layout
        ExportedData.CustomThemes -> R.string.export_custom_themes
        ExportedData.Favorites -> R.string.export_favorites
        ExportedData.LibraryOrder -> R.string.export_library_order
        ExportedData.Focus -> R.string.export_focus
        ExportedData.TasksAndNotes -> R.string.export_tasks_and_notes
    }

private enum class LayoutQuestion { Restore, Undo, UndoImport }

/** @param losesOlder whether a layout is already kept, which a new restore replaces. */
@Composable
private fun LayoutQuestionForm(
    question: LayoutQuestion,
    losesOlder: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    ScreenTitle(
        stringResource(
            when (question) {
                LayoutQuestion.Restore -> R.string.restore_layout_question
                LayoutQuestion.Undo -> R.string.undo_restore_question
                LayoutQuestion.UndoImport -> R.string.undo_import_question
            }
        )
    )
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        Text(
            text = stringResource(
                when (question) {
                    LayoutQuestion.Restore -> R.string.restore_layout_effect
                    LayoutQuestion.Undo -> R.string.undo_restore_effect
                    LayoutQuestion.UndoImport -> R.string.undo_import_effect
                }
            ),
            style = BreuTheme.typography.body
        )
        if (question == LayoutQuestion.Restore) {
            Note(stringResource(R.string.restore_layout_note))
            if (losesOlder) Note(stringResource(R.string.restore_layout_loses_older))
        }
    }
    Column {
        BreuButton(onClick = onConfirm) {
            Text(
                stringResource(
                    when (question) {
                        LayoutQuestion.Restore -> R.string.restore
                        LayoutQuestion.Undo -> R.string.undo_restore
                        LayoutQuestion.UndoImport -> R.string.undo_import
                    }
                )
            )
        }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/** @param losesOlder whether something is already kept from an older import, which this one replaces. */
@Composable
private fun ImportQuestionForm(file: ImportContents, losesOlder: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    ScreenTitle(stringResource(R.string.import_question))
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        Text(stringResource(R.string.import_effect), style = BreuTheme.typography.body)
        Column {
            file.inWords().forEach { Text(it, style = BreuTheme.typography.body) }
        }
        Note(stringResource(R.string.import_kept_note))
        if (file.pages != null) Note(stringResource(R.string.import_setup_note))
        if (losesOlder) Note(stringResource(R.string.import_loses_older))
    }
    Column {
        BreuButton(onClick = onConfirm) { Text(stringResource(R.string.import_file)) }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/** One line for each kind of data in the file. */
@Composable
private fun ImportContents.inWords(): List<String> = listOfNotNull(
    pages?.let { pluralStringResource(R.plurals.import_pages, it, it) },
    customThemes?.let { pluralStringResource(R.plurals.import_custom_themes, it, it) },
    if (hasFavorites) stringResource(R.string.import_favorites) else null,
    if (hasLibraryOrder) stringResource(R.string.import_library_order) else null,
    if (hasFocus) stringResource(R.string.import_focus) else null,
    tasks?.let { pluralStringResource(R.plurals.import_tasks, it, it) },
    lists?.let { pluralStringResource(R.plurals.import_lists, it, it) },
    notes?.let { pluralStringResource(R.plurals.import_notes, it, it) }
)
