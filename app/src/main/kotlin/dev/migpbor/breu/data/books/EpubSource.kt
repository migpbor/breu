package dev.migpbor.breu.data.books

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What a book says about itself. Each value is null when the book does not have it, and the cover also when Android cannot show it. */
class EpubBook(
    val title: String?,
    /** The first one, when there are several. */
    val author: String?,
    /** A small copy, in its own colors. */
    val cover: Bitmap?
)

/** A book with its [tags], which only the list of every book needs. */
internal class TaggedEpub(val book: EpubBook, val tags: List<String>)

/**
 * Reads EPUB files that the user gave access to, on [dispatcher]. Each is read once and kept in [folder], a private
 * folder that only this source uses, until the file changes. Create only one.
 */
class EpubSource(context: Context, private val folder: File, private val dispatcher: CoroutineDispatcher) {
    private val resolver = context.contentResolver
    private val cache = BookCache(folder)

    /** One book at a time, so that two modules never read the same one twice and there is only one copy on the phone. */
    private val reading = Mutex()

    /**
     * The book in the document [uri]. Missing when there is no such file. Invalid when it cannot be opened, is not an
     * EPUB, is damaged or too large, or points outside itself.
     */
    suspend fun book(uri: Uri): DataResult<EpubBook> = safely { read(uri, withCover = true) }

    /**
     * Only the title of the [book] in the document [uri], or null when it has none. Decodes no cover: a book that was
     * never read before is then read again when its cover is needed.
     */
    suspend fun title(uri: Uri): DataResult<String?> = safely {
        when (val read = read(uri, withCover = false)) {
            is DataResult.Ok -> DataResult.Ok(read.value.title)
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }
    }

    /**
     * The [book] in the document [uri] with its tags and a cover of at most [maxWidth] x [maxHeight], or null when the file is not an
     * EPUB, is damaged or too large, which only another version of it can change. Invalid when it could not be opened
     * now. Reads the file each time and keeps nothing, because the list of every book has a cache of its own.
     */
    internal suspend fun bookForList(uri: Uri, maxWidth: Int, maxHeight: Int): DataResult<TaggedEpub?> = safely {
        val version = resolver.versionOf(uri) ?: return@safely DataResult.Missing
        val contents = if (version.size > MAX_BOOK_BYTES) null else withCopy(uri, ::readEpub)
        DataResult.Ok(
            contents?.let {
                val cover = it.cover?.let { image -> smallCover(image, maxWidth, maxHeight) }
                TaggedEpub(EpubBook(it.title, it.author, cover), it.tags)
            }
        )
    }

    private suspend fun <T> safely(read: () -> DataResult<T>): DataResult<T> = withContext(dispatcher) {
        reading.withLock {
            try {
                read()
            } catch (e: FileNotFoundException) {
                Log.w("Breu", "A book is gone", e)
                DataResult.Missing
            } catch (e: IOException) {
                Log.w("Breu", "A book could not be copied", e)
                DataResult.Invalid
            } catch (e: RuntimeException) {
                // Access was removed, or the app that owns the file failed.
                Log.w("Breu", "A book could not be opened", e)
                DataResult.Invalid
            }
        }
    }

    private fun read(uri: Uri, withCover: Boolean): DataResult<EpubBook> {
        val version = resolver.versionOf(uri) ?: return DataResult.Missing
        if (version.size > MAX_BOOK_BYTES) return DataResult.Invalid
        cache.get(uri, version, withCover)?.let { return it }
        val contents = withCopy(uri, ::readEpub)
        val result = if (contents == null) {
            DataResult.Invalid
        } else {
            DataResult.Ok(
                EpubBook(contents.title, contents.author, contents.cover?.takeIf { withCover }?.let(::smallCover))
            )
        }
        // Without a size and a date, nothing would tell that the file changed.
        if (version.isKnown) cache.put(uri, version, result, coverLeftOut = !withCover && contents?.cover != null)
        return result
    }

    /** Runs [use] on a private copy, because a ZIP file can only be opened by its path. Null when the book is too large. */
    private fun <T> withCopy(uri: Uri, use: (File) -> T?): T? {
        folder.mkdirs()
        val copy = File(folder, "reading.epub")
        return try {
            val complete = resolver.openInputStream(uri)?.use { input ->
                copy.outputStream().use { input.copyUpTo(MAX_BOOK_BYTES, it) }
            }
            if (complete == true) use(copy) else null
        } finally {
            copy.delete()
        }
    }

    private companion object {
        const val MAX_BOOK_BYTES = 256L * 1024 * 1024
    }
}
