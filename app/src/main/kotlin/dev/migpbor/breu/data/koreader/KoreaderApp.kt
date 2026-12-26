package dev.migpbor.breu.data.koreader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import dev.migpbor.breu.data.DataResult

/** The build of KOReader's GitHub releases. The one of F-Droid has another name and is not supported yet. */
const val KOREADER_PACKAGE = "org.koreader.launcher"

/** The KOReader app on this phone. */
class KoreaderApp(private val context: Context) {
    fun isInstalled(): Boolean = context.packageManager.getLaunchIntentForPackage(KOREADER_PACKAGE) != null

    /**
     * Opens the document [book], of the MIME type [type], where the reader left it. Missing when KOReader is not
     * installed. Invalid when Breu may no longer read the book, and so cannot let KOReader read it.
     *
     * KOReader looks for the real path of the document, and keeps the progress next to that file. It makes a copy, with
     * its own progress, of a document that is not a file in the shared storage.
     */
    fun open(book: Uri, type: String): DataResult<Unit> {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(book, type)
            .setPackage(KOREADER_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
}
