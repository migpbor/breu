package dev.migpbor.breu.modules.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.EditRow
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.LocalUndoOffers
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.SectionTitle
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme
import java.util.UUID
import kotlinx.coroutines.Job

/**
 * The order of the favorites, and their folders. Every favorites module shows the same ones, so [favorites] keeps them
 * and saves each change at once.
 */
class FavoritesSetup(private val picker: AppPicker, private val favorites: FavoritesSource) : ModuleSetup {
    override val name = R.string.organize_favorites
    override val savesAtOnce = true
    override val entries = listOf(
        SetupEntry(R.string.organize_favorites),
        SetupEntry(R.string.new_folder, draft = ModuleSettings().with(stepAnswer, SetupStep.NewFolder.name))
    )

    /** The module works without folders. */
    override suspend fun startsWhenAdded() = false

    override fun fillsScreen(session: SetupSession) = session.step == SetupStep.ChooseApps

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) {
        // Null until they are read.
        val result by favorites.entries.collectAsStateWithLifecycle(initialValue = null)
        val change = rememberFavoritesChange(favorites)
        val save = { job: Job -> change.last = job }
        val undo = LocalUndoOffers.current
        val takeOut = { folderId: String, app: App ->
            undo.offer(R.string.taken_out_of_folder, favorites.removeFromFolder(folderId, app), change)
        }
        val addFolder = {
            val id = UUID.randomUUID().toString()
            save(favorites.addFolder(id))
            session.goTo(SetupStep.Edit, id)
        }
        LaunchedEffect(session) {
            // Only once, also if Android rebuilds the launcher, because it goes to another step.
            if (session.step == SetupStep.NewFolder) addFolder()
        }
        val entries = (result ?: return).let { (it as? DataResult.Ok)?.value.orEmpty() }
        val folderId = session.draft[folderAnswer]
        val folder = entries.filterIsInstance<Favorite.Folder>().find { it.id == folderId }
        val saveFailed = if (change.failed) stringResource(R.string.save_failed) else null
        if (session.step == SetupStep.ChooseApps && (folder != null || folderId == null)) {
            val leave = { session.goTo(SetupStep.Edit, folder?.id) }
            BackHandler(onBack = leave)
            val pinned = entries.filterIsInstance<Favorite.Pinned>().map { it.app }
            return picker.Several(
                title = folder?.let { stringResource(R.string.folder_apps_title, it.label) }
                    ?: stringResource(R.string.favorites),
                chosen = folder?.apps ?: pinned,
                onToggle = { app ->
                    when {
                        folder != null && app in folder.apps -> takeOut(folder.id, app)
                        folder != null -> save(favorites.toggleInFolder(folder.id, app))
                        app in pinned -> undo.offer(R.string.unpinned, favorites.unpin(app), change)
                        else -> save(favorites.pin(app))
                    }
                },
                onDone = leave,
                modifier = modifier,
                note = saveFailed
            )
        }
        Column(modifier) {
            saveFailed?.let { QuietLine(it) }
            when {
                folder == null -> Step(id = "favorites") {
                    FavoriteList(
                        entries = entries,
                        damaged = result == DataResult.Invalid,
                        onMove = { favorite, by -> save(favorites.move(favorite, by)) },
                        onEdit = { session.goTo(SetupStep.Edit, it) },
                        onChooseApps = { session.goTo(SetupStep.ChooseApps) },
                        onAdd = addFolder
                    )
                }

                session.step == SetupStep.Delete -> {
                    BackHandler { session.goTo(SetupStep.Edit, folder.id) }
                    Step(id = "delete") {
                        DeleteFolderQuestion(
                            name = folder.label,
                            hasApps = folder.apps.isNotEmpty(),
                            onDelete = {
                                session.goTo(SetupStep.Edit)
                                save(favorites.deleteFolder(folder.id))
                            },
                            onCancel = { session.goTo(SetupStep.Edit, folder.id) }
                        )
                    }
                }

                else -> {
                    BackHandler { session.goTo(SetupStep.Edit) }
                    Step(id = "folder") {
                        FolderForm(
                            folder = folder,
                            onRename = { save(favorites.renameFolder(folder.id, it)) },
                            onMove = { app, by -> save(favorites.moveInFolder(folder.id, app, by)) },
                            onRemove = { takeOut(folder.id, it) },
                            onChooseApps = { session.goTo(SetupStep.ChooseApps, folder.id) },
                            onDelete = { session.goTo(SetupStep.Delete, folder.id) },
                            onDone = { session.goTo(SetupStep.Edit) }
                        )
                    }
                }
            }
        }
    }
}

/** Only in the draft, as is [folderAnswer]: the name of a [SetupStep]. */
private val stepAnswer = SetupAnswer(key = "step")

/** The id of the folder that the step is about. Null for the favorites themselves. */
private val folderAnswer = SetupAnswer(key = "folder")

private enum class SetupStep { Edit, NewFolder, ChooseApps, Delete }

private val SetupSession.step
    get() = SetupStep.entries.find { it.name == draft[stepAnswer] } ?: SetupStep.Edit

private fun SetupSession.goTo(step: SetupStep, folderId: String? = null) {
    draft = ModuleSettings().with(stepAnswer, step.name).with(folderAnswer, folderId)
}

/** Each step scrolls on its own. */
@Composable
private fun Step(id: String, content: @Composable ColumnScope.() -> Unit) = key(id) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large),
        content = content
    )
}

/** @param damaged the saved favorites could not be read. The next change replaces them. */
@Composable
private fun FavoriteList(
    entries: List<Favorite>,
    damaged: Boolean,
    onMove: (Favorite, step: Int) -> Unit,
    onEdit: (folderId: String) -> Unit,
    onChooseApps: () -> Unit,
    onAdd: () -> Unit
) {
    Column {
        QuietLine(stringResource(if (damaged) R.string.favorites_unreadable else R.string.organize_favorites_hint))
        entries.forEachIndexed { index, favorite ->
            val folder = favorite as? Favorite.Folder
            key(favorite.key) {
                EditRow(
                    name = when (favorite) {
                        is Favorite.Pinned -> favorite.app.label
                        is Favorite.Folder -> favorite.label
                    },
                    note = when (favorite) {
                        is Favorite.Pinned -> favorite.app.detail

                        is Favorite.Folder -> favorite.apps.size.let { count ->
                            if (count == 0) {
                                stringResource(R.string.empty_folder)
                            } else {
                                pluralStringResource(R.plurals.folder_apps, count, count)
                            }
                        }
                    },
                    steps = stepsAt(index, entries.size),
                    onMove = { onMove(favorite, it) },
                    removeLabel = null,
                    onRemove = {},
                    clickLabel = stringResource(R.string.edit_folder),
                    onClick = folder?.let { { onEdit(it.id) } },
                    role = Role.Button
                )
            }
        }
    }
    Column {
        BreuButton(onClick = onChooseApps) { Text(stringResource(R.string.choose_apps)) }
        Entry(stringResource(R.string.new_folder), onAdd)
    }
}

/** Naming a new folder comes first, so the keyboard opens for it. */
@Composable
private fun FolderForm(
    folder: Favorite.Folder,
    onRename: (String) -> Unit,
    onMove: (App, step: Int) -> Unit,
    onRemove: (App) -> Unit,
    onChooseApps: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit
) {
    NameField(
        name = folder.name,
        automaticName = stringResource(R.string.folder),
        description = stringResource(R.string.folder_name),
        startsFocused = folder.name.isBlank() && folder.apps.isEmpty(),
        onRename = onRename,
        onDone = onDone
    )
    Column {
        if (folder.apps.isEmpty()) QuietLine(stringResource(R.string.empty_folder))
        folder.apps.forEachIndexed { index, app ->
            key(app.packageName, app.activityName) {
                EditRow(
                    name = app.label,
                    note = app.detail,
                    steps = stepsAt(index, folder.apps.size),
                    onMove = { onMove(app, it) },
                    removeLabel = stringResource(R.string.remove_from_folder, app.label),
                    onRemove = { onRemove(app) },
                    clickLabel = null,
                    onClick = null
                )
            }
        }
    }
    Column {
        BreuButton(onClick = onChooseApps) { Text(stringResource(R.string.choose_apps)) }
        Entry(stringResource(R.string.delete_folder), onDelete)
    }
}

@Composable
private fun DeleteFolderQuestion(name: String, hasApps: Boolean, onDelete: () -> Unit, onCancel: () -> Unit) {
    Column {
        SectionTitle(stringResource(R.string.delete_folder_question, name))
        if (hasApps) QuietLine(stringResource(R.string.delete_folder_note))
    }
    Column {
        BreuButton(onClick = onDelete) { Text(stringResource(R.string.delete_folder)) }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/** Where an item of a list of [count] can go. */
private fun stepsAt(index: Int, count: Int) = listOf(-1, 1).filter { index + it in 0 until count }
