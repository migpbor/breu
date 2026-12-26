package dev.migpbor.breu.core.module

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

/**
 * Saves the layout as JSON in [file]. A layout that cannot reach the apps is never returned nor saved: it is repaired
 * first. Create only one store per file.
 */
class LayoutStore(private val file: File, scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())) {
    /** Exists from a reset until [dismissReset], so the notice is not lost when the app closes. */
    private val resetMarker = File(file.path + RESET_SUFFIX)
    private val fileContext = scope.coroutineContext.minusKey(Job)
    private val mutableWasReset = MutableStateFlow(false)

    /** Whether [layout] gave the default layout because the saved one could not be read. Known once it is collected. */
    val wasReset: StateFlow<Boolean> = mutableWasReset.asStateFlow()

    private val dataStore =
        DataStoreFactory.create(
            serializer = LayoutSerializer,
            corruptionHandler = ReplaceFileCorruptionHandler {
                keepCorruptFile()
                // Also stops the replacement when it fails, so the layout is never reset without a notice.
                resetMarker.createNewFile()
                mutableWasReset.value = true
                DefaultLayout
            },
            scope = scope,
            produceFile = { file }
        )

    /** The saved layout and every later change. If the file cannot be read, only the default layout. */
    val layout: Flow<Layout> =
        dataStore.data
            .map { it.repaired() }
            .onStart { readResetMarker() }
            .catch {
                if (it !is IOException) throw it
                mutableWasReset.value = true
                emit(DefaultLayout)
            }

    /**
     * Changes the saved layout. It is saved with the current version, but a layout from a newer version keeps its own
     * number. Returns false when it could not be saved.
     */
    suspend fun update(transform: (Layout) -> Layout): Boolean = try {
        dataStore.updateData { saved ->
            val version = maxOf(saved.version, Layout.CURRENT_VERSION)
            val changed = transform(saved.repaired()).repaired().copy(version = version)
            if (saved.version > Layout.CURRENT_VERSION && changed != saved) keepNewerFile(saved)
            changed
        }
        true
    } catch (_: IOException) {
        false
    }

    /** The user has read that the layout was reset. */
    suspend fun dismissReset() {
        withContext(fileContext) { resetMarker.delete() }
        readResetMarker()
    }

    private suspend fun readResetMarker() {
        mutableWasReset.value = withContext(fileContext) { resetMarker.exists() }
    }

    /**
     * Never overwrites an earlier copy: the next ones are numbered from 2. If the copy fails, its [IOException] stops
     * the replacement, so the only copy is never lost.
     */
    private fun keepCorruptFile() {
        val corrupt = file.readBytes()
        val copies = generateSequence(1) { it + 1 }
            .map { File(file.path + CORRUPT_SUFFIX + if (it == 1) "" else ".$it") }
        // The same bytes are there already when an earlier replacement failed after the copy.
        val copy = copies.first { !it.isFile || it.readBytes().contentEquals(corrupt) }
        if (copy.isFile) return
        try {
            copy.writeBytes(corrupt)
        } catch (e: IOException) {
            if (copy.isFile) copy.delete()
            throw e
        }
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
        /** Added to the file name for the copy of the first corrupt layout. Later copies also get a number. */
        const val CORRUPT_SUFFIX = ".corrupt"

        /** Added to the file name for the copy of the last layout saved by a newer version. */
        const val NEWER_SUFFIX = ".newer"

        /** Added to the file name for the empty file that says the layout was reset. */
        const val RESET_SUFFIX = ".reset"
    }
}

private object LayoutSerializer : Serializer<Layout> {
    override val defaultValue = DefaultLayout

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
