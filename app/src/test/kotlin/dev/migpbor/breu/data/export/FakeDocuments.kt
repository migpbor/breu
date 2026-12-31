package dev.migpbor.breu.data.export

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric

/** Stands for the app that has the files that the user chooses, all of them in [root]. */
class FakeDocuments : ContentProvider() {
    lateinit var root: File

    /** Every byte that is written fails, as on a phone without room. */
    var isFull = false
    var canOpen = true
    var canDelete = true

    /** What happens while a file is being opened. */
    var onOpen: () -> Unit = {}

    /** As the picker, which makes the file before it answers. */
    fun create(name: String): Uri {
        File(root, name).writeText("")
        return DocumentsContract.buildDocumentUri(AUTHORITY, name)
    }

    private fun fileOf(uri: Uri) = File(root, DocumentsContract.getDocumentId(uri))

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        onOpen()
        if (!canOpen) throw FileNotFoundException("$uri")
        val file = fileOf(uri)
        if (!isFull) return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        file.writeText("{")
        return ParcelFileDescriptor.open(File("/dev/full"), ParcelFileDescriptor.MODE_READ_WRITE)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor = MatrixCursor(arrayOf(DocumentsContract.Document.COLUMN_SIZE)).apply {
        addRow(arrayOf(fileOf(uri).length()))
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        check(method == "android:deleteDocument") { method }
        @Suppress("DEPRECATION")
        val uri = checkNotNull(extras?.getParcelable<Uri>("uri"))
        if (!canDelete) throw IllegalStateException("Failed to delete $uri")
        fileOf(uri).delete()
        return Bundle()
    }

    override fun onCreate() = true

    override fun getType(uri: Uri) = "application/json"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val AUTHORITY = "dev.migpbor.breu.documents"

        fun setUp(root: File): FakeDocuments =
            Robolectric.setupContentProvider(FakeDocuments::class.java, AUTHORITY).also { it.root = root }
    }
}
