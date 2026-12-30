package dev.migpbor.breu.data.library

import dev.migpbor.breu.data.books.tagKey
import java.text.Collator
import java.text.Normalizer

/** [Recent] is the order of [Library.books], and [Own] the one that the user made, as [OwnOrder] says. */
enum class BookOrder { Recent, Title, Author, Own }

/**
 * What [BookOrder.Own] is now.
 *
 * @param places null when there are none.
 * @param before the order of the books without a place, which come last.
 */
data class OwnOrder(val places: BookPlaces? = null, val before: BookOrder = BookOrder.Recent)

/** What the books are separated by. */
enum class BookSeparation { Nothing, Tag, Author }

/** Which books are shown. */
sealed interface TagFilter {
    data object Everything : TagFilter

    data object Untagged : TagFilter

    data class Tagged(val tag: String) : TagFilter
}

/** The books of one tag or author with its [name], or the ones without any when it is null. */
data class BookSection(val name: String?, val books: List<LibraryBook>)

/**
 * Puts the books of a library in order, separates them and leaves some out. Compares text as [LibrarySource] does.
 *
 * @param library every book, in the order of [Library.books]. The names of the tags and of the authors come from all of
 * them, so they are the same whichever books are shown.
 */
class BookOrganizer(private val library: List<LibraryBook>, private val own: OwnOrder = OwnOrder()) {
    private val tagNames = Names(library) { it.tags.orEmpty() }
    private val authorNames by lazy { Names(library) { listOfNotNull(it.authorName) } }

    /** Of the whole library, in alphabetical order, each with the spelling that most books have. */
    val tags: List<String> = tagNames.all

    /** Whether some book was not read yet, and so may have a tag that [tags] does not. */
    val isReading: Boolean = library.any { it.tags == null }

    /**
     * What to show for the [saved] filter. Everything when no book has what it asks for any more, which is only known
     * once all of them were read.
     */
    fun filterInUse(saved: TagFilter): TagFilter = when (saved) {
        TagFilter.Everything -> saved

        // Without any tag it would say nothing.
        TagFilter.Untagged -> if (tags.isEmpty() && !isReading) TagFilter.Everything else saved

        is TagFilter.Tagged ->
            tagNames.spellingOf(saved.tag)?.let(TagFilter::Tagged)
                ?: if (isReading) saved else TagFilter.Everything
    }

    /** Those of [books], some of the library, that the [filter] lets through, in the [order]. */
    fun shown(books: List<LibraryBook>, order: BookOrder, filter: TagFilter): List<LibraryBook> {
        val kept = when (filter) {
            TagFilter.Everything -> books

            TagFilter.Untagged -> books.filter { it.tags.isNullOrEmpty() }

            is TagFilter.Tagged -> {
                val key = tagKey(filter.tag)
                books.filter { book -> book.tags.orEmpty().any { tagKey(it) == key } }
            }
        }
        return kept.inOrder(order)
    }

    /** The whole library in the order that the user made. */
    fun inOwnOrder(): List<LibraryBook> = library.inOrder(BookOrder.Own)

    private fun List<LibraryBook>.inOrder(order: BookOrder): List<LibraryBook> = when (order) {
        BookOrder.Recent -> this

        BookOrder.Title -> sortedWith(byTitle())

        BookOrder.Author -> sortedWith(byAuthor())

        BookOrder.Own -> {
            val first = if (own.before == BookOrder.Own) this else inOrder(own.before)
            first.sortedBy { own.places?.of(it) ?: Int.MAX_VALUE }
        }
    }

    /** By the same spelling for all books of an author, so that they are together and by title. */
    private fun byAuthor(): Comparator<LibraryBook> = compareBy<LibraryBook> { it.authorName == null }
        .thenBy(Collator.getInstance()) { book -> book.authorName?.let(authorNames::spellingOf).orEmpty() }
        .then(byTitle())

    /**
     * The [books] that [shown] gave, in the same order inside each section. A book is in the section of each of its tags,
     * but with a filter for one tag that is the only section. Empty when there is nothing to separate by in the library.
     */
    fun sections(books: List<LibraryBook>, separation: BookSeparation, filter: TagFilter): List<BookSection> =
        when (separation) {
            BookSeparation.Nothing -> emptyList()

            BookSeparation.Tag -> tagNames.sections(books).let { sections ->
                if (filter is TagFilter.Tagged) sections.filter { it.name == filter.tag } else sections
            }

            BookSeparation.Author -> authorNames.sections(books)
        }
}

/** The names that [namesOf] gives for the [library], in alphabetical order. Upper and lower case are the same one. */
private class Names(library: List<LibraryBook>, private val namesOf: (LibraryBook) -> List<String>) {
    /** By their [tagKey]. */
    private val spellings: Map<String, String> = library.flatMap(namesOf).groupBy(::tagKey)
        .mapValues { (_, same) ->
            val uses = same.groupingBy { it }.eachCount()
            // Of two that are as common, always the same one, whichever book was opened last.
            uses.keys.sorted().maxBy(uses::getValue)
        }
        .toList()
        .sortedWith(compareBy<Pair<String, String>, String>(Collator.getInstance()) { it.second }.thenBy { it.second })
        .toMap()

    val all = spellings.values.toList()

    fun spellingOf(name: String): String? = spellings[tagKey(name)]

    /** One for each name that a book of [books] has, and then the ones without any. Empty when the library has none. */
    fun sections(books: List<LibraryBook>): List<BookSection> {
        if (spellings.isEmpty()) return emptyList()
        val named = mutableMapOf<String, MutableList<LibraryBook>>()
        val unnamed = mutableListOf<LibraryBook>()
        for (book in books) {
            val keys = namesOf(book).map(::tagKey).distinct()
            if (keys.isEmpty()) unnamed += book
            keys.forEach { named.getOrPut(it, ::mutableListOf) += book }
        }
        return spellings.mapNotNull { (key, name) -> named[key]?.let { BookSection(name, it) } } +
            listOfNotNull(BookSection(null, unnamed).takeIf { unnamed.isNotEmpty() })
    }
}

/** An accent can be a part of its letter or a sign of its own, which look the same. The tags already have only one. */
private val LibraryBook.authorName: String?
    get() = author?.takeIf(String::isNotBlank)?.let { Normalizer.normalize(it.trim(), Normalizer.Form.NFC) }

private fun byTitle(): Comparator<LibraryBook> =
    compareBy<LibraryBook, String>(Collator.getInstance()) { it.title }.thenBy { it.uri.toString() }
