package dev.migpbor.breu.preview

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import dev.migpbor.breu.data.DataResult

data class BookFile(val uri: Uri, val name: String, val type: String)

/** The EPUBs directly inside [folder], which the user picked, sorted by name. */
internal fun ContentResolver.booksIn(folder: Uri): DataResult<List<BookFile>> {
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
    return try {
        val children =
            DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val books = query(children, columns, null, null, null)?.use {
            buildList {
                while (it.moveToNext()) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0))
                    add(BookFile(uri, it.getString(1), it.getString(2)))
                }
            }
        }
        when {
            books == null -> DataResult.Invalid
            else -> DataResult.Ok(books.filter { it.name.endsWith(".epub", ignoreCase = true) }.sortedBy { it.name })
        }
    } catch (e: RuntimeException) {
        // The folder is gone, access was removed, or the app that owns the files failed.
        Log.w("Breu", "The folder could not be read", e)
        DataResult.Invalid
    }
}
