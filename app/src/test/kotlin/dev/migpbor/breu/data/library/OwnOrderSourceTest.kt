package dev.migpbor.breu.data.library

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.runWithMainThread
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OwnOrderSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "library_order.json")

    private fun book(title: String, tag: String? = null, chosen: String = "Books") = LibraryBook(
        Uri.parse("content://documents/tree/primary%3A$chosen/document/primary%3ABooks%2F$title.epub"),
        "application/epub+zip",
        title,
        author = null,
        LibraryCover.None,
        BookProgress.NotSaved,
        listOfNotNull(tag)
    )

    /** One letter for each book. */
    private fun books(titles: String) = titles.map { book("$it") }

    /** Opens the file as a new process of the app would, and closes it at the end. */
    private fun <T> use(block: suspend (OwnOrderSource) -> T): T = runBlocking {
        val job = SupervisorJob()
        try {
            block(OwnOrderSource(file, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun OwnOrderSource.shown(titles: String, before: BookOrder = BookOrder.Recent): String {
        val own = OwnOrder((places.first() as? DataResult.Ok)?.value, before)
        return BookOrganizer(books(titles), own).inOwnOrder().joinToString("") { it.title }
    }

    /** As the library does each time that it has read the folders. */
    private suspend fun OwnOrderSource.visit(titles: String, before: BookOrder = BookOrder.Recent): String {
        assertTrue(keepUp(books(shown(titles, before))))
        return shown(titles, before)
    }

    private suspend fun OwnOrderSource.move(title: Char, after: String) =
        assertTrue(move(book("$title"), books(after)).await())

    @Test
    fun theFirstUseKeepsTheOrderOfThatMomentAndNothingMovesAfterIt() = use {
        assertEquals(DataResult.Missing, it.places.first())
        assertEquals("cab", it.visit("cab"))
        assertEquals("Another book was opened", "cab", it.visit("bca"))
    }

    @Test
    fun theFirstUseStartsFromTheOrderThatWasChosenBefore() = use {
        assertEquals("abc", it.visit("cab", before = BookOrder.Title))
        assertEquals("Only the first time", "abc", it.visit("cab", before = BookOrder.Recent))
    }

    @Test
    fun aBookMovesInBothDirections() = use {
        it.visit("abcd")
        it.move('a', after = "bcad")
        assertEquals("bcad", it.shown("abcd"))
        it.move('d', after = "bdca")
        assertEquals("bdca", it.shown("abcd"))
        it.move('b', after = "dcab")
        assertEquals("To the end", "dcab", it.shown("abcd"))
        it.move('b', after = "bdca")
        assertEquals("To the top", "bdca", it.shown("abcd"))
    }

    /** More than one thread can save. */
    @Test
    fun quickMovesAreSavedInTheirOrder() = use { source ->
        source.visit("abcdefgh")
        var order = "abcdefgh"
        val moves = (1..40).map { step ->
            val moved = order[step * 5 % order.length]
            order = order.replace("$moved", "").let { it.take(step % 8) + moved + it.drop(step % 8) }
            source.move(book("$moved"), books(order))
        }
        assertTrue(moves.awaitAll().all { it })
        assertEquals(order, source.shown("abcdefgh"))
    }

    @Test
    fun newBooksGoToTheEndInTheOrderInWhichTheyCame() = use {
        it.visit("bc")
        assertEquals("bcz", it.visit("zbc"))
        assertEquals("bcza", it.visit("azbc"))
        assertEquals("After a move too", "bcza", it.shown("bcza"))
    }

    @Test
    fun aBookThatComesBackHasItsPlaceAgain() = use {
        it.visit("abcd")
        assertEquals("acd", it.visit("acd"))
        assertEquals("abcd", it.visit("bacd"))
        it.visit("acd")
        // What moves passes the one that is gone too.
        it.move('a', after = "cad")
        assertEquals("bcad", it.visit("abcd"))
        // Between two others, from above and from below.
        it.visit("bcd")
        it.move('b', after = "cbd")
        assertEquals("cabd", it.visit("abcd"))
        it.visit("cbd")
        it.move('d', after = "cdb")
        assertEquals("cadb", it.visit("abcd"))
    }

    @Test
    fun onlySomeOfTheBooksThatAreGoneKeepTheirPlace() = use {
        val gone = List(OwnOrderSource.KEPT_PLACES + 1) { index -> book("gone $index") }
        val (first, second) = gone
        it.keepUp(listOf(second, first) + gone.drop(2) + book("z"))
        // The first one leaves before the others.
        it.keepUp(listOf(second) + gone.drop(2) + book("z"))
        it.keepUp(listOf(book("z")))
        val places = (it.places.first() as DataResult.Ok).value
        assertEquals("It lost its place", null, places.of(first))
        assertEquals(0, places.of(second))
        assertEquals(OwnOrderSource.KEPT_PLACES, places.of(book("z")))
    }

    @Test
    fun anotherChosenFolderChangesNoPlace() = use {
        it.visit("abc")
        it.move('c', after = "cab")
        val throughParent = "abc".map { title -> book("$title", chosen = "") }
        val own = OwnOrder((it.places.first() as DataResult.Ok).value)
        assertEquals(listOf("c", "a", "b"), BookOrganizer(throughParent, own).inOwnOrder().map { book -> book.title })
    }

    @Test
    fun theOrderCountsInsideSectionsAndFilters() = use {
        val books = listOf(book("a", "x"), book("b"), book("c", "x"), book("d", "y"), book("e", "x"))
        it.keepUp(books)
        it.move(books[4], listOf(books[4]) + books.take(4)).await()
        val organizer = BookOrganizer(books, OwnOrder((it.places.first() as DataResult.Ok).value))
        fun shown(filter: TagFilter, some: List<LibraryBook> = books) = organizer.shown(some, BookOrder.Own, filter)
        assertEquals("eac", shown(TagFilter.Tagged("x")).joinToString("") { book -> book.title })
        assertEquals(
            "With only some reading states",
            "eb",
            shown(TagFilter.Everything, listOf(books[1], books[4]))
                .joinToString("") { book -> book.title }
        )
        assertEquals(
            listOf("x" to "eac", "y" to "d", null to "b"),
            organizer.sections(shown(TagFilter.Everything), BookSeparation.Tag, TagFilter.Everything)
                .map { section -> section.name to section.books.joinToString("") { book -> book.title } }
        )
    }

    @Test
    fun aDamagedFileGivesTheRecentOrderUntilTheUserMovesABook() {
        file.writeText("""{"books":["a""")
        use {
            assertEquals(DataResult.Invalid, it.places.first())
            assertEquals("cab", it.visit("cab"))
        }
        assertEquals("Showing it replaces nothing", """{"books":["a""", file.readText())
        use {
            it.move('b', after = "bca")
            assertEquals("bca", it.shown("cab"))
        }
        assertEquals("""{"books":["a""", File(file.path + ".corrupt").readText())
    }

    @Test
    fun aMoveThatCannotBeSavedSaysSo() = use {
        it.visit("ab")
        val blocker = File(file.path + ".tmp/blocker").apply {
            parentFile?.mkdirs()
        }.also { file -> file.writeText("") }
        assertFalse(it.move(book("b"), books("ba")).await())
        assertEquals("ab", it.shown("ab"))
        assertTrue(blocker.parentFile!!.deleteRecursively())
    }

    @Test
    fun theOrderSurvivesClosingTheAppAndClearingTheCache() {
        val app = ApplicationProvider.getApplicationContext<BreuApplication>()
        runWithMainThread {
            app.ownOrderSource.keepUp(books("abc"))
            app.ownOrderSource.move(book("c"), books("cab")).await()
        }
        assertTrue(app.cacheDir.deleteRecursively())
        // A file can only have one store in a process, so the next one opens a copy of what is left.
        File(app.filesDir, "library_order.json").copyTo(file)
        assertEquals("cab", use { it.shown("abc") })
    }
}
