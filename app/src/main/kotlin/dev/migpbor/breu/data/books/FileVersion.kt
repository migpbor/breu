package dev.migpbor.breu.data.books

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract.Document
import android.util.Log
import kotlinx.serialization.Serializable

/** Changes when the file does. Zero stands for what the owner of the file does not tell. */
@Serializable
internal data class FileVersion(val size: Long, val modified: Long) {
    val isKnown: Boolean
        get() = size > 0 && modified > 0
}

/** The version of the document [uri], without opening it. Null when there is no such file. Fails without access. */
internal fun ContentResolver.versionOf(uri: Uri): FileVersion? {
    val columns = arrayOf(Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    val cursor = try {
        query(uri, columns, null, null, null)
    } catch (e: IllegalArgumentException) {
        // How Android's own provider answers for a deleted file in a folder that the user picked.
        Log.w("Breu", "A file is gone", e)
        null
    }
    return cursor?.use {
        if (!it.moveToFirst()) return null
        FileVersion(size = it.long(Document.COLUMN_SIZE), modified = it.long(Document.COLUMN_LAST_MODIFIED))
    }
}

private fun Cursor.long(column: String): Long {
    val index = getColumnIndex(column)
    return if (index < 0 || isNull(index)) 0 else getLong(index)
}
