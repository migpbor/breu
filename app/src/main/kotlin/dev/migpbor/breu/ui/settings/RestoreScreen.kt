package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme

/** Goes back to the pages of a new install, and brings the ones from before back. Each asks first. */
@Composable
fun RestoreScreen(
    isDefaultLayout: Boolean,
    onRestoreLayout: () -> Unit,
    canUndoRestore: Boolean,
    onUndoRestore: () -> Unit,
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
            }
        }
    }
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
