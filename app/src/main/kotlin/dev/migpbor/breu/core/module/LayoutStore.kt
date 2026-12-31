package dev.migpbor.breu.core.module

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dev.migpbor.breu.data.keepCorruptCopy
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

/**
 * Saves the layout as JSON in [file]. A layout with a module that no longer exists, or with a page that holds more than
 * one screen, is never returned nor saved: it is repaired first. Create only one store per file.
 *
 * @param modules gives the sizes of the modules.
 * @param beforeFirst runs while there is no file, before the first layout is saved. Two reads at once may both run it, and
 * so may the next start when that save fails.
 * @param first what to start with while there is no file. It is saved as soon as [layout] is collected, so that a later
 * version with another default never changes it.
 */
class LayoutStore(
    private val file: File,
    private val modules: () -> ModuleRegistry,
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val beforeFirst: suspend () -> Unit = {},
    private val first: () -> Layout = { DefaultLayout }
) {
    /**
     * Exists from a reset until [dismissReset], so the notice is not lost when the app closes. Whoever reads or changes
     * it also sets [mutableWasReset] before letting go of its lock: the screen and the cleanup of the modules read the
     * layout at the same time, and an answer from before a reset must not hide it.
     */
    private val resetMarker = File(file.path + RESET_SUFFIX)
    private val fileContext = scope.coroutineContext.minusKey(Job)
    private val mutableWasReset = MutableStateFlow(false)

    /** Whether [layout] gave the default layout because the saved one could not be read. Known once it is collected. */
    val wasReset: StateFlow<Boolean> = mutableWasReset.asStateFlow()

    private val dataStore =
        DataStoreFactory.create(
            serializer = LayoutSerializer(first),
            corruptionHandler = ReplaceFileCorruptionHandler {
                file.keepCorruptCopy(file.readBytes())
                // Also stops the replacement when it fails, so the layout is never reset without a notice.
                synchronized(resetMarker) {
                    resetMarker.createNewFile()
                    mutableWasReset.value = true
                }
                DefaultLayout
            },
            scope = scope,
            produceFile = { file }
        )

    /** The saved layout and every later change. If the file cannot be read, only the default layout. */
    val layout: Flow<Layout> =
        dataStore.data
            .map(::ready)
            .onStart {
                saveFirst()
                readResetMarker()
            }
            .catch {
                if (it !is IOException) throw it
                mutableWasReset.value = true
                emit(ready(DefaultLayout))
            }

    /** The layout as it is saved now, or null if the file cannot be read. */
    suspend fun saved(): Layout? = try {
        ready(dataStore.data.first())
    } catch (_: IOException) {
        null
    }

    /**
     * Changes the saved layout. It is saved with the current version, but a layout from a newer version keeps its own
     * number. Returns false when it could not be saved.
     */
    suspend fun update(transform: (Layout) -> Layout): Boolean = try {
        dataStore.updateData { saved ->
            val version = maxOf(saved.version, Layout.CURRENT_VERSION)
            val changed = ready(transform(ready(saved))).copy(version = version)
            if (saved.version > Layout.CURRENT_VERSION && changed != saved) keepNewerFile(saved)
            changed
        }
        true
    } catch (_: IOException) {
        false
    }

    /** When it cannot be saved, the next start tries again. */
    private suspend fun saveFirst() {
        val exists = withContext(fileContext) { file.exists().also { if (!it) beforeFirst() } }
        if (exists) return
        try {
            dataStore.updateData {
                if (it.version == UNSAVED_VERSION) ready(it).copy(version = Layout.CURRENT_VERSION) else it
            }
        } catch (_: IOException) {
            // The layout is shown all the same.
        }
    }

    private fun ready(layout: Layout) = layout.migrated().repaired().fitted(modules())

    /** The user has read that the layout was reset. */
    suspend fun dismissReset() = withContext(fileContext) {
        synchronized(resetMarker) {
            resetMarker.delete()
            mutableWasReset.value = resetMarker.exists()
        }
    }

    private suspend fun readResetMarker() = withContext(fileContext) {
        synchronized(resetMarker) { mutableWasReset.value = resetMarker.exists() }
    }

    /**
     * Copies the file before this version drops the fields it does not know. A file that already reads and writes the
     * same has nothing to drop: this version saved it, so the copy made before that stays. As with a corrupt file, a
     * failed copy stops the save.
     */
    private fun keepNewerFile(saved: Layout) {
        val copy = File(file.path + NEWER_SUFFIX)
        if (!copy.exists() || file.readText() != saved.toJson()) file.copyTo(copy, overwrite = true)
    }

    companion object {
        /** Added to the file name for the copy of the last layout saved by a newer version. */
        const val NEWER_SUFFIX = ".newer"

        /** Added to the file name for the empty file that says the layout was reset. */
        const val RESET_SUFFIX = ".reset"
    }
}

/** Of the first layout until it is in the file. DataStore writes only what differs from what it read. */
private const val UNSAVED_VERSION = 0

private class LayoutSerializer(private val first: () -> Layout) : Serializer<Layout> {
    override val defaultValue
        get() = first().copy(version = UNSAVED_VERSION)

    override suspend fun readFrom(input: InputStream): Layout {
        val json = input.readBytes().decodeToString()
        return try {
            Layout.fromJson(json)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("The saved layout is not valid", e)
        }
    }

    override suspend fun writeTo(t: Layout, output: OutputStream) = output.write(t.toJson().encodeToByteArray())
}
