package dev.migpbor.breu.data.library

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.koreader.BookProgress
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TagSectionsTest {
    private fun book(title: String, vararg tags: String) = LibraryBook(
        Uri.parse("content://books/$title"),
        "application/epub+zip",
        title,
        author = null,
        LibraryCover.None,
        BookProgress.NotSaved,
        tags.toList()
    )

    private fun sections(vararg books: LibraryBook) =
        books.toList().byTag().map { section -> section.tag to section.books.map { it.title } }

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
    fun withoutAnyTagThereIsNoSection() {
        assertEquals(emptyList<Any>(), sections(book("A"), book("B")))
        assertEquals("Not read yet", emptyList<TagSection>(), listOf(book("A").copy(tags = null)).byTag())
    }
}
