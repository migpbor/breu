package dev.migpbor.breu.data.library

import android.net.Uri
import dev.migpbor.breu.data.books.tagKey
import dev.migpbor.breu.data.koreader.BookProgress
import java.text.Collator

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

/** The books with one [tag], or without any when it is null. */
data class TagSection(val tag: String?, val books: List<LibraryBook>)

/**
 * One section for each tag, in alphabetical order, and then the books without one. A book is in the section of each of
 * its tags. The spelling that most books have is the one of the section. Empty when no book has a tag.
 */
fun List<LibraryBook>.byTag(): List<TagSection> {
    val spellings = flatMap { book -> book.tags.orEmpty().map { it to book } }.groupBy { (tag, _) -> tagKey(tag) }
    if (spellings.isEmpty()) return emptyList()
    val sections = spellings.values.map { tagged ->
        val uses = tagged.groupingBy { (tag, _) -> tag }.eachCount()
        // Of two that are as common, always the same one, whichever book was opened last.
        val tag = uses.keys.sorted().maxBy(uses::getValue)
        TagSection(tag, tagged.map { (_, book) -> book })
    }
    val byName = compareBy<TagSection, String>(Collator.getInstance()) { it.tag.orEmpty() }.thenBy { it.tag }
    val untagged = filter { it.tags.isNullOrEmpty() }
    return sections.sortedWith(byName) + listOfNotNull(TagSection(null, untagged).takeIf { untagged.isNotEmpty() })
}

/** The cover of a book, which [LibrarySource.cover] reads. */
sealed interface LibraryCover {
    /** The book was not read yet. */
    data object NotRead : LibraryCover

    data object None : LibraryCover

    /** [id] changes when the book does. */
    data class Saved(internal val id: String) : LibraryCover
}
