package dev.migpbor.breu.data.books

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import android.util.LruCache
import dev.migpbor.breu.data.DataResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The books already read, in memory and in [folder]. Also remembers the damaged ones, so that they are not read again. */
internal class BookCache(private val folder: File) {
    /** @param coverLeftOut whether the book has a cover that is not in [result], because nobody needed it yet. */
    private class Entry(val version: FileVersion, val result: DataResult<EpubBook>, val coverLeftOut: Boolean) {
        fun has(cover: Boolean) = !cover || !coverLeftOut
    }

    private val memory = object : LruCache<Uri, Entry>(MAX_MEMORY_BYTES) {
        override fun sizeOf(key: Uri, value: Entry) =
            ENTRY_BYTES + ((value.result as? DataResult.Ok)?.value?.cover?.allocationByteCount ?: 0)
    }

    /**
     * What was read from this [version] of the file, or null. Without [withCover] no cover is decoded, and the result
     * may lack it. With it, the result is null when the cover was left out.
     */
    fun get(uri: Uri, version: FileVersion, withCover: Boolean): DataResult<EpubBook>? {
        val entry = memory.get(uri)?.takeIf { it.has(withCover) }
            ?: load(uri, withCover)?.also { memory.put(uri, it) }
        return entry?.takeIf { it.version == version && it.has(withCover) }?.result
    }

    /**
     * If the phone has no space left, the book stays only in memory.
     *
     * @param coverLeftOut whether the book has a cover that is not in [result].
     */
    fun put(uri: Uri, version: FileVersion, result: DataResult<EpubBook>, coverLeftOut: Boolean) {
        memory.put(uri, Entry(version, result, coverLeftOut))
        val book = (result as? DataResult.Ok)?.value
        val saved = SavedBook(
            version = version,
            valid = book != null,
            title = book?.title,
            author = book?.author,
            cover = book?.cover?.let(::encode),
            coverLeftOut = coverLeftOut
        )
        val file = AtomicFile(fileOf(uri))
        try {
            val output = file.startWrite()
            try {
                output.write(Json.encodeToString(saved).encodeToByteArray())
                file.finishWrite(output)
            } catch (e: IOException) {
                Log.w("Breu", "A book could not be saved in the cache", e)
                file.failWrite(output)
            }
        } catch (e: IOException) {
            Log.w("Breu", "The book cache could not be opened", e)
        }
        folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_FILES).forEach { it.delete() }
    }

    /** Null when the book was never saved or the saved file is damaged. */
    private fun load(uri: Uri, withCover: Boolean): Entry? = try {
        val saved = Json.decodeFromString<SavedBook>(AtomicFile(fileOf(uri)).readFully().decodeToString())
        val cover = saved.cover?.takeIf { withCover }?.let(::decode)
        when {
            !saved.valid -> Entry(saved.version, DataResult.Invalid, coverLeftOut = false)

            withCover && saved.cover != null && cover == null -> null

            else -> Entry(
                saved.version,
                DataResult.Ok(EpubBook(saved.title, saved.author, cover)),
                coverLeftOut = saved.coverLeftOut || (saved.cover != null && cover == null)
            )
        }
    } catch (_: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "A book in the cache is damaged", e)
        null
    }

    private fun fileOf(uri: Uri): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(uri.toString().encodeToByteArray())
        return File(folder, "${hash.toHexString()}.json")
    }

    private fun encode(cover: Bitmap): String {
        val bytes = ByteArrayOutputStream()
        cover.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    private fun decode(cover: String): Bitmap? {
        val bytes = Base64.getDecoder().decode(cover)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    internal companion object {
        /** More than the current and recent books. The books saved first go first. */
        const val MAX_FILES = 40

        private const val JPEG_QUALITY = 90
        private const val ENTRY_BYTES = 1024

        /** Room for about 12 covers of the largest size. */
        private const val MAX_MEMORY_BYTES = 16 * 1024 * 1024
    }
}

/** One file holds everything, so that a cover never goes with the title of another version. */
@Serializable
private class SavedBook(
    val version: FileVersion,
    val valid: Boolean,
    val title: String? = null,
    val author: String? = null,
    /** A JPEG in Base64. */
    val cover: String? = null,
    /** The book has a cover, but only its title was needed so far. */
    val coverLeftOut: Boolean = false
)
