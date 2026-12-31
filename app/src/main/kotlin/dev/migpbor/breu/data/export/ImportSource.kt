package dev.migpbor.breu.data.export

import android.content.Context
import android.net.Uri
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.tasks.ReminderSource
import dev.migpbor.breu.data.tasks.TasksSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What a file holds. A number is null, and a choice false, when the file has no section for it. */
data class ImportContents(
    val pages: Int? = null,
    val customThemes: Int? = null,
    val hasFavorites: Boolean = false,
    val hasLibraryOrder: Boolean = false,
    val hasFocus: Boolean = false,
    val tasks: Int? = null,
    val lists: Int? = null,
    val notes: Int? = null
)

/** What the user chose, before anything is replaced. */
sealed interface ImportCheck {
    /** All of it can be read. */
    class Valid internal constructor(
        val contents: ImportContents,
        internal val layout: String?,
        internal val parts: Parts
    ) : ImportCheck

    /** No file of Breu, or a damaged one. */
    data object Invalid : ImportCheck

    /** From a newer version of Breu. */
    data object Newer : ImportCheck

    data object TooLarge : ImportCheck

    /** The app that has the file did not give it. */
    data object NotOpened : ImportCheck
}

/** How the replacement of the data of the phone ended, by an import or by the way back. */
sealed interface ReplaceResult {
    data object Done : ReplaceResult

    /** Nothing changed, because [data] cannot be read, and so could not be kept. */
    data class Unreadable(val data: List<ExportedData>) : ReplaceResult

    /** What the import kept is damaged or gone. Nothing changed. */
    data object NothingKept : ReplaceResult

    /** @param isPutBack whether everything is as it was. If not, the next start of Breu tries again. */
    data class NotSaved(val isPutBack: Boolean) : ReplaceResult
}

/** The layout, which [ImportSource] does not know. Its save is the last one, and says that all the others count. */
interface LayoutToImport {
    /** How many pages the text of a layout has, or null when it is not valid. */
    fun pagesIn(saved: String): Int?

    /** The key of the last import that can still be undone. Missing without one, Invalid when it cannot be read. */
    suspend fun importKey(): DataResult<String>

    /** Saves [saved], or no other layout when it is null, with [key]. Keeps the one of now for [putBack]. */
    suspend fun replace(saved: String?, key: String): Boolean

    /** Brings back the layout from before the import with this [key], which then can no longer be undone. */
    suspend fun putBack(key: String): Boolean
}

/**
 * Puts what an export has in the place of what is on the phone, and brings that back. Reads and writes in [scope].
 * Create only one.
 *
 * What is replaced is saved in [pendingFile] first and the layout last. So a failure, and also the end of the process at
 * any moment, leaves enough to put everything back. The log never has what the user wrote, nor where the file is.
 *
 * @param pendingFile almost empty, except while something is being replaced.
 * @param keptFile what was there before the last import, without the layout, which keeps its own.
 */
class ImportSource(
    private val context: Context,
    private val layout: LayoutToImport,
    private val favorites: SavedChoices,
    private val libraryOrder: SavedChoices,
    private val focus: SavedChoices,
    private val customThemes: SavedChoices,
    tasks: TasksSource,
    private val reminders: ReminderSource,
    pendingFile: File,
    keptFile: File,
    scope: CoroutineScope
) {
    private val background = scope.coroutineContext.minusKey(Job)
    private val sources = PartSources(favorites, libraryOrder, focus, customThemes, tasks)
    private val pending = JsonFile(pendingFile, scope, Pending.serializer(), default = Pending())
    private val kept = JsonFile(keptFile, scope, Kept.serializer(), default = Kept())

    /** One replacement at a time. */
    private val turns = Mutex()

    /** Reads and checks all of [file], which the user has just chosen. Changes nothing. */
    suspend fun examine(file: Uri): ImportCheck = withContext(background) {
        val content = try {
            context.contentResolver.openInputStream(file)?.use { it.readUpTo(MAX_BYTES + 1) }
        } catch (e: Exception) {
            // Without its text, which can have the name of the file. Its app can also fail with an error of its own.
            Log.w("Breu", "The file to import could not be read: ${e.javaClass.simpleName}")
            null
        }
        when {
            content == null -> ImportCheck.NotOpened
            content.size > MAX_BYTES -> ImportCheck.TooLarge
            else -> checked(content)
        }
    }

    /** Replaces only what [file] has. */
    suspend fun replaceWith(file: ImportCheck.Valid): ReplaceResult = inTurn {
        val key = UUID.randomUUID().toString()
        replace(file.parts, key, keyAfter = key) { layout.replace(file.layout, key) }
    }

    /** Brings back what the last import replaced. */
    suspend fun undo(): ReplaceResult = inTurn {
        val key = (layout.importKey() as? DataResult.Ok)?.value
        val before = kept.values.first()
        if (key == null || before.key != key) {
            ReplaceResult.NothingKept
        } else {
            replace(before.parts, UUID.randomUUID().toString(), keyAfter = null) { layout.putBack(key) }
        }
    }

    /** Puts back what was being replaced when the process ended. */
    suspend fun settle(): Unit = withContext(background) {
        // Without anything to do, which is almost always, no reminder waits.
        if (pending.values.first().key !=
            null
        ) {
            turns.withLock { reminders.updatingAfter(::isWhole) { settlePending() } }
        }
    }

    private suspend fun inTurn(change: suspend () -> ReplaceResult): ReplaceResult = withContext(background) {
        turns.withLock {
            reminders.updatingAfter(::isWhole) {
                if (settlePending()) change() else ReplaceResult.NotSaved(isPutBack = false)
            }
        }
    }

    /**
     * @param keyAfter the one that the layout has once [saveLayout] is done.
     */
    private suspend fun replace(
        parts: Parts,
        key: String,
        keyAfter: String?,
        saveLayout: suspend () -> Boolean
    ): ReplaceResult {
        val now = sources.current(parts)
        val unreadable = now.unreadable +
            listOfNotNull(ExportedData.Layout.takeIf { layout.importKey() is DataResult.Invalid })
        if (unreadable.isNotEmpty()) return ReplaceResult.Unreadable(unreadable.sorted())
        val before = Pending(key, keyAfter, now.parts)
        if (!pending.update { before }) return ReplaceResult.NotSaved(isPutBack = true)
        if (sources.save(parts) && saveLayout()) {
            // When it fails, the next one to settle does it.
            keep(before)
            return ReplaceResult.Done
        }
        return ReplaceResult.NotSaved(isPutBack = putBack(before))
    }

    /** False when something is still halfway. */
    private suspend fun settlePending(): Boolean {
        val left = pending.values.first()
        if (left.key == null) return true
        val key = when (val result = layout.importKey()) {
            is DataResult.Ok -> result.value
            DataResult.Missing -> null
            DataResult.Invalid -> return false
        }
        return if (key == left.keyAfter) keep(left) else putBack(left)
    }

    /** Whether the data is all from before or all from after, also when the copies could not be cleaned up. */
    private suspend fun isWhole(): Boolean {
        val left = pending.values.first()
        if (left.key == null) return true
        return when (val result = layout.importKey()) {
            is DataResult.Ok -> result.value == left.keyAfter
            DataResult.Missing -> left.keyAfter == null
            DataResult.Invalid -> false
        }
    }

    /** Everything was replaced. What was there before an import stays for [undo], and what an undo replaced does not. */
    private suspend fun keep(done: Pending): Boolean =
        kept.update { if (done.keyAfter == null) Kept() else Kept(done.key, done.parts) } &&
            pending.update { Pending() }

    private suspend fun putBack(failed: Pending): Boolean =
        sources.putBack(failed.parts) && pending.update { Pending() }

    private fun checked(content: ByteArray): ImportCheck = try {
        read(content.decodeToString(throwOnInvalidSequence = true))
    } catch (e: Exception) {
        // Without its text, which can have what the user wrote.
        Log.w("Breu", "The file to import is not valid: ${e.javaClass.simpleName}")
        ImportCheck.Invalid
    } catch (_: StackOverflowError) {
        Log.w("Breu", "The file to import is too deep")
        ImportCheck.Invalid
    } catch (_: OutOfMemoryError) {
        Log.w("Breu", "The file to import needs too much memory")
        ImportCheck.TooLarge
    }

    /** What cannot be decoded at all ends in [checked]. */
    private fun read(text: String): ImportCheck {
        val file = Json.parseToJsonElement(text) as? JsonObject
        val version = (file?.get("version") as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
        // Before anything else, because another version can have another form.
        if (version != null && version > ExportSource.VERSION) return ImportCheck.Newer
        val sections = file?.get("sections") as? JsonObject
        if (version == null || version < 1 || sections == null) return ImportCheck.Invalid
        val savedLayout = sections["layout"]?.toString()
        val pages = savedLayout?.let(layout::pagesIn)
        val parts = Parts(
            favorites = sections["favorites"]?.toString(),
            libraryOrder = sections["library_order"]?.toString(),
            focus = sections["focus"]?.toString(),
            customThemes = sections["custom_themes"]?.toString(),
            lists = sections["lists"]?.toLists(),
            tasks = sections["tasks"]?.toTasks(),
            notes = sections["notes"]?.toNotes()
        )
        val contents = ImportContents(
            pages = pages,
            customThemes = (sections["custom_themes"] as? JsonArray)?.size,
            hasFavorites = parts.favorites != null,
            hasLibraryOrder = parts.libraryOrder != null,
            hasFocus = parts.focus != null,
            tasks = parts.tasks?.size,
            lists = parts.lists?.size,
            notes = parts.notes?.size
        )
        val isValid = contents != ImportContents() && (savedLayout == null || pages != null) &&
            parts.favorites?.let(favorites::isValid) != false &&
            parts.libraryOrder?.let(libraryOrder::isValid) != false &&
            parts.focus?.let(focus::isValid) != false &&
            parts.customThemes?.let(customThemes::isValid) != false && parts.hasValidTasks()
        return if (isValid) ImportCheck.Valid(contents, savedLayout, parts.withNewIds()) else ImportCheck.Invalid
    }

    /** A color, a date or a time that is not valid ends in [checked]. */
    private fun Parts.hasValidTasks(): Boolean {
        val ids = lists.orEmpty().map { it.toList().id }
        val areInLists = tasks.orEmpty().map { it.toTask().listId }.all { lists == null || it == null || it in ids }
        // The last numbers would leave none for a new list.
        return areInLists && ids.distinct() == ids && ids.all { it in 1..Int.MAX_VALUE }
    }

    /**
     * The tasks and the notes get new ids, so that a reminder of a task from before is never taken for one of theirs. The
     * lists keep theirs, because the modules of the file point to them.
     */
    private fun Parts.withNewIds() = copy(
        // Without the lists of the file, its numbers say nothing.
        tasks = tasks?.map { it.copy(id = null, list = it.list.takeIf { lists != null }) },
        notes = notes?.map { it.copy(id = null) }
    )

    /** @param key null when nothing is being replaced. */
    @Serializable
    private data class Pending(val key: String? = null, val keyAfter: String? = null, val parts: Parts = Parts())

    /** @param key the one that the layout has for the same import, or null when nothing is kept. */
    @Serializable
    private data class Kept(val key: String? = null, val parts: Parts = Parts())

    companion object {
        /** Far more than anyone writes by hand, and little enough to be read at once. */
        const val MAX_BYTES = 16 * 1024 * 1024

        /** Anything, because the apps that have files do not agree on the type of this one. */
        val FileTypes = arrayOf("*/*")
    }
}

/** Never reads more than [most] bytes, whatever the size that its app says. */
private fun InputStream.readUpTo(most: Int): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (content.size() < most) {
        val count = read(buffer, 0, minOf(buffer.size, most - content.size()))
        if (count < 0) break
        content.write(buffer, 0, count)
    }
    return content.toByteArray()
}
