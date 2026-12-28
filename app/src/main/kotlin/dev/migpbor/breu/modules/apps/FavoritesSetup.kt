package dev.migpbor.breu.modules.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.EditRow
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.SetupAnswer
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.SetupSession
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.ui.settings.Toggle
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme
import java.util.UUID
import kotlinx.coroutines.Job

/**
 * The order of the favorites, and their folders. Every favorites module shows the same ones, so [favorites] keeps them
 * and saves each change at once.
 */
class FavoritesSetup(private val apps: AppsSource, private val favorites: FavoritesSource) : ModuleSetup {
    override val name = R.string.organize_favorites
    override val savesAtOnce = true
    override val entries = listOf(
        SetupEntry(R.string.organize_favorites),
        SetupEntry(R.string.new_folder, draft = ModuleSettings().with(firstStep, FolderStep.Edit.name))
    )

    /** The module works without folders. */
    override suspend fun startsWhenAdded() = false

    @Composable
    override fun Content(session: SetupSession, modifier: Modifier) {
        // Null until they are read.
        val result by favorites.entries.collectAsStateWithLifecycle(initialValue = null)
        val change = rememberFavoritesChange(favorites)
        val save = { job: Job -> change.last = job }
        var folderId by rememberSaveable { mutableStateOf<String?>(null) }
        var step by rememberSaveable { mutableStateOf(FolderStep.Edit) }
        val addFolder = {
            val id = UUID.randomUUID().toString()
            save(favorites.addFolder(id))
            step = FolderStep.Edit
            folderId = id
        }
        LaunchedEffect(session) {
            if (session.draft[firstStep] == FolderStep.Edit.name) {
                // Only once, also if Android rebuilds the launcher.
                session.draft = ModuleSettings()
                addFolder()
            }
        }
        val entries = (result ?: return).let { (it as? DataResult.Ok)?.value.orEmpty() }
        val folder = entries.filterIsInstance<Favorite.Folder>().find { it.id == folderId }
        Column(modifier) {
            if (change.failed) QuietLine(stringResource(R.string.save_failed))
            when {
                folder == null -> Step(id = "favorites") {
                    FavoriteList(
                        entries = entries,
                        damaged = result == DataResult.Invalid,
                        onMove = { favorite, by -> save(favorites.move(favorite, by)) },
                        onEdit = {
                            step = FolderStep.Edit
                            folderId = it
                        },
                        onAdd = addFolder
                    )
                }

                step == FolderStep.ChooseApps -> {
                    BackHandler { step = FolderStep.Edit }
                    AppChoice(folder) { save(favorites.toggleInFolder(folder.id, it)) }
                }

                step == FolderStep.Delete -> {
                    BackHandler { step = FolderStep.Edit }
                    Step(id = "delete") {
                        DeleteFolderQuestion(
                            name = folder.label,
                            hasApps = folder.apps.isNotEmpty(),
                            onDelete = {
                                folderId = null
                                save(favorites.deleteFolder(folder.id))
                            },
                            onCancel = { step = FolderStep.Edit }
                        )
                    }
                }

                else -> {
                    BackHandler { folderId = null }
                    Step(id = "folder") {
                        FolderForm(
                            folder = folder,
                            onRename = { save(favorites.renameFolder(folder.id, it)) },
                            onMove = { app, by -> save(favorites.moveInFolder(folder.id, app, by)) },
                            onRemove = { save(favorites.toggleInFolder(folder.id, it)) },
                            onChooseApps = { step = FolderStep.ChooseApps },
                            onDelete = { step = FolderStep.Delete },
                            onDone = { folderId = null }
                        )
                    }
                }
            }
        }
    }

    /** Every app, with the ones in the folder checked. */
    @Composable
    private fun AppChoice(folder: Favorite.Folder, onToggle: (App) -> Unit) {
        // Null until the list is read.
        val installed by apps.apps.collectAsStateWithLifecycle(initialValue = null)
        Heading(stringResource(R.string.folder_apps_title, folder.label))
        when (val current = installed) {
            null -> Unit

            DataResult.Missing -> QuietLine(stringResource(R.string.no_apps))

            DataResult.Invalid -> QuietLine(stringResource(R.string.apps_unreadable))

            is DataResult.Ok -> LazyColumn {
                items(current.value, key = { "${it.packageName}/${it.activityName}" }) { app ->
                    Toggle(
                        label = app.label,
                        checked = app in folder.apps,
                        onChange = { onToggle(app) },
                        note = app.detail
                    )
                }
            }
        }
    }
}

/** Only in the draft: [FolderStep.Edit] when the setup starts by making a folder. */
private val firstStep = SetupAnswer(key = "first_step")

private enum class FolderStep { Edit, ChooseApps, Delete }

/** Each step scrolls on its own. */
@Composable
private fun Step(id: String, content: @Composable ColumnScope.() -> Unit) = key(id) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large),
        content = content
    )
}

@Composable
private fun Heading(text: String) = Text(
    text = text,
    style = BreuTheme.typography.sectionTitle,
    modifier = Modifier.semantics { heading() }
)

/** @param damaged the saved favorites could not be read. The next change replaces them. */
@Composable
private fun FavoriteList(
    entries: List<Favorite>,
    damaged: Boolean,
    onMove: (Favorite, step: Int) -> Unit,
    onEdit: (folderId: String) -> Unit,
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
    BreuButton(onClick = onAdd) { Text(stringResource(R.string.new_folder)) }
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
        BreuButton(onClick = onChooseApps) { Text(stringResource(R.string.choose_folder_apps)) }
        BreuTextButton(onClick = onDelete) { Text(stringResource(R.string.delete_folder)) }
    }
}

@Composable
private fun DeleteFolderQuestion(name: String, hasApps: Boolean, onDelete: () -> Unit, onCancel: () -> Unit) {
    Column {
        Heading(stringResource(R.string.delete_folder_question, name))
        if (hasApps) QuietLine(stringResource(R.string.delete_folder_note))
    }
    Column {
        BreuButton(onClick = onDelete) { Text(stringResource(R.string.delete_folder)) }
        BreuTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/** Where an item of a list of [count] can go. */
private fun stepsAt(index: Int, count: Int) = listOf(-1, 1).filter { index + it in 0 until count }
