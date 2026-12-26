package dev.migpbor.breu.preview

import android.content.ContentResolver
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.modules.reading.problem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the chosen folders hold now. */
internal class Shelf(val books: DataResult<List<BookFile>>, val problems: List<FolderProblem>)

internal suspend fun FoldersSource.shelf(chosen: Folders, resolver: ContentResolver): Shelf {
    val uses = listOf(chosen.koreader to FolderUse.Koreader) + chosen.books.map { it to FolderUse.Books }
    val problems = uses.mapNotNull { (folder, use) ->
        state(folder, use).problem?.let { FolderProblem(nameOf(folder), it) }
    }
    return withContext(Dispatchers.IO) {
        val books = chosen.books.map(resolver::booksIn).filterIsInstance<DataResult.Ok<List<BookFile>>>()
        Shelf(
            books = if (books.isEmpty()) DataResult.Invalid else DataResult.Ok(books.flatMap { it.value }),
            problems = problems
        )
    }
}
