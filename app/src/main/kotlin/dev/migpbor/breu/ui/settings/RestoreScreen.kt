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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.data.export.ExportResult
import dev.migpbor.breu.data.export.ExportedData
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Goes back to the pages of a new install, and brings the ones from before back. Each asks first. Also saves what the user
 * made in a file.
 *
 * @param exported how the last export ended, or null.
 */
@Composable
fun RestoreScreen(
    isDefaultLayout: Boolean,
    onRestoreLayout: () -> Unit,
    canUndoRestore: Boolean,
    onUndoRestore: () -> Unit,
    exported: ExportResult?,
    onExport: () -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var question by rememberSaveable { mutableStateOf<LayoutQuestion?>(null) }
    ScreenFrame(saveFailures, modifier) {
        val asked = question
        if (asked != null) {
            BackHandler { question = null }
            ScreenColumn {
                LayoutQuestionForm(
                    question = asked,
                    losesOlder = canUndoRestore,
                    onConfirm = {
                        question = null
                        if (asked == LayoutQuestion.Restore) onRestoreLayout() else onUndoRestore()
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
                ExportResultLine(exported)
            }
        }
    }
}

/** Always there, because screen readers only hear what changes inside a region that is already on screen. */
@Composable
private fun ExportResultLine(result: ExportResult?) = Box(
    modifier = Modifier.fillMaxWidth().heightIn(min = BreuTheme.spacing.line).semantics {
        liveRegion = LiveRegionMode.Polite
    }
) {
    if (result != null) {
        Text(
            text = result.inWords(),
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

    is ExportResult.Unreadable -> {
        val names = data.map { stringResource(it.label) }
        stringResource(R.string.export_unreadable, names.joinToString())
    }
}

private val ExportedData.label
    get() = when (this) {
        ExportedData.Layout -> R.string.export_layout
        ExportedData.Favorites -> R.string.export_favorites
        ExportedData.LibraryOrder -> R.string.export_library_order
        ExportedData.TasksAndNotes -> R.string.export_tasks_and_notes
    }

private enum class LayoutQuestion { Restore, Undo }

/** @param losesOlder whether a layout is already kept, which a new restore replaces. */
@Composable
private fun LayoutQuestionForm(
    question: LayoutQuestion,
    losesOlder: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val restoring = question == LayoutQuestion.Restore
    ScreenTitle(
        stringResource(if (restoring) R.string.restore_layout_question else R.string.undo_restore_question)
    )
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        Text(
            text = stringResource(if (restoring) R.string.restore_layout_effect else R.string.undo_restore_effect),
            style = BreuTheme.typography.body
        )
        if (restoring) {
            Note(stringResource(R.string.restore_layout_note))
            if (losesOlder) Note(stringResource(R.string.restore_layout_loses_older))
        }
    }
    Column {
        BreuButton(onClick = onConfirm) {
            Text(stringResource(if (restoring) R.string.restore else R.string.undo_restore))
        }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}
