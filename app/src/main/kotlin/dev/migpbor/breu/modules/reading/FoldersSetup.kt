package dev.migpbor.breu.modules.reading

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FolderChoice
import dev.migpbor.breu.data.folders.FolderState
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.SectionTitle
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The user picks the KOReader folder and the books folders. Every reading module uses this setup, and [folders] keeps
 * the answer for all of them, so it stays when one of them is removed. Each folder is saved as it is picked, also while
 * another one is missing.
 */
class FoldersSetup(private val folders: FoldersSource) : ModuleSetup {
    override val name = R.string.reading_folders

    override val sharedId = "reading_folders"

    override val savesAtOnce = true

    override suspend fun startsWhenAdded() = folders.chosen.first() !is DataResult.Ok

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) {
        // Null until the saved choice is read.
        val saved by folders.choice.collectAsStateWithLifecycle(initialValue = null)
        val choice = ((saved ?: return) as? DataResult.Ok)?.value ?: FolderChoice()
        val scope = rememberCoroutineScope()
        Column(
            modifier = modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)
        ) {
            Section(R.string.koreader_folder, R.string.koreader_folder_hint) {
                choice.koreader?.let { ChosenFolder(it, FolderUse.Koreader, session) }
                PickButton(R.string.choose_folder, FolderUse.Koreader, session)
            }
            Section(R.string.books_folders, R.string.books_folders_hint) {
                choice.books.forEach { folder ->
                    ChosenFolder(folder, FolderUse.Books, session) {
                        scope.launch { save(session) { it.copy(books = it.books - folder) } }
                    }
                }
                PickButton(R.string.add_folder, FolderUse.Books, session)
            }
            if (session.draft[notSaved] != null) FolderLine(stringResource(R.string.save_failed))
        }
    }

    /** Shows what is wrong with the folder now, since it may have changed after the user chose it. */
    @Composable
    private fun ChosenFolder(folder: Uri, use: FolderUse, session: SetupSession, onRemove: (() -> Unit)? = null) {
        // Read again after each visit to the picker, which can bring the access back.
        val state by produceState<FolderState?>(initialValue = null, folder, session.draft) {
            value = folders.state(folder, use)
        }
        val path = folders.nameOf(folder)
        Row(
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = path, style = BreuTheme.typography.body)
                state?.problem?.let { FolderLine(stringResource(it)) }
            }
            if (onRemove != null) {
                Entry(
                    label = stringResource(R.string.remove_folder),
                    onClick = onRemove,
                    fillsWidth = false,
                    description = stringResource(R.string.remove_folder_named, path)
                )
            }
        }
    }

    /** With what was wrong with the last folder picked here, which was not taken. */
    @Composable
    private fun PickButton(label: Int, use: FolderUse, session: SetupSession) = Column {
        if (session.draft[picking] == use.name) {
            val state = FolderState.entries.find { it.name == session.draft[refused] }
            val folder = session.draft[refusedFolder]?.let(Uri::parse)
            val problem = state?.problem?.let { stringResource(it) }
            when {
                problem == null || folder == null -> Unit

                // Its name may be an internal code of another app.
                state == FolderState.NotInternal -> FolderLine(problem)

                // Named, because the folder chosen before is still shown above.
                else -> FolderLine(stringResource(R.string.folder_problem, folders.nameOf(folder), problem))
            }
        }
        Entry(
            label = stringResource(label),
            onClick = {
                session.draft = session.draft.with(picking, use.name).with(refused, null).with(notSaved, null)
                session.open(folders.picker(use))
            }
        )
    }

    /** Going back from the picker returns to the setup and changes nothing. */
    override suspend fun onResult(session: SetupSession, result: ScreenResult) {
        val use = FolderUse.entries.find { it.name == session.draft[picking] } ?: return
        val folder = result.uri?.takeIf { result.accepted }?.let(Uri::parse) ?: return
        val state = folders.keep(folder, use)
        if (state != FolderState.Ready) {
            session.draft = session.draft.with(refused, state.name).with(refusedFolder, folder.toString())
            return
        }
        save(session) {
            when (use) {
                FolderUse.Koreader -> it.copy(koreader = folder)
                FolderUse.Books -> it.copy(books = (it.books + folder).distinct())
            }
        }
        session.draft = session.draft.with(picking, null)
    }

    override suspend fun onCancelled(draft: ModuleSettings) = folders.releaseUnused()

    private suspend fun save(session: SetupSession, change: (FolderChoice) -> FolderChoice) {
        val saved = folders.change(change) is DataResult.Ok
        session.draft = session.draft.with(notSaved, if (saved) null else "")
    }

    /** Only for the setup. The source saves the answer, so none of these is ever in the layout. */
    private companion object {
        /** What the picker is or was open for. */
        val picking = SetupAnswer(key = "picking")

        /** The [FolderState] of the last folder picked, when it was not taken. */
        val refused = SetupAnswer(key = "refused")
        val refusedFolder = SetupAnswer(key = "refused_folder")
        val notSaved = SetupAnswer(key = "not_saved")
    }
}

/** One line that says what is wrong, or null when the folder is ready. */
val FolderState.problem: Int?
    get() = when (this) {
        FolderState.Ready -> null
        FolderState.NotKoreader -> R.string.folder_not_koreader
        FolderState.NotInternal -> R.string.folder_not_internal
        FolderState.Gone -> R.string.folder_gone
        FolderState.Unreadable -> R.string.folder_unreadable
    }

@Composable
private fun Section(title: Int, hint: Int, content: @Composable () -> Unit) = Column {
    SectionTitle(stringResource(title))
    FolderLine(stringResource(hint))
    content()
}

@Composable
private fun FolderLine(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)
