package dev.migpbor.breu.data.library

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.library.TagFilter.Everything
import dev.migpbor.breu.data.library.TagFilter.Tagged
import dev.migpbor.breu.data.library.TagFilter.Untagged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookOrganizerTest {
    private fun book(title: String, vararg tags: String, author: String? = null) = LibraryBook(
        Uri.parse("content://books/$title"),
        "application/epub+zip",
        title,
        author,
        LibraryCover.None,
        BookProgress.NotSaved,
        tags.toList()
    )

    private fun List<LibraryBook>.titles() = map { it.title }

    /** What is on screen for the choices, as the module asks for it: each section, or all books below null. */
    private fun List<LibraryBook>.organized(
        order: BookOrder = BookOrder.Recent,
        by: BookSeparation = BookSeparation.Nothing,
        filter: TagFilter = Everything
    ): List<Pair<String?, List<String>>> {
        val organizer = BookOrganizer(this)
        val inUse = organizer.filterInUse(filter)
        val shown = organizer.shown(this, order, inUse)
        return organizer.sections(shown, by, inUse).map { it.name to it.books.titles() }
            .ifEmpty { listOf(null to shown.titles()) }
    }

    private fun sections(vararg books: LibraryBook) = books.toList().organized(by = BookSeparation.Tag)

    @Test
    fun theSectionsAreInAlphabeticalOrderAndTheBooksWithoutATagComeLast() = assertEquals(
        listOf("Água" to listOf("B"), "Contos" to listOf("D", "B"), "zen" to listOf("D"), null to listOf("C", "A")),
        sections(book("C"), book("D", "zen", "Contos"), book("A"), book("B", "Contos", "Água"))
    )

    @Test
    fun theMostCommonSpellingIsShownWhateverComesFirst() {
        val books = listOf(book("A", "ficção"), book("B", "Ficção"), book("C", "Ficção"))
        assertEquals(listOf("Ficção" to listOf("A", "B", "C")), sections(*books.toTypedArray()))
        // The same one for any order of the books, when both are as common.
        assertEquals("Ficção", sections(books[0], books[1]).single().first)
        assertEquals("Ficção", sections(books[1], books[0]).single().first)
    }

    @Test
    fun withoutAnyTagOrAuthorThereIsNoSection() {
        val books = listOf(book("A"), book("B").copy(tags = null))
        val organizer = BookOrganizer(books)
        BookSeparation.entries.forEach {
            assertEquals(it.name, emptyList<BookSection>(), organizer.sections(books, it, Everything))
        }
    }

    /** The last opened first, as the source gives them. */
    private val library = listOf(
        book("Senhora", "Romance", author = "josé de alencar"),
        book("Água Viva", "Ficção", "Romance", author = "Clarice Lispector"),
        book("Zero", author = "Ignácio de Loyola Brandão"),
        book("Bíblia"),
        book("Éramos Seis", "ficção", author = "Álvares"),
        book("Iracema", author = "José de Alencar")
    )

    @Test
    fun eachOrder() {
        assertEquals(listOf(null to library.titles()), library.organized(BookOrder.Recent))
        assertEquals(
            listOf(null to listOf("Água Viva", "Bíblia", "Éramos Seis", "Iracema", "Senhora", "Zero")),
            library.organized(BookOrder.Title)
        )
        // Two spellings are one author, whose books are by title, and a book without one is the last.
        assertEquals(
            listOf(null to listOf("Éramos Seis", "Água Viva", "Zero", "Iracema", "Senhora", "Bíblia")),
            library.organized(BookOrder.Author)
        )
    }

    @Test
    fun booksOfOneAuthorAreByTitleAndEqualTitlesNeverChangePlaces() {
        val books = listOf("Til", "Diva", "Éden", "Eco").map { book(it, author = "José") }
        assertEquals(listOf(null to listOf("Diva", "Eco", "Éden", "Til")), books.organized(BookOrder.Author))
        val same = listOf("b", "a").map { book("Contos").copy(uri = Uri.parse("content://$it")) }
        for (order in listOf(BookOrder.Title, BookOrder.Author)) {
            assertEquals(
                BookOrganizer(same).shown(same, order, Everything),
                BookOrganizer(same.reversed()).shown(same.reversed(), order, Everything)
            )
        }
    }

    @Test
    fun byAuthorTheBooksWithoutOneComeLast() = assertEquals(
        listOf(
            "Álvares" to listOf("Éramos Seis"),
            "Clarice Lispector" to listOf("Água Viva"),
            "Ignácio de Loyola Brandão" to listOf("Zero"),
            "José de Alencar" to listOf("Senhora", "Iracema"),
            null to listOf("Bíblia")
        ),
        library.organized(by = BookSeparation.Author)
    )

    /** The accent is a part of the letter in one, and a sign after it in the other. */
    @Test
    fun anAuthorWrittenInTwoWaysThatLookTheSameIsOne() {
        val books = listOf(book("A", author = "Jos\u00E9"), book("B", author = " Jose\u0301"), book("C", author = " "))
        assertEquals(
            listOf("José" to listOf("A", "B"), null to listOf("C")),
            books.organized(by = BookSeparation.Author)
        )
    }

    @Test
    fun theOrderAppliesInsideEachSection() {
        assertEquals(
            listOf(
                "Ficção" to listOf("Água Viva", "Éramos Seis"),
                "Romance" to listOf("Água Viva", "Senhora"),
                null to listOf("Bíblia", "Iracema", "Zero")
            ),
            library.organized(BookOrder.Title, BookSeparation.Tag)
        )
        assertEquals(
            listOf("Iracema", "Senhora"),
            library.organized(BookOrder.Title, BookSeparation.Author).single { it.first == "José de Alencar" }.second
        )
    }

    @Test
    fun theFilterLeavesOnlyTheBooksOfATagOrWithoutOne() {
        assertEquals(listOf(null to listOf("Água Viva", "Éramos Seis")), library.organized(filter = Tagged("FICÇÃO")))
        assertEquals(listOf(null to listOf("Zero", "Bíblia", "Iracema")), library.organized(filter = Untagged))
        assertEquals(
            listOf(null to listOf("Éramos Seis", "Água Viva")),
            library.organized(BookOrder.Author, filter = Tagged("Ficção"))
        )
    }

    @Test
    fun allThreeWorkTogether() {
        // The other tags of these books would bring back what was left out.
        assertEquals(
            listOf("Romance" to listOf("Água Viva", "Senhora")),
            library.organized(BookOrder.Title, BookSeparation.Tag, Tagged("romance"))
        )
        assertEquals(
            listOf("Clarice Lispector" to listOf("Água Viva"), "José de Alencar" to listOf("Senhora")),
            library.organized(BookOrder.Title, BookSeparation.Author, Tagged("Romance"))
        )
        assertEquals(
            listOf(null to listOf("Bíblia", "Iracema", "Zero")),
            library.organized(BookOrder.Title, BookSeparation.Tag, Untagged)
        )
    }

    /** As with a filter by reading state, which gives only some of the books. */
    @Test
    fun theNamesComeFromTheWholeLibrary() {
        val books = listOf(book("A", "ficção"), book("B", "Ficção"), book("C", "Ficção"), book("D"))
        val organizer = BookOrganizer(books)
        val sections = { some: List<LibraryBook> -> organizer.sections(some, BookSeparation.Tag, Everything) }
        assertEquals("Ficção", sections(books.take(1)).single().name)
        assertEquals("Without a tag", listOf(BookSection(null, books.takeLast(1))), sections(books.takeLast(1)))
    }

    @Test
    fun aFilterWhoseTagIsGoneShowsEveryBookOnceAllWereRead() {
        assertEquals(listOf(null to library.titles()), library.organized(filter = Tagged("Poesia")))
        val reading = library + book("Novo").copy(tags = null)
        assertEquals("It may be in a book to come", Tagged("Poesia"), reading.inUse(Tagged("Poesia")))
        assertTrue(BookOrganizer(reading).isReading)
        assertFalse(BookOrganizer(library).isReading)
        assertEquals("One that was found stays", Tagged("Ficção"), reading.inUse(Tagged("ficção")))
    }

    @Test
    fun withoutAnyTagTheFilterForThatShowsEverythingToo() {
        val untagged = listOf(book("A"), book("B"))
        assertEquals(Everything, untagged.inUse(Untagged))
        assertEquals(Untagged, (untagged + book("C").copy(tags = null)).inUse(Untagged))
        assertEquals("No book is left", Untagged, listOf(book("A", "Ficção")).inUse(Untagged))
    }

    private fun List<LibraryBook>.inUse(filter: TagFilter) = BookOrganizer(this).filterInUse(filter)
}
