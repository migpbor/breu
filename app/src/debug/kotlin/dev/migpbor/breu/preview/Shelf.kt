package dev.migpbor.breu.preview

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.LuaData
import dev.migpbor.breu.data.koreader.readLua
import dev.migpbor.breu.modules.reading.problem
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the chosen folders hold now. */
internal class Shelf(
    val books: DataResult<List<BookFile>>,
    val problems: List<FolderProblem>,
    /** Null when KOReader opened no book yet, or its file is not in the chosen folders. */
    val current: BookFile?
)

internal suspend fun FoldersSource.shelf(chosen: Folders, resolver: ContentResolver): Shelf {
    val uses = listOf(chosen.koreader to FolderUse.Koreader) + chosen.books.map { it to FolderUse.Books }
    val problems = uses.mapNotNull { (folder, use) ->
        state(folder, use).problem?.let { FolderProblem(nameOf(folder), it) }
    }
    return withContext(Dispatchers.IO) {
        val books = chosen.books.map(resolver::booksIn).filterIsInstance<DataResult.Ok<List<BookFile>>>()
        Shelf(
            books = if (books.isEmpty()) DataResult.Invalid else DataResult.Ok(books.flatMap { it.value }),
            problems = problems,
            current = resolver.lastFile(chosen.koreader)?.let { path ->
                (find(path) as? DataResult.Ok)?.let { BookFile(it.value, path.substringAfterLast('/'), EPUB) }
            }
        )
    }
}

/** The path that KOReader wrote for the book it opened last. */
private fun ContentResolver.lastFile(koreader: Uri): String? = try {
    val id = "${DocumentsContract.getTreeDocumentId(koreader)}/settings.reader.lua"
    val settings = openInputStream(DocumentsContract.buildDocumentUriUsingTree(koreader, id))?.use(::readLua)
    ((settings as? DataResult.Ok)?.value?.fields?.get("lastfile") as? LuaData.Text)?.value
} catch (e: IOException) {
    Log.w("Breu", "KOReader's settings are gone", e)
    null
} catch (e: RuntimeException) {
    Log.w("Breu", "KOReader's settings could not be read", e)
    null
}

private const val EPUB = "application/epub+zip"
