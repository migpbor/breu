package dev.migpbor.breu.data.books

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A file of `resources/epub`. The package documents there are zipped into books here. */
fun epubResource(name: String): ByteArray =
    checkNotNull(Epubs::class.java.getResourceAsStream("/epub/$name")).use { it.readBytes() }

private object Epubs

fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        files.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content)
        }
    }
    return bytes.toByteArray()
}

/** A book with the package document [opf] and more [files]. */
fun epub(opf: ByteArray, vararg files: Pair<String, ByteArray>): ByteArray =
    zip("META-INF/container.xml" to epubResource("container.xml"), "OEBPS/content.opf" to opf, *files)

fun image(
    color: Int,
    width: Int = 60,
    height: Int = 90,
    format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
): ByteArray {
    val bytes = ByteArrayOutputStream()
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(format, 100, bytes)
    return bytes.toByteArray()
}

/** Stands for Android's own files, as [EpubSource] sees them. The path of a document is its name in [folder]. */
class FakeDocuments : ContentProvider() {
    lateinit var folder: File

    /** How many times a book was opened. */
    var opened = 0

    /** Sizes to claim instead of the real ones. */
    val claimedSizes = mutableMapOf<String, Long?>()

    var queryFailure: RuntimeException? = null

    fun uri(name: String): Uri = Uri.parse("content://$AUTHORITY/$name")

    private fun file(uri: Uri) = File(folder, checkNotNull(uri.lastPathSegment))

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        queryFailure?.let { throw it }
        val cursor = MatrixCursor(arrayOf(Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED))
        val file = file(uri)
        if (file.isFile) {
            val size = if (file.name in claimedSizes) claimedSizes[file.name] else file.length()
            cursor.addRow(arrayOf(size, file.lastModified()))
        }
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        opened++
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun onCreate() = true

    override fun getType(uri: Uri) = "application/epub+zip"

    override fun insert(uri: Uri, values: ContentValues?) = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        const val AUTHORITY = "dev.migpbor.breu.test.books"
    }
}
