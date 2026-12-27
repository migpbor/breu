package dev.migpbor.breu.modules.reading

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FolderState
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * The user picks the KOReader folder and the books folders. Every reading module uses this setup, and [folders] keeps
 * the answer for all of them, so it stays when one of them is removed.
 */
class FoldersSetup(private val folders: FoldersSource) : ModuleSetup {
    override val name = R.string.reading_folders

    override val sharedId = "reading_folders"

    override suspend fun startsWhenAdded() = folders.chosen.first() !is DataResult.Ok

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) {
        // Null until the saved choice is read.
        val saved by folders.chosen.collectAsStateWithLifecycle(initialValue = null)
        val choice = choiceIn(session.draft, saved ?: return)
        val scope = rememberCoroutineScope()
        Column(
            modifier = modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.large)
        ) {
            Section(R.string.koreader_folder, R.string.koreader_folder_hint) {
                choice.koreader?.let { ChosenFolder(it, FolderUse.Koreader, session) }
                PickButton(R.string.choose_folder, FolderUse.Koreader, session)
            }
            Section(R.string.books_folders, R.string.books_folders_hint) {
                choice.books.forEach { folder ->
                    ChosenFolder(folder, FolderUse.Books, session) {
                        session.draft = session.draft.withChoice(choice.copy(books = choice.books - folder))
                    }
                }
                PickButton(R.string.add_folder, FolderUse.Books, session)
            }
            if (session.draft[notSaved] != null) FolderLine(stringResource(R.string.save_failed))
            TextButton(onClick = { scope.launch { save(session, choice) } }, enabled = choice.complete != null) {
                Text(stringResource(R.string.use_folders))
            }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = path, style = BreuTheme.typography.body)
                state?.problem?.let { FolderLine(stringResource(it)) }
            }
            if (onRemove != null) {
                val description = stringResource(R.string.remove_folder_named, path)
                TextButton(onClick = onRemove) {
                    Text(
                        text = stringResource(R.string.remove_folder),
                        modifier = Modifier.semantics { contentDescription = description }
                    )
                }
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
        TextButton(
            onClick = {
                session.draft = session.draft.with(picking, use.name).with(refused, null).with(notSaved, null)
                session.open(folders.picker(use))
            }
        ) { Text(stringResource(label)) }
    }

    /** Going back from the picker returns to the setup, with what was already chosen. */
    override suspend fun onResult(session: SetupSession, result: ScreenResult) {
        val use = FolderUse.entries.find { it.name == session.draft[picking] } ?: return
        val folder = result.uri?.takeIf { result.accepted }?.let(Uri::parse) ?: return
        val state = folders.keep(folder, use)
        val choice = choiceIn(session.draft, folders.chosen.first())
        session.draft = when {
            state != FolderState.Ready ->
                session.draft.with(refused, state.name).with(refusedFolder, folder.toString())

            use == FolderUse.Koreader ->
                session.draft.withChoice(choice.copy(koreader = folder)).with(picking, null)

            else -> session.draft.withChoice(
                choice.copy(books = (choice.books + folder).distinct())
            ).with(picking, null)
        }
    }

    override suspend fun onCancelled(draft: ModuleSettings) = folders.releaseUnused()

    private suspend fun save(session: SetupSession, choice: Choice) {
        when (folders.save(choice.complete ?: return)) {
            is DataResult.Ok -> session.finish()
            else -> session.draft = session.draft.with(notSaved, "")
        }
    }

    private data class Choice(val koreader: Uri?, val books: List<Uri>) {
        /** Null while a folder is missing. */
        val complete: Folders?
            get() = if (koreader == null || books.isEmpty()) null else Folders(koreader, books)
    }

    private fun ModuleSettings.withChoice(choice: Choice) = with(koreader, choice.koreader?.toString().orEmpty())
        .with(books, Json.encodeToString(choice.books.map(Uri::toString)))

    /** The draft, or the saved choice until the user changes something. */
    private fun choiceIn(draft: ModuleSettings, saved: DataResult<Folders>): Choice {
        val drafted = draft[books]
        val current = (saved as? DataResult.Ok)?.value
        if (drafted == null) return Choice(current?.koreader, current?.books.orEmpty())
        return Choice(
            koreader = draft[koreader]?.ifEmpty { null }?.let(Uri::parse),
            books = Json.decodeFromString<List<String>>(drafted).map(Uri::parse)
        )
    }

    /** Only for the setup. The source saves the answer, so none of these is ever in the layout. */
    private companion object {
        val koreader = SetupAnswer(key = "koreader")
        val books = SetupAnswer(key = "books")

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
    Text(
        text = stringResource(title),
        style = BreuTheme.typography.sectionTitle,
        modifier = Modifier.semantics { heading() }
    )
    FolderLine(stringResource(hint))
    content()
}

@Composable
private fun FolderLine(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)
