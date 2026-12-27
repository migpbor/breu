package dev.migpbor.breu.data.koreader

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.STORAGE_AUTHORITY
import dev.migpbor.breu.data.folders.pathInStorage

/** The build of KOReader's GitHub releases. The one of F-Droid has another name and is not supported yet. */
const val KOREADER_PACKAGE = "org.koreader.launcher"

/** KOReader's own provider, whose folder [KOREADER_STORAGE] is the internal storage. */
private const val KOREADER_PROVIDER = "$KOREADER_PACKAGE.provider"
private const val KOREADER_STORAGE = "external"

/** The KOReader app on this phone. */
class KoreaderApp(private val context: Context) {
    fun isInstalled(): Boolean = context.packageManager.getLaunchIntentForPackage(KOREADER_PACKAGE) != null

    /**
     * Opens the document [book], of the MIME type [type], where the reader left it. Missing when KOReader is not
     * installed. Invalid when the book is gone or Breu may no longer read it. KOReader would then open its last book
     * without a word, so it is not started.
     *
     * KOReader looks for the real path of what it gets, and keeps the progress next to that file. Of a document of
     * Android's files, some phones give it a path that it cannot open, and then it also opens its last book. So the book
     * goes as a file of KOReader's own provider, which leads to the right path on every phone.
     */
    fun open(book: Uri, type: String): DataResult<Unit> {
        if (!isInstalled()) return DataResult.Missing
        if (!exists(book)) return DataResult.Invalid
        val intent = Intent(Intent.ACTION_VIEW).setPackage(KOREADER_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val own = inKoreader(book)
        if (own != null) {
            // KOReader needs no permission for its own provider, and Breu could not give one.
            intent.setDataAndType(own, type)
        } else {
            intent.setDataAndType(book, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent)
            DataResult.Ok(Unit)
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "KOReader is not installed", e)
            DataResult.Missing
        } catch (e: SecurityException) {
            Log.w("Breu", "The book cannot be shared with KOReader", e)
            DataResult.Invalid
        }
    }

    private fun exists(book: Uri): Boolean = try {
        context.contentResolver.query(book, arrayOf(Document.COLUMN_MIME_TYPE), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (e: RuntimeException) {
        // How Android answers for a file that is gone, and when access was removed.
        Log.w("Breu", "The book is gone or cannot be read", e)
        false
    }

    /** The [book] in KOReader's own provider. Null when it is not in the internal storage or there is no such provider. */
    private fun inKoreader(book: Uri): Uri? {
        if (book.authority != STORAGE_AUTHORITY) return null
        val path = pathInStorage(DocumentsContract.getDocumentId(book)) ?: return null
        if (context.packageManager.resolveContentProvider(KOREADER_PROVIDER, 0)?.packageName != KOREADER_PACKAGE) {
            return null
        }
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority(KOREADER_PROVIDER)
            .appendPath(KOREADER_STORAGE)
            .appendEncodedPath(Uri.encode(path, "/"))
            .build()
    }
}
