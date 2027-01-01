package dev.migpbor.breu.data.themes

import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.keepCorruptCopy
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

/** How a theme is written, which only the drawing side knows. */
interface SavedThemeFormat<T : Any> {
    fun idOf(theme: T): String

    /** As one JSON object, always the same for the same theme. */
    fun write(theme: T): String

    /** Invalid when [text] is damaged, or is no theme that can be a custom one. */
    fun read(text: String): DataResult<T>
}

/** A custom theme as it is in its file. [theme] is Invalid when it is damaged or cannot be drawn. */
data class SavedTheme<T : Any>(val id: String, val theme: DataResult<T>)

/**
 * The themes that the user made, each in a file of its own in [folder], so that a start reads only the chosen one. The
 * files are only in the app, so nobody else changes them. Reads and writes on [dispatcher]. Create only one per folder.
 *
 * A damaged file is copied and stays in its place until the user deletes it, and says nothing about the others. The log
 * never has the name of a theme.
 */
class ThemesSource<T : Any>(
    private val folder: File,
    private val format: SavedThemeFormat<T>,
    private val dispatcher: CoroutineDispatcher
) : SavedChoices {
    /** One read or change at a time, in the order of the calls. */
    private val turns = Mutex()

    /** What was read or saved so far, by id. Only set with [turns] held. */
    private val known = MutableStateFlow<Map<String, DataResult<T>>>(emptyMap())

    /** Every theme, and again after each change. */
    val all: Flow<List<SavedTheme<T>>> = flow {
        inTurn { readAll() }
        emitAll(known.map { themes -> themes.map { (id, theme) -> SavedTheme(id, theme) } })
    }.distinctUntilChanged()

    /** Only this one, and again after each change. Missing when there is none with this [id]. */
    fun theme(id: String): Flow<DataResult<T>> = flow {
        inTurn { read(id) }
        emitAll(known.map { it[id] ?: DataResult.Missing })
    }.distinctUntilChanged()

    /** Adds [theme], or puts it in the place of the one with its id. Returns false when it could not be saved. */
    suspend fun save(theme: T): Boolean = inTurn { trying("saved") { write(listOf(theme)) } }

    /** Returns false when there is no valid theme with this [id], or when it could not be saved. */
    suspend fun change(id: String, change: (T) -> T): Boolean = inTurn {
        read(id)
        val theme = (known.value[id] as? DataResult.Ok)?.value ?: return@inTurn false
        val changed = change(theme)
        changed == theme || trying("saved") { write(listOf(changed)) }
    }

    /** The copy of a damaged one stays. Returns false when it could not be deleted. */
    suspend fun delete(id: String): Boolean = inTurn {
        read(id)
        trying("deleted") { remove(id) }
    }

    /** One JSON array with every theme. Invalid when one of them is, because the text cannot have it. */
    override suspend fun saved(): DataResult<String> = inTurn {
        if (!readAll()) return@inTurn DataResult.Invalid
        val themes = known.value.toSortedMap().values.map { (it as? DataResult.Ok)?.value }
        if (null in themes) return@inTurn DataResult.Invalid
        DataResult.Ok(JsonArray(themes.filterNotNull().map { Json.parseToJsonElement(format.write(it)) }).toString())
    }

    override fun isValid(saved: String): Boolean = decoded(saved) != null

    override suspend fun replace(saved: String): Boolean {
        val themes = decoded(saved) ?: return false
        return inTurn {
            if (!readAll()) return@inTurn false
            trying("replaced") {
                write(themes)
                (known.value.keys - themes.map(format::idOf).toSet()).forEach(::remove)
            }
        }
    }

    private suspend fun <R> inTurn(action: () -> R): R = turns.withLock { withContext(dispatcher) { action() } }

    private fun trying(what: String, action: () -> Unit): Boolean = try {
        action()
        true
    } catch (e: IOException) {
        Log.w("Breu", "A custom theme could not be $what", e)
        false
    }

    /** Null when [text] is not what [saved] gives. */
    private fun decoded(text: String): List<T>? {
        val array = try {
            Json.parseToJsonElement(text) as? JsonArray
        } catch (_: IllegalArgumentException) {
            null
        }
        val themes = array?.map { (format.read(it.toString()) as? DataResult.Ok)?.value ?: return null } ?: return null
        val ids = themes.map(format::idOf)
        return themes.takeIf { ids.all(Id::matches) && ids.distinct() == ids }
    }

    /** False when the folder cannot be read. */
    private fun readAll(): Boolean {
        val names = folder.list() ?: return !folder.exists()
        names.filter { it.endsWith(NEW_SUFFIX) }.forEach { File(folder, it).delete() }
        names.filter { it.endsWith(SUFFIX) }.map { it.removeSuffix(SUFFIX) }.forEach(::read)
        return true
    }

    /** Again when it was not valid, because the file may only have failed to open. */
    private fun read(id: String) {
        if (!Id.matches(id) || known.value[id] is DataResult.Ok) return
        val file = fileOf(id)
        if (file.exists()) known.value += id to readFile(file, id) else known.value -= id
    }

    private fun readFile(file: File, id: String): DataResult<T> = try {
        val bytes = file.readBytes()
        val theme = format.read(bytes.decodeToString())
        if (theme is DataResult.Ok && format.idOf(theme.value) == id) {
            theme
        } else {
            Log.w("Breu", "A custom theme is not valid")
            file.keepCorruptCopy(bytes)
            DataResult.Invalid
        }
    } catch (e: IOException) {
        // Nothing is lost: the file stays, and deleting it needs the copy.
        Log.w("Breu", "A custom theme could not be read or copied", e)
        DataResult.Invalid
    }

    /** Each one is whole on the disk before any of them counts, so a full disk changes nothing. */
    private fun write(themes: List<T>) {
        val changed = themes.filter { known.value[format.idOf(it)] != DataResult.Ok(it) }
        Files.createDirectories(folder.toPath())
        val files = changed.associateWith { File(folder, format.idOf(it) + NEW_SUFFIX) }
        try {
            files.forEach { (theme, file) ->
                FileOutputStream(file).use {
                    it.write(format.write(theme).encodeToByteArray())
                    it.fd.sync()
                }
            }
            files.forEach { (theme, file) ->
                val id = format.idOf(theme)
                if (known.value[id] is DataResult.Invalid) fileOf(id).run { keepCorruptCopy(readBytes()) }
                Files.move(file.toPath(), fileOf(id).toPath(), StandardCopyOption.ATOMIC_MOVE)
                known.value += id to DataResult.Ok(theme)
            }
        } finally {
            files.values.forEach { it.delete() }
        }
    }

    private fun remove(id: String) {
        // Again, because the copy may have failed when the file was read. The same bytes are copied only once.
        if (known.value[id] is DataResult.Invalid) fileOf(id).run { keepCorruptCopy(readBytes()) }
        if (Id.matches(id)) Files.deleteIfExists(fileOf(id).toPath())
        known.value -= id
    }

    private fun fileOf(id: String) = File(folder, id + SUFFIX)

    private companion object {
        const val SUFFIX = ".json"

        /** Of a file that is not whole yet. One that is left from a process that ended is deleted. */
        const val NEW_SUFFIX = ".json.new"

        /** An id is the name of a file, and may come from an imported one, so it never leads to another folder. */
        val Id = Regex("[A-Za-z0-9_-]{1,64}")
    }
}
