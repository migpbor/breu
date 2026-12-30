package dev.migpbor.breu.data.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class LibrarySourceTest {
    @get:Rule
    val temporary = TemporaryFolder()

    /** Runs in the background, and knows when nothing runs or waits to run. */
    private class Background : CoroutineDispatcher() {
        private val tasks = MutableStateFlow(0)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.update { it + 1 }
            Dispatchers.IO.dispatch(context) {
                try {
                    block.run()
                } finally {
                    tasks.update { it - 1 }
                }
            }
        }

        /** What a task starts counts before the task ends, so at zero there is nothing more to come. */
        suspend fun finish() {
            tasks.first { it == 0 }
        }
    }

    private val background = Background()
    private val scope = CoroutineScope(background + SupervisorJob())
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var source: LibrarySource

    private val reading = MadeUpBook("Noite na Taverna", "Álvares de Azevedo", progress(0.51))
    private val onHold = MadeUpBook("O Guarani", "José de Alencar", progress(0.2, "abandoned"))
    private val finished = MadeUpBook("Helena", progress = progress(0.8, "complete"))
    private val lastPage = MadeUpBook("Iracema", "José de Alencar", progress(1.0))
    private val damagedProgress = MadeUpBook("Senhora", "José de Alencar", "return {")
    private val new = MadeUpBook("Dom Casmurro")
    private val plain = MadeUpBook("Água Viva", "Clarice Lispector", color = null)
    private val books = listOf(reading, onHold, finished, lastPage, damagedProgress, new, plain)

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        books.forEach(phone::add)
        phone.opened(reading, finished, onHold)
        val context = ApplicationProvider.getApplicationContext<Application>()
        folders = FoldersSource(context, File(temporary.root, "folders.json"), File(STORAGE), scope)
        source = newSource()
    }

    @After
    fun close() = scope.cancel()

    /** As after a restart: only what is in the files is left. */
    private fun newSource(): LibrarySource {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val epubs = EpubSource(context, File(temporary.root, "books"), background)
        val koreader = KoreaderBooksSource(context, folders, epubs, background)
        return LibrarySource(context, folders, koreader, epubs, cache, background)
    }

    private val cache
        get() = File(temporary.root, "library")

    private fun choose(vararg books: String = arrayOf("Books")) = runBlocking {
        val chosen = Folders(phone.pick("koreader"), books.map(phone::pick))
        folders.keep(chosen.koreader, FolderUse.Koreader)
        chosen.books.forEach { folders.keep(it, FolderUse.Books) }
        assertEquals(DataResult.Ok(Unit), folders.save(chosen))
    }

    /** Everything that one visit shows, up to when each book was read. */
    private fun visit(source: LibrarySource = this.source): List<DataResult<Library>> = runBlocking {
        val shown = mutableListOf<DataResult<Library>>()
        withTimeout(20_000) {
            // The flow stays open for other folders, so the last list is the one after which nothing runs any more.
            val job = CoroutineScope(background).launch { source.library.collect { shown += it } }
            background.finish()
            job.cancelAndJoin()
        }
        shown
    }

    private fun read(source: LibrarySource = this.source) = (visit(source).last() as DataResult.Ok).value.books

    private fun titles() = read().map { it.title }

    @Test
    fun eachReadingStateComesFromKoreader() {
        choose()
        val progress = read().associate { it.title to it.progress }
        assertEquals(
            mapOf(
                "Noite na Taverna" to BookProgress.Known(0.51, BookStatus.Reading),
                "O Guarani" to BookProgress.Known(0.2, BookStatus.OnHold),
                "Helena" to BookProgress.Known(0.8, BookStatus.Finished),
                "Iracema" to BookProgress.Known(1.0, BookStatus.Reading),
                "Senhora" to BookProgress.Unreadable,
                "Dom Casmurro" to BookProgress.NotSaved,
                "Água Viva" to BookProgress.NotSaved
            ),
            progress
        )
    }

    @Test
    fun theLastOpenedComeFirstAndThenTheOthersByTitle() {
        choose()
        val opened = listOf("Noite na Taverna", "Helena", "O Guarani")
        assertEquals(opened + listOf("Água Viva", "Dom Casmurro", "Iracema", "Senhora"), titles())
    }

    @Test
    fun aBookHasItsTextsItsCoverAndTheAddressThatOpensIt() {
        choose()
        val (first, second) = read().let { books -> books.first() to books.single { it.title == "Água Viva" } }
        assertEquals("Álvares de Azevedo", first.author)
        assertEquals("application/epub+zip", first.type)
        assertEquals(runBlocking { folders.find("$STORAGE/${reading.path}") }, DataResult.Ok(first.uri))
        val cover = checkNotNull(runBlocking { source.cover(first.cover as LibraryCover.Saved) })
        assertTrue("Small", cover.width <= 240 && cover.height <= 360)
        assertEquals(LibraryCover.None, second.cover)
    }

    /** The names of the files are there before any book is opened, and the covers only after the titles. */
    @Test
    fun theFirstVisitShowsTheBooksBeforeItReadsThem() {
        choose()
        phone.write("Books/arquivo.epub", File(phone.root, new.path).readBytes())
        val first = runBlocking { (source.library.first() as DataResult.Ok).value.books }
        assertEquals(books.size + 1, first.size)
        assertTrue(first.all { it.cover == LibraryCover.NotRead })
        assertTrue("arquivo" in first.map { it.title })
        assertEquals(2, titles().count { it == "Dom Casmurro" })
    }

    @Test
    fun nothingIsWrittenToTheFolders() {
        choose()
        val before = phone.everything()
        phone.writes.clear()
        visit()
        visit(newSource())
        runBlocking { source.count.first() }
        assertEquals(before, phone.everything())
        assertEquals(emptyList<String>(), phone.writes)
    }

    @Test
    fun anUnchangedBookIsNeverOpenedTwice() {
        choose()
        val first = read()
        val files = books.map { it.path } + books.filter { it.progress != null }.map { it.progressPath }
        val ofBooks = { phone.opened.filter { it.startsWith("Books/") } }
        assertEquals("Each one once", files.sorted(), ofBooks().sorted())

        phone.opened.clear()
        assertEquals("One list, and at once", listOf(DataResult.Ok(Library(first))), visit())
        assertEquals("On the second visit", emptyList<String>(), ofBooks())
        val restarted = newSource()
        assertEquals(listOf(DataResult.Ok(Library(first))), visit(restarted))
        assertEquals("After a restart", emptyList<String>(), ofBooks())
        assertNotNull(runBlocking { restarted.cover(first.first().cover as LibraryCover.Saved) })
    }

    @Test
    fun onlyWhatChangedIsReadAgain() {
        choose()
        val before = read()
        phone.opened.clear()
        phone.write(reading.progressPath, progress(0.6).encodeToByteArray())
        assertEquals(BookProgress.Known(0.6, BookStatus.Reading), read().first().progress)
        assertEquals(listOf(reading.progressPath), phone.opened.filter { it.startsWith("Books/") })

        phone.opened.clear()
        phone.write(new.path, File(phone.root, plain.path).readBytes())
        assertEquals(2, titles().count { it == "Água Viva" })
        assertEquals(listOf(new.path), phone.opened.filter { it.startsWith("Books/") })
        // Its old cover is gone, and the others are not.
        assertEquals(before.count { it.cover is LibraryCover.Saved } - 1, covers().size)
    }

    private fun covers() = cache.listFiles().orEmpty().filter { it.extension == "jpg" }

    @Test
    fun twoModulesOpenEachBookOnce() = runBlocking {
        choose()
        val complete = { result: DataResult<Library> ->
            (result as DataResult.Ok).value.books.none { it.cover == LibraryCover.NotRead }
        }
        List(3) { async(Dispatchers.IO) { source.library.first(complete) } }.awaitAll()
        assertEquals(books.size, phone.opened.count { it.endsWith(".epub") })
    }

    /** What was read before the user left is not read again. */
    @Test
    fun leavingStopsTheReadingAndComingBackGoesOn() {
        val many = List(150) { MadeUpBook("Livro ${it + 100}", color = null) }
        many.forEach(phone::add)
        choose()
        runBlocking {
            source.library.first { result ->
                (result as DataResult.Ok).value.books.any { it.cover != LibraryCover.NotRead }
            }
            withTimeout(20_000) { background.finish() }
        }
        val opened = phone.opened.count { it.endsWith(".epub") }
        assertTrue("$opened of ${books.size + many.size}", opened in 10 until books.size + many.size)
        read(newSource())
        val all = phone.opened.filter { it.endsWith(".epub") }
        assertEquals(books.size + many.size, all.distinct().size)
        assertEquals("Each one once", all.distinct(), all)
    }

    @Test
    fun aBookThatCannotBeReadShowsItsFileNameAndIsTriedOnce() {
        phone.write("Books/Danificado.epub", "Not a book".encodeToByteArray())
        phone.write("Books/Mapa.pdf", "A map".encodeToByteArray())
        choose()
        val unread = read().filter { it.title in listOf("Danificado.epub", "Mapa.pdf") }
        assertEquals(2, unread.size)
        unread.forEach {
            assertNull(it.author)
            assertEquals(LibraryCover.None, it.cover)
            assertEquals(BookProgress.NotSaved, it.progress)
        }
        assertEquals("application/pdf", unread.single { it.title == "Mapa.pdf" }.type)
        assertTrue(phone.opened.none { it.endsWith(".pdf") })
        phone.opened.clear()
        read()
        assertTrue(phone.opened.none { it.endsWith(".epub") })
    }

    @Test
    fun onlyBooksAreListedAlsoInOtherFolders() {
        val inside = MadeUpBook("Quincas Borba", folder = "Books/Machado/Romances")
        phone.add(inside)
        listOf("Books/notas.txt", "Books/.oculto.epub", "Books/.lixo/x.epub", "Books/capa.jpg").forEach {
            phone.write(it, "x".encodeToByteArray())
        }
        phone.write("Books/Helena.sdr/copia.epub", "x".encodeToByteArray())
        choose()
        assertEquals((books + inside).map { it.title }.sorted(), titles().sorted())
        assertTrue("The folders of KOReader are not listed", phone.listed.none { it.endsWith(".sdr") })
    }

    @Test
    fun aFolderInsideAnotherOneGivesEachBookOnce() {
        val inside = MadeUpBook("Quincas Borba", folder = "Books/Machado")
        phone.add(inside)
        for (order in listOf(arrayOf("Books", "Books/Machado"), arrayOf("Books/Machado", "Books"))) {
            choose(*order)
            assertEquals((books + inside).map { it.title }.sorted(), titles().sorted())
        }
    }

    @Test
    fun aCentralProgressFolderHasItsOwnReason() {
        phone.opened(reading, metadataFolder = "dir")
        choose()
        val progress = read().associate { it.title to it.progress }
        assertEquals(BookProgress.InCentralFolder, progress["Dom Casmurro"])
        assertEquals(
            "One beside the book counts",
            BookProgress.Known(0.51, BookStatus.Reading),
            progress[reading.title]
        )
    }

    /** The list only needs the folders. */
    @Test
    fun damagedFilesOfKoreaderDoNotHideTheBooks() {
        listOf("history.lua", "settings.reader.lua").forEach {
            phone.write("koreader/$it", "return {".encodeToByteArray())
        }
        choose()
        assertEquals("Água Viva", titles().first())
    }

    @Test
    fun withoutFoldersBooksOrAccessThereIsAReason() {
        assertEquals(listOf(DataResult.Missing), visit())
        choose()
        File(phone.root, "Books").listFiles().orEmpty().forEach { assertTrue(it.deleteRecursively()) }
        assertEquals(listOf(DataResult.Missing), visit())
        assertEquals(DataResult.Missing, runBlocking { source.count.first() })
        phone.forgetPicks()
        phone.removeAccess(FakePhone.tree("primary:Books"))
        assertEquals(listOf(DataResult.Invalid), visit())
        assertEquals(DataResult.Invalid, runBlocking { source.count.first() })
    }

    /** A folder without access keeps what was read of its books, for when the access is back. */
    @Test
    fun aFolderWithoutAccessDoesNotHideTheOthersNorLoseTheirCache() {
        val other = MadeUpBook("Quincas Borba", folder = "Mais")
        phone.add(other)
        choose("Books", "Mais")
        read()
        phone.forgetPicks()
        phone.removeAccess(FakePhone.tree("primary:Books"))
        assertEquals(listOf("Quincas Borba"), titles())
        phone.pick("Books")
        phone.opened.clear()
        assertEquals(books.size + 1, read().size)
        assertTrue(phone.opened.none { it.endsWith(".epub") })
    }

    @Test
    fun aDeletedBookLeavesTheListAndTheCache() {
        choose()
        read()
        val before = covers().size
        assertTrue(File(phone.root, reading.path).delete())
        assertEquals(books.map { it.title }.sorted() - reading.title, titles().sorted())
        assertEquals(before - 1, covers().size)
    }

    /** Android can clean the cache at any time. */
    @Test
    fun aCoverThatIsGoneFromTheCacheIsReadAgainOnTheNextVisit() {
        choose()
        read()
        covers().forEach { assertTrue(it.delete()) }
        val restarted = newSource()
        val book = read(restarted).first()
        assertNull(runBlocking { restarted.cover(book.cover as LibraryCover.Saved) })
        val again = read(restarted).first()
        assertNotNull(runBlocking { restarted.cover(again.cover as LibraryCover.Saved) })
        assertTrue(cache.resolve("library.json").delete())
        assertNotEquals(emptyList<LibraryBook>(), read(newSource()))
    }

    @Test
    fun theCountOpensNoFile() {
        choose()
        phone.opened.clear()
        assertEquals(DataResult.Ok(books.size), runBlocking { source.count.first() })
        assertEquals(emptyList<String>(), phone.opened)
    }

    private fun tags(source: LibrarySource = this.source) = read(source).associate { it.title to it.tags }

    @Test
    fun theTagsOfKoreaderWinOverTheOnesInTheBook() {
        phone.add(MadeUpBook("Lucíola", tags = listOf("Clássicos", "Romance")))
        phone.add(MadeUpBook("Ubirajara", tags = listOf("Clássicos"), editedTags = "Meus\nIndianista, meus"))
        phone.add(MadeUpBook("Til", tags = listOf("Clássicos"), editedTags = ""))
        // Only its title was edited, and the other file is damaged.
        val titled = MadeUpBook("Diva", tags = listOf("Clássicos"))
        phone.add(titled)
        phone.write(titled.editedPath, """return { ["custom_props"] = { ["title"] = "x" } }""".encodeToByteArray())
        val damaged = MadeUpBook("Encarnação", tags = listOf("Clássicos"))
        phone.add(damaged)
        phone.write(damaged.editedPath, "return {".encodeToByteArray())
        // Not an EPUB, so only KOReader knows its tags.
        phone.write("Books/Mapa.pdf", "A map".encodeToByteArray())
        phone.write("Books/Mapa.sdr/custom_metadata.lua", edited("Mapas").encodeToByteArray())
        choose()
        val expected = mapOf(
            "Lucíola" to listOf("Clássicos", "Romance"),
            "Ubirajara" to listOf("Meus", "Indianista"),
            "Til" to emptyList(),
            "Diva" to listOf("Clássicos"),
            "Encarnação" to listOf("Clássicos"),
            "Mapa.pdf" to listOf("Mapas"),
            "Helena" to emptyList()
        )
        assertEquals(expected, tags().filterKeys { it in expected })

        phone.opened.clear()
        val again = visit(newSource())
        assertEquals("One list, and at once", 1, again.size)
        val books = (again.single() as DataResult.Ok).value.books
        assertEquals(expected, books.associate { it.title to it.tags }.filterKeys { it in expected })
        assertEquals("No file twice", emptyList<String>(), phone.opened.filter { it.startsWith("Books/") })
    }

    /** Its tags are only in the file of KOReader, so until that was read nobody may say that it has none. */
    @Test
    fun theTagsOfAFileThatIsNotAnEpubAreUnknownUntilTheyAreRead() {
        phone.write("Books/Mapa.pdf", "A map".encodeToByteArray())
        phone.write("Books/Mapa.sdr/custom_metadata.lua", edited("Mapas").encodeToByteArray())
        phone.write("Books/Planta.pdf", "A plan".encodeToByteArray())
        phone.write("Books/Lido.pdf", "Read".encodeToByteArray())
        phone.write("Books/Lido.sdr/metadata.pdf.lua", progress(0.5).encodeToByteArray())
        choose()
        fun DataResult<Library>.maps() = (this as DataResult.Ok).value.books.associate { it.title to it.tags }
            .filterKeys { it.endsWith(".pdf") }
        val read = mapOf("Mapa.pdf" to listOf("Mapas"), "Planta.pdf" to emptyList(), "Lido.pdf" to emptyList())

        val visit = visit()
        assertEquals(read + ("Mapa.pdf" to null) + ("Lido.pdf" to null), visit.first().maps())
        assertEquals(read, visit.last().maps())
        assertEquals("Known from the last visit", read, visit(newSource()).first().maps())
    }

    /** Written by KOReader v2026.07.1 on an emulator, after an edit of the keywords of a made-up book. */
    @Test
    fun theTagsThatKoreaderSavedAreRead() {
        val book = MadeUpBook("Livro 298", tags = listOf("ASSUNTO 18"))
        phone.add(book)
        val saved = checkNotNull(javaClass.getResourceAsStream("/lua/custom_metadata.lua")).use { it.readBytes() }
        phone.write(book.editedPath, saved)
        choose()
        assertEquals(listOf("ASSUNTO 18AAA meus", "poesia"), tags()[book.title])
    }

    @Test
    fun onlyTheChangedTagsAreReadAgain() {
        val book = MadeUpBook("Lucíola", tags = listOf("Clássicos"), editedTags = "Meus")
        phone.add(book)
        choose()
        read()
        phone.opened.clear()
        phone.write(book.editedPath, edited("Outros").encodeToByteArray())
        assertEquals(listOf("Outros"), tags()["Lucíola"])
        assertEquals(listOf(book.editedPath), phone.opened.filter { it.startsWith("Books/") })
        // KOReader deletes the file with the last change of the user.
        assertTrue(File(phone.root, book.editedPath).delete())
        assertEquals(listOf("Clássicos"), tags()["Lucíola"])
    }

    /** The cache of a version of Breu without tags. The books stay on screen while they are read once more. */
    @Test
    fun anEarlierCacheIsReadOnceMoreForTheTags() {
        phone.add(MadeUpBook("Lucíola", tags = listOf("Clássicos")))
        choose()
        read()
        val index = cache.resolve("library.json")
        val earlier = index.readText().replace(
            Regex(""","tags":\[[^]]*]"""),
            ""
        ).replace(Regex(""","edited":\{\}"""), "")
        assertTrue("tags" !in earlier && "edited" !in earlier)
        index.writeText(earlier)

        phone.opened.clear()
        val restarted = newSource()
        val first = (visit(restarted).first() as DataResult.Ok).value.books.single { it.title == "Lucíola" }
        assertNull(first.tags)
        assertTrue(first.cover is LibraryCover.Saved)
        assertEquals(listOf("Clássicos"), tags(restarted)["Lucíola"])
        val opened = phone.opened.filter { it.endsWith(".epub") }
        assertEquals(books.size + 1, opened.size)
        assertEquals("Each one once", opened.distinct(), opened)
    }
}
