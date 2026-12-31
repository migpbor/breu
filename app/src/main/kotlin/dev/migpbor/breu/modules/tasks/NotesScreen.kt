package dev.migpbor.breu.modules.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.rememberSaves
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.NewNote
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.ScreenTopLine
import dev.migpbor.breu.ui.theme.BreuTheme

/** What one step of the [NotesScreen] is for. The names are saved with the state of the launcher. */
internal enum class NotesStepKind { Note, New, Delete, All }

/** @param id of the note that it is about, or 0 for the new one. */
internal data class NotesStep(val kind: NotesStepKind, val id: Long = 0) {
    fun toText() = "${kind.name} $id"

    companion object {
        /** Null for a text of another version. */
        fun of(text: String): NotesStep? {
            val parts = text.split(' ')
            val kind = NotesStepKind.entries.find { it.name == parts[0] } ?: return null
            return NotesStep(kind, parts.getOrNull(1)?.toLongOrNull() ?: 0)
        }
    }
}

/**
 * One note, which is read and written in the same place, the question before it is deleted, and every note. What the
 * user types is saved at once.
 *
 * Its steps are texts of a [NotesStep], and the page says which one is the first.
 */
internal class NotesScreen(private val tasks: TasksSource, private val shown: LastKnown<DataResult<List<Note>>>) :
    ModuleScreen {
    /** Each step has its own. */
    @Composable
    override fun title(about: String): String? = null

    @Composable
    override fun Content(about: String, settings: ModuleSettings, onClose: () -> Unit, modifier: Modifier) {
        val notes = shown.value()
        val saves = rememberSaves()
        val new = rememberSaveable(saver = NewNoteSaver) { NewNote() }
        var steps by rememberSaveable { mutableStateOf(listOf(about)) }
        // The note that is on screen, which stays there when the notes cannot be read any more.
        var written by rememberSaveable { mutableStateOf<String?>(null) }
        // What is typed in a step, and where it is scrolled to, waits there while a later one is open.
        val states = rememberSaveableStateHolder()
        val back = {
            if (steps.size == 1) {
                onClose()
            } else {
                states.removeState(steps.last())
                steps = steps.dropLast(1)
            }
        }
        BackHandler(enabled = steps.size > 1, onBack = back)
        if (notes == null) {
            ScreenColumn { ScreenTopLine(stringResource(R.string.back), onClose) }
            return
        }
        val newest = remember(notes) { notes.newestFirst }
        // Without the ones about a note that was deleted.
        val there = steps.filter { text ->
            val step = NotesStep.of(text)
            when {
                step == null -> false
                step.kind == NotesStepKind.All || notes == DataResult.Invalid -> true
                step.id == 0L -> !new.isDeleted
                else -> newest.any { it.id == step.id }
            }
        }
        LaunchedEffect(there) {
            (steps - there.toSet()).forEach(states::removeState)
            if (there.isEmpty()) onClose() else steps = there
        }
        val text = there.lastOrNull() ?: return
        val step = NotesStep.of(text) ?: return
        val needsNotes = step.kind == NotesStepKind.All || (step.kind == NotesStepKind.Note && text != written)
        if (notes == DataResult.Invalid && needsNotes) {
            ScreenColumn {
                ScreenTopLine(stringResource(R.string.back), back)
                TasksLine(stringResource(R.string.notes_unreadable))
            }
            return
        }
        val open = { next: NotesStep -> steps = steps + next.toText() }
        states.SaveableStateProvider(text) {
            when (step.kind) {
                NotesStepKind.Note -> {
                    LaunchedEffect(text) { written = text }
                    NoteStep(
                        saved = newest.find { it.id == step.id },
                        isNew = false,
                        saveFailed = saves.failed,
                        onWrite = { title, content, checklist ->
                            saves.start {
                                tasks.changeNote(step.id) {
                                    it.copy(title = title, text = content, checklist = checklist)
                                }
                            }
                        },
                        onDelete = { open(NotesStep(NotesStepKind.Delete, step.id)) },
                        onBack = back
                    )
                }

                NotesStepKind.New -> NoteStep(
                    saved = newest.find { it.id == new.id },
                    isNew = true,
                    saveFailed = saves.failed,
                    onWrite = { title, content, checklist ->
                        saves.start { tasks.write(new, title, content, checklist) }
                    },
                    onDelete = { isEmpty -> if (isEmpty) back() else open(NotesStep(NotesStepKind.Delete)) },
                    onBack = back
                )

                NotesStepKind.Delete -> Question(
                    title = stringResource(R.string.delete_note_question),
                    note = stringResource(R.string.delete_note_note),
                    answer = stringResource(R.string.delete_note),
                    saveFailed = saves.failed,
                    onAnswer = {
                        saves.start {
                            if (step.id == 0L) {
                                tasks.deleteNote(new).also { if (it) onClose() }
                            } else {
                                // The step goes away with the note.
                                tasks.deleteNote(step.id)
                            }
                        }
                    },
                    onCancel = back
                )

                NotesStepKind.All -> AllNotesStep(newest, { open(NotesStep(NotesStepKind.Note, it.id)) }, back)
            }
        }
    }
}

private val NewNoteSaver = Saver<NewNote, Long>(save = { it.id }, restore = { NewNote(it) })

/** The newest first. It can be long, because they stay until the user deletes them. */
@Composable
private fun AllNotesStep(newest: List<Note>, onOpen: (Note) -> Unit, onBack: () -> Unit) =
    LazyColumn(contentPadding = PaddingValues(vertical = BreuTheme.spacing.large)) {
        item {
            Column(Modifier.padding(bottom = BreuTheme.spacing.large)) {
                ScreenHeader(stringResource(R.string.all_notes), stringResource(R.string.back), onBack)
                if (newest.isEmpty()) TasksLine(stringResource(R.string.no_notes_closed))
            }
        }
        items(newest, key = { it.id }) { note -> NoteRow(note, onOpen = { onOpen(note) }, onMenu = null) }
    }
