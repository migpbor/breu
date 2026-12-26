package dev.migpbor.breu.data.koreader

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.flowWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Runs on a copy of the files that KOReader made, in `resources/koreader`. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class CurrentBookSourceTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var chosen: Folders
    private lateinit var source: CurrentBookSource

    @Before
    fun setUp() {
        val storage = temporary.newFolder("storage")
        phone = FakePhone.setUp(storage)
        val fixtures = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
        fixtures.resolve("Books").copyRecursively(storage.resolve("Books"))
        listOf("settings.reader.lua", "history.lua").forEach {
            fixtures.resolve(it).copyTo(storage.resolve("koreader/$it"))
        }
        val context = ApplicationProvider.getApplicationContext<Application>()
        folders = FoldersSource(context, File(temporary.root, "folders.json"), File(STORAGE), scope)
        source = CurrentBookSource(
            context,
            folders,
            EpubSource(context, File(temporary.root, "cache"), Dispatchers.IO),
            Dispatchers.IO
        )
        chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
    }

    @After
    fun close() = scope.cancel()

    private fun choose() = runBlocking {
        folders.keep(chosen.koreader, FolderUse.Koreader)
        folders.keep(chosen.books.single(), FolderUse.Books)
        assertEquals(DataResult.Ok(Unit), folders.save(chosen))
    }

    private fun read() = runBlocking { withTimeout(10_000) { source.book.first() } }

    private fun readBook() = (read() as DataResult.Ok).value

    private val settings
        get() = File(phone.root, "koreader/settings.reader.lua")

    /** Changes the file as KOReader does, which gives it a new date. */
    private fun File.edit(old: String, new: String) {
        val text = readText()
        assertTrue("$old is not in $name", old in text)
        val date = lastModified()
        writeText(text.replace(old, new))
        assertTrue(setLastModified(date + 1_000))
    }

    /** As if KOReader had opened the file [name] last. */
    private fun open(name: String) {
        val line = settings.readLines().single { "\"lastfile\"" in it }
        settings.edit(line, """    ["lastfile"] = "$STORAGE/Books/$name",""")
    }

    private fun keepProgressIn(location: String) =
        settings.edit("""["document_metadata_folder"] = "doc"""", """["document_metadata_folder"] = "$location"""")

    private fun progressFile(book: String) = File(phone.root, "Books/$book.sdr/metadata.epub.lua")

    private fun assertProgress(book: String, fraction: Double, status: BookStatus) {
        open("$book.epub")
        val current = readBook()
        assertEquals(book, current.title)
        val progress = current.progress as BookProgress.Known
        assertEquals(book, fraction, checkNotNull(progress.fraction), 0.005)
        assertEquals(book, status, progress.status)
    }

    @Test
    fun joinsTheLastFileWithItsProgressAndItsEpub() {
        choose()
        val book = readBook()

        assertEquals(runBlocking { folders.find("$STORAGE/Books/$CURRENT.epub") }, DataResult.Ok(book.uri))
        assertEquals("application/epub+zip", book.type)
        assertEquals(CURRENT, book.title)
        assertNotNull(book.author)
        assertNotNull(book.cover)
        assertEquals(BookProgress.Known(0.46666666666667, BookStatus.Reading), book.progress)
    }

    @Test
    fun readsTheProgressOfEachStage() {
        choose()
        assertProgress("Just started", 0.0, BookStatus.Reading)
        assertProgress(CURRENT, 0.47, BookStatus.Reading)
        assertProgress("Last page", 1.0, BookStatus.Reading)
        assertProgress("Finished", 1.0, BookStatus.Finished)
    }

    @Test
    fun aBookOnHoldAndOneWithOnlyAStatusAreKnown() {
        choose()
        progressFile(CURRENT).edit("\"reading\"", "\"abandoned\"")
        assertEquals(BookProgress.Known(0.46666666666667, BookStatus.OnHold), readBook().progress)

        progressFile(CURRENT).edit("percent_finished", "other")
        assertEquals(BookProgress.Known(null, BookStatus.OnHold), readBook().progress)
    }

    @Test
    fun aPercentageOutOfRangeIsLimited() {
        choose()
        progressFile(CURRENT).edit("0.46666666666667", "1.5")
        assertEquals(BookProgress.Known(1.0, BookStatus.Reading), readBook().progress)
    }

    @Test
    fun aMissingOrDamagedProgressFileKeepsTheBook() {
        choose()
        open("No progress.epub")
        assertEquals("No progress", readBook().title)
        assertEquals(BookProgress.NotSaved, readBook().progress)

        open("Damaged progress.epub")
        assertEquals("Damaged progress", readBook().title)
        assertEquals(BookProgress.Unreadable, readBook().progress)
    }

    @Test
    fun aCentralProgressFolderHasItsOwnReason() {
        choose()
        open("No progress.epub")
        keepProgressIn("dir")
        assertEquals("No progress", readBook().title)
        assertEquals(BookProgress.InCentralFolder, readBook().progress)

        settings.edit("\"dir\"", "\"hash\"")
        assertEquals(BookProgress.InCentralFolder, readBook().progress)
    }

    /** KOReader moves the file only when it next saves the book. */
    @Test
    fun aProgressFileStillNextToTheBookCounts() {
        choose()
        keepProgressIn("dir")
        assertEquals(BookProgress.Known(0.46666666666667, BookStatus.Reading), readBook().progress)
    }

    @Test
    fun aMovedOrDeletedBookIsMissingAndNeverASimilarOne() {
        choose()
        assertTrue(read() is DataResult.Ok)
        val file = File(phone.root, "Books/$CURRENT.epub")
        listOf("$CURRENT 2.epub", "$CURRENT.EPUB.epub", "Sub/$CURRENT.epub", "Memorias de um coracao a toa.epub")
            .forEach { file.copyTo(File(phone.root, "Books/$it")) }
        assertTrue(file.delete())

        assertEquals(DataResult.Missing, read())
    }

    @Test
    fun aBookOutsideTheChosenFoldersIsMissing() {
        choose()
        File(phone.root, "Books/$CURRENT.epub").copyTo(File(phone.root, "Download/$CURRENT.epub"))
        open("../Download/$CURRENT.epub")

        assertEquals(DataResult.Missing, read())
    }

    @Test
    fun aBookThatIsNotAnEpubShowsItsFileName() {
        choose()
        phone.createFile("Books/Relatório nº 1.v2.pdf")
        progressFile(CURRENT).copyTo(File(phone.root, "Books/Relatório nº 1.v2.sdr/metadata.pdf.lua"))
        open("Relatório nº 1.v2.pdf")

        val book = readBook()
        assertEquals("Relatório nº 1.v2.pdf", book.title)
        assertEquals("application/pdf", book.type)
        assertNull(book.author)
        assertNull(book.cover)
        assertEquals(BookProgress.Known(0.46666666666667, BookStatus.Reading), book.progress)
        assertTrue("The book itself is not opened", phone.opened.none { it.endsWith(".pdf") })
    }

    @Test
    fun anEpubThatBreuCannotReadShowsItsFileName() {
        choose()
        File(phone.root, "Books/$CURRENT.epub").writeText("Not a book")

        val book = readBook()
        assertEquals("$CURRENT.epub", book.title)
        assertNull(book.cover)
        assertTrue(book.progress is BookProgress.Known)
    }

    @Test
    fun withoutFoldersOrWithoutALastBookNothingIsShown() {
        assertEquals("No folder was chosen", DataResult.Missing, read())

        choose()
        settings.edit("\"lastfile\"", "\"other\"")
        assertEquals("No book was opened", DataResult.Missing, read())
        assertTrue(settings.delete())
        assertEquals("KOReader is new", DataResult.Missing, read())
    }

    @Test
    fun damagedSettingsAndRemovedAccessAreInvalid() {
        choose()
        assertTrue(read() is DataResult.Ok)
        val text = settings.readText()
        settings.writeText(text.take(1_500))
        assertEquals(DataResult.Invalid, read())

        settings.writeText(text)
        assertTrue(read() is DataResult.Ok)
        phone.forgetPicks()
        phone.removeAccess(chosen.books.single())
        assertEquals(DataResult.Invalid, read())
    }

    /** Leaves the screen and comes back, as a module that collects with the lifecycle does. */
    @Test
    fun comingBackReadsOnlyWhatChanged() = runBlocking {
        choose()
        phone.opened.clear()
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        val books = Channel<DataResult<CurrentBook>>(Channel.UNLIMITED)
        val screen = launch(Dispatchers.Unconfined) {
            source.book.flowWithLifecycle(owner.lifecycle).collect { books.send(it) }
        }
        suspend fun comeBack(): DataResult<CurrentBook> {
            owner.lifecycle.currentState = Lifecycle.State.CREATED
            phone.opened.clear()
            owner.lifecycle.currentState = Lifecycle.State.STARTED
            return withTimeout(10_000) { books.receive() }
        }

        val first = comeBack()
        val progressPath = "Books/$CURRENT.sdr/metadata.epub.lua"
        assertEquals(listOf("koreader/settings.reader.lua", "Books/$CURRENT.epub", progressPath), phone.opened)

        assertEquals(first, comeBack())
        assertEquals("Nothing changed", emptyList<String>(), phone.opened)

        progressFile(CURRENT).edit("0.46666666666667", "0.5")
        val progress = (comeBack() as DataResult.Ok).value.progress
        assertEquals(BookProgress.Known(0.5, BookStatus.Reading), progress)
        assertEquals("Only the progress changed", listOf(progressPath), phone.opened)
        screen.cancel()
    }

    @Test
    fun aDamagedProgressFileIsAlsoReadOnce() {
        choose()
        open("Damaged progress.epub")
        read()
        phone.opened.clear()

        assertEquals(BookProgress.Unreadable, readBook().progress)
        assertEquals(emptyList<String>(), phone.opened)
    }

    @Test
    fun twoModulesParseEachFileOnce() = runBlocking {
        choose()
        phone.opened.clear()
        val books = List(4) { async(Dispatchers.IO) { source.book.first() } }.awaitAll()

        assertEquals(1, books.toSet().size)
        assertEquals(3, phone.opened.size)
    }

    @Test
    fun theProgressFileIsNamedAsKoreaderDoes() = mapOf(
        "/a/One.epub" to "/a/One.sdr/metadata.epub.lua",
        "/a/One.fb2.zip" to "/a/One.fb2.sdr/metadata.zip.lua",
        "/a/One" to "/a/One.sdr/metadata._.lua"
    ).forEach { (book, file) -> assertEquals(file, progressFileOf(book)) }

    private companion object {
        const val CURRENT = "Memórias de um coração à toa"
    }
}
