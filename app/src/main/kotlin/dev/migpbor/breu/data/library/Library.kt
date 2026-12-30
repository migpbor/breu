package dev.migpbor.breu.data.library

import android.net.Uri
import dev.migpbor.breu.data.koreader.BookProgress

/** Every book of the chosen folders, the last opened first and then the others by title. */
data class Library(val books: List<LibraryBook>)

/** A book of the library. [uri] and [type] are what `KoreaderApp.open` needs. */
data class LibraryBook(
    val uri: Uri,
    /** The MIME type. */
    val type: String,
    /** The file name when the book does not tell its title, is not an EPUB or cannot be read, and until it is read. */
    val title: String,
    val author: String?,
    val cover: LibraryCover,
    val progress: BookProgress,
    /** What the user wrote in KOReader, or else what is in the book. Null until it is read. */
    val tags: List<String>?
)

/** The cover of a book, which [LibrarySource.cover] reads. */
sealed interface LibraryCover {
    /** The book was not read yet. */
    data object NotRead : LibraryCover

    data object None : LibraryCover

    /** [id] changes when the book does. */
    data class Saved(internal val id: String) : LibraryCover
}
