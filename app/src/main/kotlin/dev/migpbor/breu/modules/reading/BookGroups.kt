package dev.migpbor.breu.modules.reading

import dev.migpbor.breu.data.library.LibraryBook
import dev.migpbor.breu.data.library.byTag

/** What is above some books of the library. */
internal sealed interface BookHeading {
    data class Stage(val stage: ReadingStage) : BookHeading

    /** @param tag null above the books that have none. */
    data class Tag(val tag: String?, val books: Int) : BookHeading
}

/**
 * The [books] below one [heading], or without one.
 *
 * @param id tells the groups of one list apart.
 */
internal data class BookGroup(val id: String, val heading: BookHeading?, val books: List<LibraryBook>) {
    /** A book can be in several groups. */
    fun keyOf(book: LibraryBook) = "$id ${book.uri}"
}

internal fun List<LibraryBook>.together() = listOf(BookGroup("", heading = null, books = this))

/** In the order of the books, which stays the same in each stage. */
internal fun List<LibraryBook>.groupedByStage() = groupBy { it.progress.stage }.toSortedMap().map { (stage, books) ->
    BookGroup(stage.name, BookHeading.Stage(stage), books)
}

/** Empty when no book has a tag. */
internal fun List<LibraryBook>.groupedByTag() = byTag().map { (tag, books) ->
    BookGroup(if (tag == null) "untagged" else "tag $tag", BookHeading.Tag(tag, books.size), books)
}

/**
 * Where each group begins in a list of all of them, in lines of [columns] books, and at the end how many lines there
 * are. A heading takes a line.
 */
internal fun List<BookGroup>.lines(columns: Int = 1): List<Int> = runningFold(0) { line, group ->
    line + (if (group.heading == null) 0 else 1) + (group.books.size + columns - 1) / columns
}
