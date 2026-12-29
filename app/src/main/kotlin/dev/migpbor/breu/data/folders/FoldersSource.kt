package dev.migpbor.breu.data.folders

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.core.net.toUri
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SystemScreen
import dev.migpbor.breu.data.books.FileVersion
import dev.migpbor.breu.data.keepCorruptCopy
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/**
 * The KOReader folder and the books folders that the user picked, saved as JSON in [file]. Only reads them, and only
 * in the internal storage, whose path is [storage]. No other source may keep access to documents, because this one
 * gives up what it does not know. Works in [scope]. Create only one per file.
 */
class FoldersSource(context: Context, file: File, private val storage: File, private val scope: CoroutineScope) {
    private val resolver = context.contentResolver
    private val dataStore =
        DataStoreFactory.create(serializer = FoldersSerializer(file), scope = scope, produceFile = { file })

    /** Saving and giving up access never overlap, so that a saved folder always keeps its access. */
    private val saving = Mutex()

    /** What the user picked so far, also while a folder is missing. Invalid as [chosen]. */
    val choice: Flow<DataResult<FolderChoice>> =
        dataStore.data.map { it.toResult() }.catch {
            Log.w("Breu", "The chosen folders could not be read", it)
            emit(DataResult.Invalid)
        }

    /** Missing until the user chooses all of them. Invalid when the saved choice is damaged, until the next one. */
    val chosen: Flow<DataResult<Folders>> = choice.map { choice ->
        when (choice) {
            is DataResult.Ok -> choice.value.complete?.let { DataResult.Ok(it) } ?: DataResult.Missing
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }
    }

    /** Android's folder picker, open where the folder usually is. */
    fun picker(use: FolderUse) = SystemScreen { activity, requestCode ->
        val usual = when (use) {
            FolderUse.Koreader -> documentId("koreader")
            FolderUse.Books -> documentId("Books")
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(STORAGE_AUTHORITY, usual))
        try {
            activity.startActivityForResult(intent, requestCode)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This phone has no folder picker", e)
            false
        }
    }

    /** What is wrong with [folder] now, if anything. */
    suspend fun state(folder: Uri, use: FolderUse): FolderState = inScope { stateOf(folder, use) }

    /**
     * Keeps read access to a [folder] that the picker just gave, if it is [FolderState.Ready]. Call [change] to choose
     * it, or [releaseUnused] if the user gives up.
     */
    suspend fun keep(folder: Uri, use: FolderUse): FolderState = inScope {
        val state = stateOf(folder, use)
        if (state != FolderState.Ready) return@inScope state
        try {
            // The picker offers write access too, which is never kept.
            resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            state
        } catch (e: SecurityException) {
            Log.w("Breu", "Access to a folder could not be kept", e)
            FolderState.Unreadable
        }
    }

    /**
     * Saves what [change] makes of the choice, which can be without a folder, and gives up access to every other folder.
     * Invalid when it could not be saved.
     */
    suspend fun change(change: (FolderChoice) -> FolderChoice): DataResult<Unit> = inScope {
        saving.withLock {
            val before = (choice.first() as? DataResult.Ok)?.value ?: FolderChoice()
            val after = change(before)
            val readable = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }
            // The setup was cancelled in the meantime. A folder saved earlier may have lost its access.
            if (after.all.any { it !in before.all && it !in readable }) return@withLock DataResult.Invalid
            try {
                dataStore.updateData { SavedFolders(after.koreader?.toString(), after.books.map(Uri::toString)) }
                releaseAllExcept(after.all)
                DataResult.Ok(Unit)
            } catch (e: IOException) {
                Log.w("Breu", "The chosen folders could not be saved", e)
                DataResult.Invalid
            }
        }
    }

    /** Gives up access to the folders that were kept but not saved. */
    suspend fun releaseUnused(): Unit = inScope {
        saving.withLock {
            // When the choice cannot be read, nothing tells which ones are in use.
            val saved = choice.first()
            if (saved is DataResult.Ok) releaseAllExcept(saved.value.all)
        }
    }

    /**
     * The file at [path], as KOReader wrote it, if it is inside a chosen folder. Never looks for a similar name.
     * Missing when it is not there, is outside those folders, or none was chosen. Invalid when it cannot be read.
     */
    suspend fun find(path: String): DataResult<Uri> = inScope {
        when (val saved = chosen.first()) {
            is DataResult.Ok -> {
                val file = realPath(path)
                val results = saved.value.all.map { findIn(it, file) }
                results.firstOrNull { it is DataResult.Ok }
                    ?: results.firstOrNull { it is DataResult.Invalid }
                    ?: DataResult.Missing
            }

            DataResult.Missing -> DataResult.Missing

            DataResult.Invalid -> DataResult.Invalid
        }
    }

    /**
     * Whether [path], as KOReader wrote it, is in none of the chosen folders, whether or not the file still exists.
     * False while there are none.
     */
    suspend fun isOutside(path: String): Boolean = inScope {
        val folders = (chosen.first() as? DataResult.Ok)?.value?.all.orEmpty()
        val file = realPath(path)
        folders.isNotEmpty() && folders.mapNotNull(::pathOf).none(file::startsWith)
    }

    /** The file at the path [inside] the KOReader folder. Answers as [find] does. */
    suspend fun findInKoreader(inside: String): DataResult<Uri> = inScope {
        when (val saved = chosen.first()) {
            is DataResult.Ok -> {
                val folder = saved.value.koreader
                pathOf(folder)?.let { findIn(folder, it.resolve(inside).normalize()) } ?: DataResult.Missing
            }

            DataResult.Missing -> DataResult.Missing

            DataResult.Invalid -> DataResult.Invalid
        }
    }

    /**
     * What is right in the folder at the path [inside] the chosen [folder], without what is in the folders there.
     * Missing when there is no such folder. Invalid when it cannot be read.
     */
    suspend fun list(folder: Uri, inside: String = ""): DataResult<List<FolderEntry>> = inScope {
        try {
            val id = DocumentsContract.getDocumentId(documentIn(folder, inside))
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, id)
            val cursor = resolver.query(children, LISTED, null, null, null)
            cursor?.use { DataResult.Ok(it.entries(folder, inside)) } ?: DataResult.Missing
        } catch (e: IllegalArgumentException) {
            // How Android answers for a folder that is gone.
            Log.w("Breu", "A folder is gone", e)
            DataResult.Missing
        } catch (e: RuntimeException) {
            Log.w("Breu", "A folder could not be listed", e)
            DataResult.Invalid
        }
    }

    private fun Cursor.entries(folder: Uri, inside: String): List<FolderEntry> = buildList {
        while (moveToNext()) {
            val name = getString(0) ?: continue
            val path = if (inside.isEmpty()) name else "$inside/$name"
            val type = getString(1).orEmpty()
            add(
                FolderEntry(
                    uri = documentIn(folder, path),
                    name = name,
                    inside = path,
                    isFolder = type == Document.MIME_TYPE_DIR,
                    type = type,
                    // Zero for what is not told.
                    version = FileVersion(size = getLong(2), modified = getLong(3))
                )
            )
        }
    }

    /** The path in the phone of what is at the path [inside] the chosen [folder], or null outside the internal storage. */
    internal fun pathOf(folder: Uri, inside: String): File? = pathOf(folder)?.resolve(inside)?.normalize()

    /** The path of [folder] inside the internal storage, to show to the user. */
    fun nameOf(folder: Uri): String {
        val path = pathOf(folder) ?: return folder.lastPathSegment.orEmpty()
        return path.toRelativeString(storage).ifEmpty { "/" }
    }

    /** Goes on even if the screen that asked for it is gone. */
    private suspend fun <T> inScope(work: suspend CoroutineScope.() -> T): T = scope.async(block = work).await()

    private fun stateOf(folder: Uri, use: FolderUse): FolderState = try {
        when {
            pathOf(folder) == null -> FolderState.NotInternal
            typeOf(folder, inside = "") != Document.MIME_TYPE_DIR -> FolderState.Gone
            use == FolderUse.Koreader && KOREADER_CONTENT.all { typeOf(folder, it) == null } -> FolderState.NotKoreader
            else -> FolderState.Ready
        }
    } catch (e: RuntimeException) {
        // Access was removed, or the app that owns the files failed.
        Log.w("Breu", "A folder could not be read", e)
        FolderState.Unreadable
    }

    private fun findIn(folder: Uri, file: File): DataResult<Uri> {
        val path = pathOf(folder)
        // Compares whole names, so "Books 2" is not inside "Books".
        if (path == null || !file.startsWith(path)) return DataResult.Missing
        val inside = file.toRelativeString(path)
        return try {
            when (typeOf(folder, inside)) {
                null, Document.MIME_TYPE_DIR -> DataResult.Missing
                else -> DataResult.Ok(documentIn(folder, inside))
            }
        } catch (e: RuntimeException) {
            Log.w("Breu", "A file in a chosen folder could not be read", e)
            DataResult.Invalid
        }
    }

    /** The MIME type of what is at the path [inside] the folder, or null when there is nothing. */
    private fun typeOf(folder: Uri, inside: String): String? {
        val cursor = try {
            resolver.query(documentIn(folder, inside), arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)
        } catch (e: IllegalArgumentException) {
            // How Android answers for a file that is not in the folder.
            Log.w("Breu", "A file is gone", e)
            null
        }
        return cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    /** In the internal storage, the id of a document is its path. */
    internal fun documentIn(folder: Uri, inside: String): Uri {
        val id = DocumentsContract.getTreeDocumentId(folder)
        val separator = if (inside.isEmpty() || id.endsWith(":")) "" else "/"
        return DocumentsContract.buildDocumentUriUsingTree(folder, id + separator + inside)
    }

    /** Null when the folder is not in the internal storage. */
    private fun pathOf(folder: Uri): File? {
        if (folder.authority != STORAGE_AUTHORITY || !DocumentsContract.isTreeUri(folder)) return null
        return pathInStorage(DocumentsContract.getTreeDocumentId(folder))?.let { storage.resolve(it).normalize() }
    }

    /** Without `..`, which could lead out of a folder, and without the other name of the internal storage. */
    internal fun realPath(path: String): File {
        val file = File(path).normalize()
        return if (file.startsWith(SDCARD)) storage.resolve(file.toRelativeString(SDCARD)).normalize() else file
    }

    private fun releaseAllExcept(folders: List<Uri>) =
        resolver.persistedUriPermissions.map { it.uri }.filter { it !in folders }.forEach {
            try {
                resolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                Log.w("Breu", "Access to a folder was already gone", e)
            }
        }

    private companion object {
        /** One is enough. KOReader makes the folder on its first start, and writes the file only later. */
        val KOREADER_CONTENT = listOf("settings.reader.lua", "styletweaks")

        val LISTED = arrayOf(
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED
        )

        /** Another name of the internal storage, which KOReader may have written. */
        @SuppressLint("SdCardPath")
        val SDCARD = File("/sdcard")
    }
}

@Serializable
private data class SavedFolders(
    val koreader: String? = null,
    val books: List<String> = emptyList(),
    /** Whether the file is not valid. It stays as it is until the next choice replaces it. */
    @Transient val damaged: Boolean = false
) {
    fun toResult(): DataResult<FolderChoice> = if (damaged) {
        DataResult.Invalid
    } else {
        DataResult.Ok(FolderChoice(koreader?.toUri(), books.map(String::toUri)))
    }
}

private val FoldersJson = Json { ignoreUnknownKeys = true }

private class FoldersSerializer(private val file: File) : Serializer<SavedFolders> {
    override val defaultValue = SavedFolders()

    /** A file that is not valid is copied and counts as empty, so the user can choose again. */
    override suspend fun readFrom(input: InputStream): SavedFolders {
        val content = input.readBytes()
        return try {
            FoldersJson.decodeFromString(content.decodeToString())
        } catch (e: IllegalArgumentException) {
            Log.w("Breu", "The saved folders are not valid", e)
            file.keepCorruptCopy(content)
            SavedFolders(damaged = true)
        }
    }

    override suspend fun writeTo(t: SavedFolders, output: OutputStream) =
        output.write(FoldersJson.encodeToString(t).encodeToByteArray())
}
