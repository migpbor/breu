package dev.migpbor.breu.data.export

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.tasks.TasksSource
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What an export reads, each from a source of its own, which can fail alone. */
enum class ExportedData { Layout, CustomThemes, Favorites, LibraryOrder, Focus, TasksAndNotes }

/** How an export ended. */
sealed interface ExportResult {
    data object Saved : ExportResult

    /** The user chose no place for the file. */
    data object Cancelled : ExportResult

    /** The phone has nothing to choose a place with. */
    data object NoPicker : ExportResult

    /** @param isFileLeft whether what was written, which is not whole, could not be deleted. */
    data class NotSaved(val isFileLeft: Boolean) : ExportResult

    /** Nothing was written, because [data] could not be read. */
    data class Unreadable(val data: List<ExportedData>) : ExportResult
}

/**
 * Writes what the user made in Breu to one readable file, with one section for each kind of data. Each section keeps the
 * version of its own that its data has, and one that is missing is not an error. Reads and writes on [dispatcher].
 *
 * The log never has what the user wrote, nor where the file is.
 *
 * @param layout the text of the layout, without what is valid only on this phone.
 */
class ExportSource(
    private val context: Context,
    private val layout: suspend () -> DataResult<String>,
    private val favorites: SavedChoices,
    private val libraryOrder: SavedChoices,
    private val focus: SavedChoices,
    private val customThemes: SavedChoices,
    private val tasks: TasksSource,
    private val dispatcher: CoroutineDispatcher
) {
    /** What cannot be read now, to be known before the user chooses a place. */
    suspend fun unreadable(): List<ExportedData> = withContext(dispatcher) { read().unreadable }

    /** Reads everything again and writes it to [file], which the user has just chosen. */
    suspend fun save(file: Uri): ExportResult = withContext(dispatcher) {
        val read = read()
        when {
            read.unreadable.isNotEmpty() -> {
                // The picker has made it already. One from before still has all that it had.
                if (isEmpty(file)) delete(file)
                ExportResult.Unreadable(read.unreadable)
            }

            else -> write(file, read.text().encodeToByteArray())
        }
    }

    private suspend fun read(): Read {
        val sections = mutableMapOf<String, JsonElement>()
        val unreadable = mutableListOf<ExportedData>()
        fun <T> add(data: ExportedData, result: DataResult<T>, sectionsOf: (T) -> Map<String, JsonElement>) {
            when (result) {
                is DataResult.Ok -> sections += sectionsOf(result.value)
                DataResult.Missing -> Unit
                DataResult.Invalid -> unreadable += data
            }
        }
        add(ExportedData.Layout, layout()) { mapOf("layout" to Json.parseToJsonElement(it)) }
        add(ExportedData.CustomThemes, customThemes.saved()) { mapOf("custom_themes" to Json.parseToJsonElement(it)) }
        add(ExportedData.Favorites, favorites.saved()) { mapOf("favorites" to Json.parseToJsonElement(it)) }
        add(ExportedData.LibraryOrder, libraryOrder.saved()) { mapOf("library_order" to Json.parseToJsonElement(it)) }
        add(ExportedData.Focus, focus.saved()) { mapOf("focus" to Json.parseToJsonElement(it)) }
        add(ExportedData.TasksAndNotes, tasks.all()) { it.sections() }
        return Read(sections, unreadable)
    }

    private fun write(file: Uri, content: ByteArray): ExportResult {
        var hasBegun = false
        val isSaved = trying("The export could not be written") {
            context.contentResolver.openFileDescriptor(file, "wt")?.let { opened ->
                hasBegun = true
                ParcelFileDescriptor.AutoCloseOutputStream(opened).use {
                    it.write(content)
                    // A full disk may be known only now. What has no size, such as a pipe to a cloud app, cannot do it.
                    if (opened.statSize >= 0) it.fd.sync()
                }
                true
            }
        } == true
        if (isSaved) return ExportResult.Saved
        // A file from before that was never opened still has all that it had.
        val isPartial = hasBegun || isEmpty(file)
        return ExportResult.NotSaved(isFileLeft = isPartial && !delete(file))
    }

    private fun isEmpty(file: Uri): Boolean = trying("The size of the export could not be read") {
        context.contentResolver.query(file, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)
            ?.use { it.moveToFirst() && !it.isNull(0) && it.getLong(0) == 0L }
    } == true

    private fun delete(file: Uri): Boolean = trying("The export could not be deleted") {
        DocumentsContract.deleteDocument(context.contentResolver, file)
    } == true

    /** Null when it fails. The app that has the file can also fail with an error of its own. */
    private fun <T> trying(failure: String, action: () -> T): T? = try {
        action()
    } catch (e: Exception) {
        // Without its text, which can have the name of the file.
        Log.w("Breu", "$failure: ${e.javaClass.simpleName}")
        null
    }

    private class Read(private val sections: Map<String, JsonElement>, val unreadable: List<ExportedData>) {
        fun text(): String = ReadableJson.encodeToString(
            JsonObject(mapOf("version" to JsonPrimitive(VERSION), "sections" to JsonObject(sections)))
        )
    }

    companion object {
        /**
         * Of the whole file. Raise it, and add a file of the new version to `export` in the test resources, whenever
         * anything in a section changes, also in the ones that have a version of their own. Never change the older files.
         */
        const val VERSION = 6

        const val FILE_TYPE = "application/json"

        /** What the picker suggests, which the user can change. */
        fun fileName(today: LocalDate): String = "breu-$today.json"

        @OptIn(ExperimentalSerializationApi::class)
        private val ReadableJson = Json {
            prettyPrint = true
            prettyPrintIndent = "  "
        }
    }
}
