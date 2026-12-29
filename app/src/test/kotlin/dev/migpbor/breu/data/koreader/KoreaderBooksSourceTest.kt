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
import dev.migpbor.breu.data.folders.save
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
import org.junit.Assert.assertFalse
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
class KoreaderBooksSourceTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var chosen: Folders
    private lateinit var source: KoreaderBooksSource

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
        source = KoreaderBooksSource(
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

    private fun read() = runBlocking { withTimeout(10_000) { source.current.first() } }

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

    private fun isCurrentOutside() = runBlocking { source.isCurrentOutside() }

    private fun isAnyRecentOutside() = runBlocking { source.isAnyRecentOutside() }

    /** One in another folder is not the same as one that is gone. */
    @Test
    fun aBookOutsideTheFoldersIsToldApartFromOneThatIsGone() {
        val history = File(phone.root, "koreader/history.lua")
        assertFalse("Nothing is chosen", isCurrentOutside() || isAnyRecentOutside())
        choose()
        assertFalse(isCurrentOutside())
        assertFalse(isAnyRecentOutside())

        open("Gone.epub")
        assertEquals(DataResult.Missing, read())
        assertFalse(isCurrentOutside())
        open("../Download/Other.epub")
        assertEquals(DataResult.Missing, read())
        assertTrue(isCurrentOutside())

        // The current one is not one of the others.
        history.writeText("""return { [1] = { ["file"] = "$STORAGE/Books/../Download/Other.epub" } }""")
        assertFalse(isAnyRecentOutside())
        history.writeText("""return { [1] = { ["file"] = "$STORAGE/Download/One.epub" } }""")
        assertEquals(DataResult.Missing, runBlocking { source.recent(3).first() })
        assertTrue(isAnyRecentOutside())
    }

    /** The same books, without a cover, whatever state they are in. */
    @Test
    fun theSummariesAgreeWithTheBooks() {
        fun assertAgree() = runBlocking {
            when (val book = read()) {
                is DataResult.Ok ->
                    assertEquals(
                        DataResult.Ok(CurrentSummary(book.value.title, book.value.progress)),
                        source.currentSummary.first()
                    )

                else -> assertEquals(book, source.currentSummary.first())
            }
            for (count in listOf(1, 3, 10)) {
                when (val books = source.recent(count).first()) {
                    is DataResult.Ok ->
                        assertEquals(
                            DataResult.Ok(RecentSummary(books.value.size, books.value.first().title)),
                            source.recentSummary(count).first()
                        )

                    else -> assertEquals(books, source.recentSummary(count).first())
                }
            }
        }
        assertAgree()
        choose()
        assertAgree()
        listOf("Finished", "No progress", "Damaged progress", "No cover", "Gone").forEach {
            open("$it.epub")
            assertAgree()
        }
        // A book that Breu cannot read has its file name.
        File(phone.root, "Books/Finished.epub").writeText("Not a book")
        open("Finished.epub")
        assertAgree()
        settings.writeText("return {")
        assertAgree()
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
        val books = Channel<DataResult<KoreaderBook>>(Channel.UNLIMITED)
        val screen = launch(Dispatchers.Unconfined) {
            source.current.flowWithLifecycle(owner.lifecycle).collect { books.send(it) }
        }
        suspend fun comeBack(): DataResult<KoreaderBook> {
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
        val books = List(4) { async(Dispatchers.IO) { source.current.first() } }.awaitAll()

        assertEquals(1, books.toSet().size)
        assertEquals(3, phone.opened.size)
    }

    private fun recent(count: Int) = runBlocking { withTimeout(10_000) { source.recent(count).first() } }

    private fun recentTitles(count: Int = 10) = (recent(count) as DataResult.Ok).value.map { it.title }

    private val history
        get() = File(phone.root, "koreader/history.lua")

    @Test
    fun recentBooksFollowTheHistoryWithoutTheCurrentOne() {
        choose()
        assertEquals(RECENT.take(3), recentTitles(3))
        assertEquals(RECENT.take(5), recentTitles(5))
        assertEquals("Fewer books than asked for", RECENT, recentTitles(10))

        val first = (recent(3) as DataResult.Ok).value.first()
        assertEquals(runBlocking { folders.find("$STORAGE/Books/Finished.epub") }, DataResult.Ok(first.uri))
        assertEquals("application/epub+zip", first.type)
        assertNotNull(first.author)
        assertNotNull(first.cover)
        assertEquals(BookStatus.Finished, (first.progress as BookProgress.Known).status)
    }

    /** The current book is not always the first of the history, and its path may be written in another way. */
    @Test
    fun theCurrentBookIsLeftOutWhereverItIs() {
        choose()
        open("Last page.epub")
        settings.edit("$STORAGE/Books/Last page.epub", "/sdcard/Books/Last page.epub")
        assertEquals(listOf(CURRENT) + RECENT - "Last page", recentTitles())
    }

    @Test
    fun deletedBooksGiveTheirPlaceToTheNext() {
        choose()
        assertEquals(RECENT.take(3), recentTitles(3))
        assertTrue(File(phone.root, "Books/Finished.epub").delete())
        assertTrue(File(phone.root, "Books/Last page.epub").delete())
        assertEquals(listOf("Just started", "No cover", "No progress"), recentTitles(3))
    }

    @Test
    fun aDamagedEntryDoesNotHideTheOthers() {
        choose()
        history.edit("""["file"] = "$STORAGE/Books/Finished.epub"""", """["file"] = 12""")
        assertEquals(RECENT - "Finished", recentTitles())

        val entry = Regex("""\[3] = \{.*?\},""", RegexOption.DOT_MATCHES_ALL).find(history.readText())
        history.edit(checkNotNull(entry).value, "[3] = \"damaged\",")
        assertEquals(RECENT - "Finished" - "Just started", recentTitles())
    }

    @Test
    fun aBookTwiceInTheHistoryIsShownOnce() {
        choose()
        history.edit("$STORAGE/Books/Last page.epub", "/sdcard/Books/Finished.epub")
        assertEquals(RECENT - "Last page", recentTitles())
    }

    @Test
    fun withoutOtherBooksTheRecentOnesAreMissing() {
        assertEquals("No folder was chosen", DataResult.Missing, recent(5))

        choose()
        val text = history.readText()
        history.writeText("return {}")
        assertEquals("The history is empty", DataResult.Missing, recent(5))

        history.writeText(text)
        RECENT.forEach { assertTrue(File(phone.root, "Books/$it.epub").delete()) }
        assertEquals("Only the current book is left", DataResult.Missing, recent(5))

        assertTrue(history.delete())
        assertEquals("There is no history", DataResult.Missing, recent(5))
    }

    @Test
    fun aDamagedHistoryOrRemovedAccessIsInvalid() {
        choose()
        val text = history.readText()
        history.writeText(text.take(300))
        assertEquals(DataResult.Invalid, recent(5))
        assertTrue("The current book does not need the history", read() is DataResult.Ok)

        history.writeText("return { 1, 2 }")
        assertEquals("No entry has a book", DataResult.Invalid, recent(5))

        history.writeText(text)
        assertEquals(RECENT.take(5), recentTitles(5))
        phone.forgetPicks()
        phone.removeAccess(chosen.books.single())
        assertEquals(DataResult.Invalid, recent(5))
    }

    @Test
    fun recentBooksAreReadOnce() {
        choose()
        read()
        recent(3)
        phone.opened.clear()

        assertEquals(RECENT, recentTitles())
        val new = RECENT.drop(3).flatMap { listOf("Books/$it.epub", "Books/$it.sdr/metadata.epub.lua") }
        assertEquals("Only the books added", new - "Books/No progress.sdr/metadata.epub.lua", phone.opened)

        phone.opened.clear()
        assertEquals(RECENT, recentTitles())
        read()
        assertEquals("Nothing changed", emptyList<String>(), phone.opened)
    }

    /** Puts KOReader's own guide on the phone, where KOReader keeps it, as the newest entry of the history. */
    private fun openGuide(name: String = "quickstart-en-v2026.07.1.html") {
        phone.createFile("koreader/help/$name")
        val path = "$STORAGE/koreader/help/$name"
        history.edit("return {", "return {\n    [0] = { [\"time\"] = 1798319500, [\"file\"] = \"$path\" },")
        // Lua lists start at 1.
        val entries = Regex("""^ {4}\[(\d+)]""", RegexOption.MULTILINE)
        history.writeText(entries.replace(history.readText()) { "    [${it.groupValues[1].toInt() + 1}]" })
        settings.edit("$STORAGE/Books/$CURRENT.epub", path)
    }

    @Test
    fun theGuideOfKoreaderIsNotARecentBook() {
        choose()
        phone.createFile("koreader/help/quickstart-en-v2026.07.1.html")
        assertEquals("The guide is the oldest entry", RECENT, recentTitles())
    }

    @Test
    fun afterTheGuideTheCurrentBookIsTheLastRealOne() {
        choose()
        openGuide()
        assertEquals(CURRENT, readBook().title)
        assertEquals("The guide takes no place", RECENT.take(3), recentTitles(3))
        assertEquals(RECENT, recentTitles())
    }

    @Test
    fun withOnlyTheGuideThereIsNoBook() {
        choose()
        openGuide()
        history.writeText("return { { file = \"$STORAGE/koreader/help/quickstart-en-v2026.07.1.html\" } }")
        assertEquals(DataResult.Missing, read())
        assertEquals(DataResult.Missing, recent(5))
    }

    @Test
    fun afterTheGuideADamagedHistoryIsInvalid() {
        choose()
        openGuide()
        history.writeText(history.readText().take(300))
        assertEquals(DataResult.Invalid, read())
    }

    @Test
    fun anHtmlFileOfTheUserIsABook() {
        choose()
        listOf("Notes.html", "quickstart-en-v2026.07.1.html").forEach { name ->
            phone.createFile("Books/$name")
            open(name)
            assertEquals(name, readBook().title)
        }
        history.edit("$STORAGE/Books/Finished.epub", "$STORAGE/Books/Notes.html")
        history.edit("$STORAGE/Books/Just started.epub", "$STORAGE/Books/quickstart-en-v2026.07.1.html")
        open("$CURRENT.epub")
        assertEquals(listOf("Notes.html", "quickstart-en-v2026.07.1.html"), recentTitles(2))
    }

    @Test
    fun theGuideIsKnownInAnyLanguageAndVersion() = mapOf(
        "$STORAGE/koreader/help/quickstart-en-v2026.07.1.html" to true,
        "$STORAGE/koreader/help/quickstart-pt_BR-v2015.11-985-g88308992.html" to true,
        "/sdcard/koreader/help/quickstart-zh_TW.Big5-v2027.01.html" to true,
        "$STORAGE/koreader/help/Notes.html" to false,
        "$STORAGE/koreader/quickstart-en-v2026.07.1.html" to false,
        "$STORAGE/Books/help/quickstart-en-v2026.07.1.html" to false,
        "$STORAGE/koreader/help/quickstart-guide.epub" to false
    ).forEach { (path, guide) -> assertEquals(path, guide, isKoreaderGuide(path)) }

    @Test
    fun theProgressFileIsNamedAsKoreaderDoes() = mapOf(
        "/a/One.epub" to "/a/One.sdr/metadata.epub.lua",
        "/a/One.fb2.zip" to "/a/One.fb2.sdr/metadata.zip.lua",
        "/a/One" to "/a/One.sdr/metadata._.lua"
    ).forEach { (book, file) -> assertEquals(file, progressFileOf(book)) }

    private companion object {
        const val CURRENT = "Memórias de um coração à toa"

        /** The rest of the history, in its order. Its last entry is KOReader's own guide, which is not a book. */
        val RECENT = listOf("Finished", "Just started", "Last page", "No cover", "No progress", "Damaged progress")
    }
}
