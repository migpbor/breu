package dev.migpbor.breu.data.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import android.util.LruCache
import dev.migpbor.breu.data.books.FileVersion
import dev.migpbor.breu.data.books.TaggedEpub
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What was read of each book and of the files of KOReader beside it, in [folder], until the file changes. One file has the texts of
 * all books, so that the list is there at once, and each cover has its own. Everything that follows a file changes under
 * the lock of this object. Create only one per folder.
 */
internal class LibraryCache(private val folder: File) {
    private val index = AtomicFile(File(folder, INDEX))

    /** Null until the file is read. */
    private var known: SavedLibrary? = null
    private var changed = false

    private val covers = object : LruCache<String, Bitmap>(MAX_COVER_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    @Synchronized
    fun book(uri: Uri, version: FileVersion): SavedBook? =
        saved().books[uri.toString()]?.takeIf { it.version == version && version.isKnown }

    /**
     * Keeps what was read of the book, or null for one that is damaged, and gives it back. Without a size and a date
     * nothing would tell that the file changed, so it is then only given back, as when the phone has no space left.
     */
    @Synchronized
    fun put(uri: Uri, version: FileVersion, read: TaggedEpub?): SavedBook {
        val book = read?.book
        val id = book?.cover?.let { idOf(uri, version) }
        val isKept = id == null || save(id, book.cover)
        val saved = SavedBook(version, book?.title, book?.author, id.takeIf { isKept }, read?.tags.orEmpty())
        if (version.isKnown && isKept) {
            saved().books[uri.toString()] = saved
            changed = true
        }
        return saved
    }

    @Synchronized
    fun progress(uri: Uri, version: FileVersion): BookProgress? =
        saved().progress[uri.toString()]?.takeIf { it.version == version && version.isKnown }?.toProgress()

    /** What was last read, which may be older than the file. */
    @Synchronized
    fun lastProgress(uri: Uri): BookProgress? = saved().progress[uri.toString()]?.toProgress()

    @Synchronized
    fun put(uri: Uri, version: FileVersion, progress: BookProgress) {
        if (!version.isKnown) return
        val known = progress as? BookProgress.Known
        saved().progress[uri.toString()] =
            SavedProgress(version, known?.fraction, known?.status, unreadable = progress == BookProgress.Unreadable)
        changed = true
    }

    /** What the user wrote in KOReader, or null when it was not read from this [version] of the file. */
    @Synchronized
    fun edited(uri: Uri, version: FileVersion): SavedTags? =
        saved().edited[uri.toString()]?.takeIf { it.version == version && version.isKnown }

    /** What was last read, which may be older than the file. */
    @Synchronized
    fun lastEdited(uri: Uri): SavedTags? = saved().edited[uri.toString()]

    @Synchronized
    fun put(uri: Uri, tags: SavedTags) {
        if (!tags.version.isKnown) return
        saved().edited[uri.toString()] = tags
        changed = true
    }

    /** The cover if it is in memory, so that a list can draw it at once. */
    fun coverInMemory(id: String): Bitmap? = covers.get(id)

    /** Null when Android cleaned the cache. The book is then read again on the next visit. */
    @Synchronized
    fun cover(id: String): Bitmap? {
        coverInMemory(id)?.let { return it }
        BitmapFactory.decodeFile(File(folder, id).path)?.let {
            covers.put(id, it)
            return it
        }
        if (saved().books.values.removeAll { it.cover == id }) changed = true
        return null
    }

    /** Forgets the books and the files of KOReader that are not in these, which are all that there are. */
    @Synchronized
    fun keepOnly(books: Set<Uri>, progress: Set<Uri>, edited: Set<Uri>) {
        val saved = saved()
        val bookIds = books.map(Uri::toString).toSet()
        val progressIds = progress.map(Uri::toString).toSet()
        val editedIds = edited.map(Uri::toString).toSet()
        if (saved.books.keys.retainAll(bookIds) or
            saved.progress.keys.retainAll(progressIds) or
            saved.edited.keys.retainAll(editedIds)
        ) {
            changed = true
        }
        val used = saved.books.values.mapNotNull { it.cover }.toSet()
        folder.listFiles().orEmpty().filter { it.name.endsWith(COVER) && it.name !in used }.forEach { it.delete() }
    }

    /** Writes the texts if any changed. When it fails, the books are read again after a restart. */
    @Synchronized
    fun save() {
        if (!changed) return
        folder.mkdirs()
        try {
            val output = index.startWrite()
            try {
                output.write(Json.encodeToString(saved()).encodeToByteArray())
                index.finishWrite(output)
                changed = false
            } catch (e: IOException) {
                Log.w("Breu", "The library could not be saved", e)
                index.failWrite(output)
            }
        } catch (e: IOException) {
            Log.w("Breu", "The library cache could not be opened", e)
        }
    }

    private fun saved(): SavedLibrary = known ?: load().also { known = it }

    private fun load(): SavedLibrary = try {
        Json.decodeFromString<SavedLibrary>(index.readFully().decodeToString())
    } catch (_: IOException) {
        SavedLibrary()
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The library cache is damaged", e)
        SavedLibrary()
    }

    private fun save(id: String, cover: Bitmap): Boolean = try {
        folder.mkdirs()
        File(folder, id).outputStream().use { cover.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    } catch (e: IOException) {
        Log.w("Breu", "A cover could not be saved", e)
        false
    }

    private fun idOf(uri: Uri, version: FileVersion): String {
        val text = "$uri ${version.size} ${version.modified}"
        return MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).toHexString() + COVER
    }

    private companion object {
        const val INDEX = "library.json"
        const val COVER = ".jpg"
        const val JPEG_QUALITY = 85

        /** Room for about 70 covers of the largest size. */
        const val MAX_COVER_BYTES = 24 * 1024 * 1024
    }
}

@Serializable
private class SavedLibrary(
    val books: MutableMap<String, SavedBook> = mutableMapOf(),
    val progress: MutableMap<String, SavedProgress> = mutableMapOf(),
    val edited: MutableMap<String, SavedTags> = mutableMapOf()
)

/** Without a title, an author and a cover when the book is damaged. */
@Serializable
internal class SavedBook(
    val version: FileVersion,
    val title: String?,
    val author: String?,
    val cover: String?,
    /** Null when an earlier version of Breu read the book, which then is read once more. */
    val tags: List<String>? = null
)

/** The [tags] that the user gave a book in KOReader. Null when the file is only about something else, or damaged. */
@Serializable
internal class SavedTags(val version: FileVersion, val tags: List<String>?)

@Serializable
private class SavedProgress(
    val version: FileVersion,
    val fraction: Double?,
    /** Null when the file says nothing about the reading. */
    val status: BookStatus?,
    val unreadable: Boolean
) {
    fun toProgress(): BookProgress = when {
        unreadable -> BookProgress.Unreadable
        status == null -> BookProgress.NotSaved
        else -> BookProgress.Known(fraction, status)
    }
}
