package dev.migpbor.breu.data.apps

import dev.migpbor.breu.data.ChoicesJson
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.puttingBack
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** One place among the favorites. */
sealed interface Favorite {
    /** Tells it apart from every other favorite. */
    val key: String

    data class Pinned(val app: App) : Favorite {
        override val key = "${app.packageName}/${app.activityName}"
    }

    /** @param name blank until the user gives it one. */
    data class Folder(val id: String, val name: String, val apps: List<App>) : Favorite {
        override val key = "folder/$id"
    }
}

/** An app that is leaving its place among the favorites, for good or for a folder, or its place in a folder. */
interface Removal {
    /** Saves the change, as every other one of [FavoritesSource] does. */
    val job: Job

    /** Waits for the end, and returns false when no app left its place. */
    suspend fun wasSaved(): Boolean

    /** Puts the app back in its place, and out of the folder it went to, also when the others changed meanwhile. */
    fun undo(): Job
}

/**
 * The apps the user pinned and the folders with more of them, saved as JSON in [file], which is read and written in
 * [scope]. Create only one per file.
 *
 * Every change finishes even if the screen that asked for it is gone. If it cannot be saved, it shows up in
 * [failedChange].
 */
class FavoritesSource(private val apps: AppsSource, file: File, private val scope: CoroutineScope) : SavedChoices {
    private val file = JsonFile(
        file,
        scope,
        SavedFavorites.serializer(),
        default = SavedFavorites(),
        decode = ::favoritesFrom
    )

    /** Saves the changes in the order the user made them, such as the letters of a name. */
    private val changes = Mutex()

    private val mutableFailedChange = MutableStateFlow<Job?>(null)

    /** What the last change returned if it could not be saved, or null if it was saved. */
    val failedChange: StateFlow<Job?> = mutableFailedChange.asStateFlow()

    /**
     * The pinned apps and the folders, in the order of the user. An app that is not installed is left out, also of its
     * folder, but keeps its place, so it is back after a reinstall. A folder stays even when it is empty. Missing when
     * there is none to show. Invalid when the file is damaged, until the next change.
     */
    val entries: Flow<DataResult<List<Favorite>>> = combine(apps.apps, this.file.results) { apps, saved ->
        when {
            apps is DataResult.Invalid || saved !is DataResult.Ok -> DataResult.Invalid

            else -> {
                val installed = InstalledEntries((apps as? DataResult.Ok)?.value.orEmpty())
                val shown = saved.value.entries.shown(installed).map { (_, favorite) -> favorite }
                if (shown.isEmpty()) DataResult.Missing else DataResult.Ok(shown)
            }
        }
    }

    /** Only the pinned apps of [entries], without the ones that are just in a folder. */
    val favorites: Flow<DataResult<List<App>>> = entries.map { entries ->
        when (entries) {
            is DataResult.Ok -> {
                val pinned = entries.value.filterIsInstance<Favorite.Pinned>().map { it.app }
                if (pinned.isEmpty()) DataResult.Missing else DataResult.Ok(pinned)
            }

            DataResult.Missing -> DataResult.Missing

            DataResult.Invalid -> DataResult.Invalid
        }
    }

    /** Pins [app] after the others, unless it is already pinned. The folders it is in do not change. */
    fun pin(app: App): Job = change { entries, installed ->
        if (entries.any { it.isPinOf(app, installed) }) entries else entries + Entry.Pinned(app.pin)
    }

    /** Unpins [app]. The folders it is in do not change. */
    fun unpin(app: App): Removal = leaving(app, change = { entries, pins, _ -> entries - pins })

    /**
     * Puts [app] at the end of the folder. If it was pinned, it leaves its own place. Changes nothing when the app is
     * already there or the folder is gone.
     */
    fun moveToFolder(id: String, app: App): Removal = leaving(
        app,
        change = { entries, pins, installed ->
            val folder = entries.filterIsInstance<Entry.Folder>().find { it.id == id }
            if (folder == null || folder.apps.any { installed.standsFor(it, app) }) {
                entries
            } else {
                (entries - pins).map { if (it == folder) folder.copy(apps = folder.apps + app.pin) else it }
            }
        },
        undoing = { entries ->
            entries.map { if (it is Entry.Folder && it.id == id) it.copy(apps = it.apps - app.pin) else it }
        }
    )

    /**
     * Makes a folder with only [app], in the place of the app if it was pinned, or else after the others. Undoing it
     * takes the folder away too, unless it got another app.
     *
     * @param name can be blank, as in [renameFolder].
     */
    fun moveToNewFolder(id: String, name: String, app: App): Removal {
        val folder = Entry.Folder(id, name, listOf(app.pin))
        return leaving(
            app,
            change = { entries, pins, _ ->
                val place = entries.indexOfFirst { it in pins }
                if (place < 0) entries + folder else entries.toMutableList().apply { set(place, folder) } - pins
            },
            undoing = { entries ->
                entries.mapNotNull {
                    if (it is Entry.Folder && it.id == id) {
                        it.copy(apps = it.apps - app.pin).takeIf { left -> left.apps.isNotEmpty() }
                    } else {
                        it
                    }
                }
            }
        )
    }

    /** Takes [app] out of the folder. It stays among the favorites if it was pinned. */
    fun removeFromFolder(id: String, app: App): Removal = Undoable(
        change = { entries, installed ->
            entries.changingFolder(id) { folder ->
                folder.copy(apps = folder.apps.filterNot { installed.standsFor(it, app) })
            }
        },
        undoing = { entries, before, after ->
            val order = before.appsOf(id)
            val removed = order - after.appsOf(id).toSet()
            entries.changingFolder(id) { folder ->
                folder.copy(apps = removed.fold(folder.apps) { apps, pin -> apps.puttingBack(pin, order) { it } })
            }
        }
    )

    /**
     * @param change gets the entries and which of them are pins of [app]. Every one that shows as this app goes, so
     * that none of them brings it back.
     * @param undoing takes back the rest of [change], before the pins return to their places.
     */
    private fun leaving(
        app: App,
        change: (List<Entry>, pins: Set<Entry>, InstalledEntries) -> List<Entry>,
        undoing: (List<Entry>) -> List<Entry> = { it }
    ): Removal = Undoable(
        change = { entries, installed ->
            change(entries, entries.filter { it.isPinOf(app, installed) }.toSet(), installed)
        },
        // An app that was not a favorite left no place.
        canUndo = { before, after -> before.pinsNotIn(after).isNotEmpty() },
        undoing = { entries, before, after ->
            val order = before.map { it.place }
            before.pinsNotIn(after).fold(undoing(entries)) { restored, pin ->
                restored.puttingBack(pin, order) { it.place }
            }
        }
    )

    /** @param undoing gets the entries of now, and the ones from right before and right after [change]. */
    private inner class Undoable(
        change: (List<Entry>, InstalledEntries) -> List<Entry>,
        private val canUndo: (
            before: List<Entry>,
            after: List<Entry>
        ) -> Boolean = { before, after -> before != after },
        private val undoing: (now: List<Entry>, before: List<Entry>, after: List<Entry>) -> List<Entry>
    ) : Removal {
        /** Null until the change is saved. Set and read only in a change, or after this one ended. */
        private var saved: Pair<List<Entry>, List<Entry>>? = null

        private lateinit var after: List<Entry>

        override val job = change(::onSaved) { entries, installed -> change(entries, installed).also { after = it } }

        private fun onSaved(before: List<Entry>) {
            if (canUndo(before, after)) saved = before to after
        }

        override suspend fun wasSaved(): Boolean {
            job.join()
            return saved != null
        }

        override fun undo(): Job = change { entries, _ ->
            saved?.let { (before, after) -> undoing(entries, before, after) } ?: entries
        }
    }

    /** Moves [favorite] by one place, up with -1 or down with 1. */
    fun move(favorite: Favorite, step: Int): Job = change { entries, installed ->
        val shown = entries.shown(installed)
        val moved = shown.find { (_, shownAs) -> shownAs.key == favorite.key }?.first
        entries.moving(moved, step, among = shown.map { (entry, _) -> entry })
    }

    /**
     * Adds an empty folder after the others.
     *
     * @param name can be blank, as in [renameFolder].
     */
    fun addFolder(id: String, name: String): Job = change { entries, _ -> entries + Entry.Folder(id, name) }

    fun renameFolder(id: String, name: String): Job = changeFolder(id) { folder, _ -> folder.copy(name = name) }

    /** Puts [app] at the end of the folder, or takes it out. It stays among the favorites if it was pinned. */
    fun toggleInFolder(id: String, app: App): Job = changeFolder(id) { folder, installed ->
        val others = folder.apps.filterNot { installed.standsFor(it, app) }
        folder.copy(apps = if (others.size < folder.apps.size) others else folder.apps + app.pin)
    }

    /** Moves [app] by one place inside the folder, up with -1 or down with 1. */
    fun moveInFolder(id: String, app: App, step: Int): Job = changeFolder(id) { folder, installed ->
        val shown = folder.apps.shownPins(installed)
        val moved = shown.keys.find { shown[it]?.pin == app.pin }
        folder.copy(apps = folder.apps.moving(moved, step, among = shown.keys.toList()))
    }

    /** Deletes the folder and leaves its apps in its place, except the ones that are already pinned. */
    fun deleteFolder(id: String): Job = change { entries, _ ->
        val pinned = entries.filterIsInstance<Entry.Pinned>().toSet()
        entries.flatMap { entry ->
            if (entry is Entry.Folder && entry.id == id) {
                entry.apps.distinct().map(Entry::Pinned) - pinned
            } else {
                listOf(entry)
            }
        }
    }

    private fun changeFolder(id: String, change: (Entry.Folder, InstalledEntries) -> Entry.Folder): Job =
        change { entries, installed -> entries.changingFolder(id) { change(it, installed) } }

    /**
     * Starts at once in the thread of the caller, so that the changes line up in the order of the calls.
     *
     * @param onSaved gets the entries from before, while no other change can start.
     */
    private fun change(
        onSaved: (old: List<Entry>) -> Unit = {},
        change: (List<Entry>, InstalledEntries) -> List<Entry>
    ): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        changes.withLock {
            var old = emptyList<Entry>()
            val isSaved = file.update { saved ->
                old = saved.entries
                val installed = InstalledEntries((apps.apps.first() as? DataResult.Ok)?.value.orEmpty())
                val changed = change(saved.entries, installed)
                if (changed == saved.entries) saved else SavedFavorites(entries = changed)
            }
            if (isSaved) onSaved(old)
            mutableFailedChange.value = if (isSaved) null else coroutineContext.job
        }
    }

    /** With every change that was asked for before. */
    override suspend fun saved(): DataResult<String> = changes.withLock { file.saved() }

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = changes.withLock {
        file.replace(saved).also { isSaved -> if (isSaved) mutableFailedChange.value = null }
    }
}

private fun Entry.isPinOf(app: App, installed: InstalledEntries) = this is Entry.Pinned && installed.standsFor(pin, app)

private fun List<Entry>.changingFolder(id: String, change: (Entry.Folder) -> Entry.Folder) =
    map { if (it is Entry.Folder && it.id == id) change(it) else it }

private fun List<Entry>.appsOf(folderId: String) =
    filterIsInstance<Entry.Folder>().find { it.id == folderId }?.apps.orEmpty()

private fun List<Entry>.pinsNotIn(others: List<Entry>) = filterIsInstance<Entry.Pinned>().distinct() - others.toSet()

/** Equal for the same entry. A folder is the same one after its name or its apps change. */
private val Entry.place: Any
    get() = if (this is Entry.Folder) id else this

private fun InstalledEntries.standsFor(pin: Pin, app: App) = pin == app.pin || entryOf(pin)?.pin == app.pin

/** The entries to show, each with what it shows. */
private fun List<Entry>.shown(installed: InstalledEntries): List<Pair<Entry, Favorite>> {
    val pinned = filterIsInstance<Entry.Pinned>().map { it.pin }.shownPins(installed)
    return mapNotNull { entry ->
        when (entry) {
            is Entry.Pinned -> pinned[entry.pin]?.let { entry to Favorite.Pinned(it) }
            is Entry.Folder -> entry to Favorite.Folder(entry.id, entry.name, entry.apps.shownIn(installed))
        }
    }.distinctBy { (_, favorite) -> favorite.key }
}

/** This list with [item] past the next one the user sees, which can be further away than the next one saved. */
private fun <T> List<T>.moving(item: T?, step: Int, among: List<T>): List<T> {
    val place = among.indexOf(item ?: return this)
    val next = among.getOrNull(place + step) ?: return this
    if (place < 0) return this
    val to = indexOf(next)
    return toMutableList().apply { add(to, removeAt(indexOf(item))) }
}

@Serializable
private sealed interface Entry {
    @Serializable
    @SerialName("app")
    data class Pinned(val pin: Pin) : Entry

    @Serializable
    @SerialName("folder")
    data class Folder(val id: String, val name: String = "", val apps: List<Pin> = emptyList()) : Entry
}

@Serializable
private data class SavedFavorites(val version: Int = CURRENT_VERSION, val entries: List<Entry> = emptyList()) {
    companion object {
        /** Raise it, with a migration, a fixture and a test, when an older file can no longer be read as it is. */
        const val CURRENT_VERSION = 2
    }
}

/** The file before there were folders. It had no version. */
@Serializable
private data class FavoritesVersion1(val pins: List<Pin> = emptyList()) {
    fun migrated() = SavedFavorites(entries = pins.map(Entry::Pinned))
}

private fun favoritesFrom(text: String): SavedFavorites {
    val json = ChoicesJson.parseToJsonElement(text)
    return if ("version" in json.jsonObject) {
        ChoicesJson.decodeFromJsonElement<SavedFavorites>(json)
    } else {
        ChoicesJson.decodeFromJsonElement<FavoritesVersion1>(json).migrated()
    }
}
