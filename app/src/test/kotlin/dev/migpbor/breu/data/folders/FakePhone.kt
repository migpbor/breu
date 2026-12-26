package dev.migpbor.breu.data.folders

import android.app.Application
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric

/** Where the internal storage is on a phone, and so in the paths that KOReader writes. */
const val STORAGE = "/storage/emulated/0"

/**
 * Stands for Android's own files. The internal storage is [root]. Like Android, it refuses a folder that Breu has no
 * access to, and answers null or an error for what is not there.
 */
class FakePhone : ContentProvider() {
    lateinit var root: File

    /** The paths of the files that were opened, in order. */
    val opened = mutableListOf<String>()

    /** The folders that the picker gave to this run of the app. */
    private val picked = mutableSetOf<Uri>()

    private val resolver: ContentResolver
        get() = ApplicationProvider.getApplicationContext<Application>().contentResolver

    /** What the picker answers for a folder of the internal storage. */
    fun pick(path: String): Uri = tree("primary:$path").also { picked += it }

    fun createFile(path: String) = File(root, path).run {
        parentFile?.mkdirs()
        writeText("")
    }

    fun createKoreader() = createFile("koreader/settings.reader.lua")

    /** As after a restart: only the access that Breu kept is left. */
    fun forgetPicks() = picked.clear()

    /** As when the user removes the access in Android's settings. */
    fun removeAccess(folder: Uri) {
        picked -= folder
        resolver.releasePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun kept(): Set<Uri> = resolver.persistedUriPermissions.map { it.uri }.toSet()

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val file = fileOf(uri) ?: return null
        val columns = projection ?: arrayOf(Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        return MatrixCursor(columns).apply {
            addRow(
                columns.map {
                    when (it) {
                        Document.COLUMN_MIME_TYPE -> typeOf(file)
                        Document.COLUMN_SIZE -> file.length()
                        Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                        else -> null
                    }
                }
            )
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = fileOf(uri) ?: throw FileNotFoundException("$uri")
        opened += file.toRelativeString(root)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    /** Null when the folder that the user picked is gone. */
    private fun fileOf(uri: Uri): File? {
        val treeId = DocumentsContract.getTreeDocumentId(uri)
        val tree = tree(treeId)
        if (tree !in picked && tree !in kept()) throw SecurityException("No access to $treeId")
        val id = DocumentsContract.getDocumentId(uri)
        val file = File(
            root,
            id.removePrefix("home:").let {
                if (it ==
                    id
                ) {
                    id.removePrefix("primary:")
                } else {
                    "Documents/$it"
                }
            }
        )
        if (!file.exists()) {
            if (id == treeId) return null
            throw IllegalArgumentException(FileNotFoundException(id))
        }
        return file
    }

    private fun typeOf(file: File) = when {
        file.isDirectory -> Document.MIME_TYPE_DIR
        file.extension == "epub" -> "application/epub+zip"
        file.extension == "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    override fun onCreate() = true

    override fun getType(uri: Uri) = fileOf(uri)?.let(::typeOf)

    override fun insert(uri: Uri, values: ContentValues?) = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private const val AUTHORITY = "com.android.externalstorage.documents"

        fun setUp(root: File): FakePhone =
            Robolectric.setupContentProvider(FakePhone::class.java, AUTHORITY).also { it.root = root }

        fun tree(id: String, authority: String = AUTHORITY): Uri = DocumentsContract.buildTreeDocumentUri(authority, id)
    }
}
