package dev.migpbor.breu.data.books

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [CoverDecodes::class])
@RunWith(AndroidJUnit4::class)
class EpubSourceTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val documents = Robolectric.setupContentProvider(FakeDocuments::class.java, FakeDocuments.AUTHORITY)
    private lateinit var cache: File
    private lateinit var source: EpubSource

    @Before
    fun createFolders() {
        documents.folder = temporary.newFolder("Books")
        cache = File(temporary.root, "cache/books")
        source = newSource()
    }

    /** As after Breu starts anew: only the files are left. */
    private fun newSource() =
        EpubSource(ApplicationProvider.getApplicationContext<Application>(), cache, Dispatchers.IO)

    private fun save(content: ByteArray, modified: Long = 1_000_000, name: String = "book.epub") =
        File(documents.folder, name).run {
            writeBytes(content)
            assertTrue(setLastModified(modified))
        }

    private fun read(name: String = "book.epub") = runBlocking { source.book(documents.uri(name)) }

    private fun readBook(content: ByteArray): EpubBook {
        save(content)
        return (read() as DataResult.Ok).value
    }

    private var lastModified = 1_000_000L

    /** Each file gets its own date, so that the cache never answers for the one before. */
    private fun assertInvalid(content: ByteArray) {
        lastModified += 1_000
        save(content, lastModified)
        assertEquals(DataResult.Invalid, read())
        assertNoCopyIsLeft()
    }

    private fun assertNoCopyIsLeft() =
        assertEquals(emptyList<File>(), cache.listFiles().orEmpty().filter { it.extension != "json" })

    private fun assertCover(expected: Int, cover: Bitmap?) {
        val color = checkNotNull(cover).getPixel(cover.width / 2, cover.height / 2)
        listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).forEach {
            assertTrue("$color", abs(it(color) - it(expected)) < 10)
        }
    }

    /** A valid package document with these parts. */
    private fun opf(title: String = "Book", metadata: String = "", manifest: String = "") = """
        <package version="3.0"><metadata><dc:title>$title</dc:title>$metadata</metadata>
        <manifest>$manifest</manifest></package>
    """.trimIndent().encodeToByteArray()

    private fun opfWithCover(link: String) = opf(manifest = """<item id="c" href="$link" properties="cover-image"/>""")

    @Test
    fun readsAnEpub2WithAccentsAndACoverInAnotherFolder() {
        val book = readBook(epub(epubResource("epub2.opf"), "images/capa nº1.png" to image(Color.RED)))

        assertEquals("Memórias Póstumas de Brás Cubas", book.title)
        assertEquals("Machado de Assis", book.author)
        assertCover(Color.RED, book.cover)
        assertNoCopyIsLeft()
    }

    @Test
    fun readsAnEpub3WithSeveralTitlesAndAuthors() {
        val book = readBook(epub(epubResource("epub3.opf"), "OEBPS/cover.png" to image(Color.BLUE)))

        assertEquals("As Farpas & outros textos", book.title)
        assertEquals("Ramalho Ortigão", book.author)
        assertCover(Color.BLUE, book.cover)
    }

    @Test
    fun readsOtherEncodings() {
        val text = epubResource("epub2.opf").decodeToString()
        val latin = text.replace("UTF-8", "ISO-8859-1").toByteArray(Charsets.ISO_8859_1)
        assertEquals("Memórias Póstumas de Brás Cubas", readBook(epub(latin)).title)

        save(epub(text.replace("UTF-8", "UTF-16").toByteArray(Charsets.UTF_16)), modified = 2_000_000)
        assertEquals("Memórias Póstumas de Brás Cubas", (read() as DataResult.Ok).value.title)
    }

    @Test
    fun aBookWithoutAuthorAndCoverStillHasItsTitle() {
        val book = readBook(epub(epubResource("no_author_no_cover.opf")))

        assertEquals("Anonymous", book.title)
        assertNull(book.author)
        assertNull(book.cover)
    }

    @Test
    fun aBookWithoutTitleHasNone() = assertNull(readBook(epub(opf(title = ""))).title)

    @Test
    fun aCoverThatAndroidCannotReadIsLeftOut() {
        val book = readBook(epub(epubResource("svg_cover.opf"), "OEBPS/cover.svg" to epubResource("cover.svg")))

        assertEquals("Drawn cover", book.title)
        assertEquals("Ada", book.author)
        assertNull(book.cover)
    }

    @Test
    fun aMissingDamagedOrHugeCoverIsLeftOut() {
        val png = image(Color.RED)
        // The header of a PNG says its size: 30,000 by 30,000 pixels.
        val huge = png.copyOf().also { ByteBuffer.wrap(it).putInt(16, 30_000).putInt(20, 30_000) }
        listOf(null, ByteArray(100), png.copyOf(20), huge, ByteArray(9 * 1024 * 1024)).forEachIndexed { i, cover ->
            val files = listOfNotNull(cover?.let { "OEBPS/c.png" to it }).toTypedArray()
            save(epub(opfWithCover("c.png"), *files), name = "$i.epub")

            val book = (read("$i.epub") as DataResult.Ok).value
            assertEquals("Book", book.title)
            assertNull("Cover $i", book.cover)
        }
    }

    @Test
    fun aLargeCoverIsMadeSmallAndKeepsItsShape() {
        val jpeg = image(Color.RED, width = 1600, height = 2400, format = Bitmap.CompressFormat.JPEG)
        val cover = checkNotNull(readBook(epub(opfWithCover("c.jpg"), "OEBPS/c.jpg" to jpeg)).cover)

        assertEquals(COVER_WIDTH to COVER_HEIGHT, cover.width to cover.height)
        assertCover(Color.RED, cover)
    }

    @Test
    fun aVeryLongCoverStaysInItsSpace() {
        val cover = checkNotNull(smallCover(image(Color.RED, width = 3, height = 9000)))

        assertEquals(1 to COVER_HEIGHT, cover.width to cover.height)
    }

    @Test
    fun aTransparentCoverIsOnWhite() = assertCover(Color.WHITE, smallCover(image(Color.TRANSPARENT)))

    @Test
    fun aVeryLongTitleIsCut() = assertEquals(500, readBook(epub(opf(title = "a".repeat(100_000)))).title?.length)

    @Test
    fun damagedFilesAreInvalid() {
        val good = epub(epubResource("epub3.opf"))
        assertInvalid(ByteArray(0))
        assertInvalid("Not a ZIP file".encodeToByteArray())
        assertInvalid(good.copyOf(good.size / 2))
        assertInvalid(good.copyOfRange(good.size / 2, good.size))
    }

    @Test
    fun everyDamagedByteIsHandled() {
        val good = epub(epubResource("epub3.opf"), "OEBPS/cover.png" to image(Color.BLUE))
        for (i in good.indices step 7) {
            save(good.copyOf().also { it[i] = (it[i].toInt() xor 0xFF).toByte() }, modified = 1_000L * (i + 1))
            read()
        }
        assertNoCopyIsLeft()
    }

    @Test
    fun aZipThatIsNotABookIsInvalid() {
        val container = "META-INF/container.xml"
        assertInvalid(zip("notes.txt" to ByteArray(10)))
        assertInvalid(zip(container to "<container/>".encodeToByteArray()))
        assertInvalid(zip(container to epubResource("container.xml")))
        assertInvalid(epub("<html/>".encodeToByteArray()))
        assertInvalid(epub("<package><metadata>".encodeToByteArray()))
        assertInvalid(epub(ByteArray(0)))
    }

    @Test
    fun entitiesAreNeverLoadedOrExpanded() {
        assertInvalid(epub(epubResource("external_entity.opf")))
        assertInvalid(epub(epubResource("entity_bomb.opf")))
    }

    @Test
    fun linksOutOfTheArchiveAreInvalid() {
        listOf(
            "../../cover.png",
            "%2e%2e/%2E%2E/cover.png",
            "/etc/cover.png",
            "..\\..\\cover.png",
            "file:///sdcard/cover.png",
            "https://example.com/cover.png",
            "//example.com/cover.png",
            "data:image/png;base64,AAAA"
        ).forEachIndexed { i, link ->
            // The archive has files with those names, so only the check can refuse them.
            val files = arrayOf("../cover.png" to image(Color.RED), link to image(Color.RED))
            save(epub(opfWithCover(link), *files), name = "$i.epub")
            assertEquals(link, DataResult.Invalid, read("$i.epub"))
        }
        val container = epubResource("container.xml").decodeToString().replace("OEBPS/", "../")
        assertInvalid(zip("META-INF/container.xml" to container.encodeToByteArray(), "../content.opf" to opf()))
    }

    @Test
    fun aPackageThatGrowsTooLargeIsInvalid() {
        val spaces = " ".repeat(3 * 1024 * 1024)
        val book = epub(opf(metadata = spaces))
        assertTrue(book.size < 10_000)
        assertInvalid(book)
    }

    @Test
    fun aVeryDeepPackageIsInvalid() = assertInvalid(epub(opf(metadata = "<a>".repeat(10_000) + "</a>".repeat(10_000))))

    @Test
    fun aZipThatClaimsAHugeListOfFilesIsNotOpened() {
        val book = epub(opf())
        val end = ByteBuffer.wrap(book).order(ByteOrder.LITTLE_ENDIAN)
        end.putInt(book.size - 22 + 12, 200 * 1024 * 1024)
        assertInvalid(book)
    }

    @Test
    fun aFileThatSaysItIsTooLargeIsNotEvenOpened() {
        save(epub(opf()))
        documents.claimedSizes["book.epub"] = 257L * 1024 * 1024

        assertEquals(DataResult.Invalid, read())
        assertEquals(0, documents.opened)
    }

    @Test
    fun copyingStopsAtTheLimitWhateverTheSizeSays() {
        val output = ByteArrayOutputStream()
        val endless = object : InputStream() {
            override fun read() = 0
        }
        assertEquals(false, endless.copyUpTo(100_000, output))
        assertTrue(output.size() <= 100_000)
        assertEquals(true, ByteArray(100).inputStream().copyUpTo(100, output))
    }

    @Test
    fun aFileThatIsGoneIsMissing() {
        assertEquals(DataResult.Missing, read())

        documents.queryFailure = IllegalArgumentException("Missing file")
        assertEquals(DataResult.Missing, read())
    }

    @Test
    fun aFileWithoutAccessIsInvalidAndIsReadOnceAccessIsBack() {
        save(epub(opf()))
        documents.queryFailure = SecurityException("No access")
        assertEquals(DataResult.Invalid, read())

        documents.queryFailure = null
        assertEquals("Book", (read() as DataResult.Ok).value.title)
    }

    @Test
    fun aSecondReadUsesTheCache() {
        val book = readBook(epub(epubResource("epub3.opf"), "OEBPS/cover.png" to image(Color.BLUE)))
        assertSame(book, (read() as DataResult.Ok).value)
        assertEquals(1, documents.opened)

        source = newSource()
        val saved = (read() as DataResult.Ok).value
        assertEquals(1, documents.opened)
        assertEquals(book.title, saved.title)
        assertEquals(book.author, saved.author)
        assertCover(Color.BLUE, saved.cover)
        assertSame(saved.cover, (read() as DataResult.Ok).value.cover)
    }

    private fun title() = runBlocking { source.title(documents.uri("book.epub")) }

    /** The cover that was left out is read when it is needed, also after a restart, and then kept. */
    @Test
    fun theTitleAloneDecodesNoCoverAndTheCoverStillComesLater() {
        for (restart in listOf(false, true)) {
            cache.deleteRecursively()
            source = newSource()
            save(epub(epubResource("epub3.opf"), "OEBPS/cover.png" to image(Color.BLUE)))
            CoverDecodes.reset()
            documents.opened = 0
            repeat(2) { assertEquals(DataResult.Ok("As Farpas & outros textos"), title()) }
            assertEquals(0, CoverDecodes.count)
            assertEquals(1, documents.opened)

            if (restart) source = newSource()
            repeat(2) { assertCover(Color.BLUE, (read() as DataResult.Ok).value.cover) }
            assertEquals(2, documents.opened)
            source = newSource()
            assertCover(Color.BLUE, (read() as DataResult.Ok).value.cover)
            assertEquals(2, documents.opened)
        }
    }

    @Test
    fun theTitleOfABookSavedWithItsCoverDecodesNoneAndKeepsIt() {
        readBook(epub(epubResource("epub3.opf"), "OEBPS/cover.png" to image(Color.BLUE)))
        source = newSource()
        CoverDecodes.reset()
        assertEquals(DataResult.Ok("As Farpas & outros textos"), title())
        assertEquals(0, CoverDecodes.count)

        assertCover(Color.BLUE, (read() as DataResult.Ok).value.cover)
        assertEquals(1, documents.opened)
    }

    @Test
    fun aBookWithoutACoverIsReadOnceForItsTitleAndForItself() {
        save(epub(epubResource("no_author_no_cover.opf")))
        assertEquals(DataResult.Ok("Anonymous"), title())
        assertNull((read() as DataResult.Ok).value.cover)
        assertEquals(1, documents.opened)
    }

    @Test
    fun theTitleOfADamagedOrMissingFileIsNotKnown() {
        assertEquals(DataResult.Missing, title())
        save(ByteArray(100))
        assertEquals(DataResult.Invalid, title())
    }

    @Test
    fun aDamagedFileIsAlsoReadOnce() {
        save(ByteArray(100))
        assertEquals(DataResult.Invalid, read())
        assertEquals(DataResult.Invalid, read())
        source = newSource()
        assertEquals(DataResult.Invalid, read())
        assertEquals(1, documents.opened)
    }

    @Test
    fun aChangedFileIsReadAgain() {
        assertEquals("First", readBook(epub(opf(title = "First"))).title)

        // The same size at another time, then another size at the same time.
        save(epub(opf(title = "Other")), modified = 2_000_000)
        assertEquals("Other", (read() as DataResult.Ok).value.title)
        save(epub(opf(title = "A longer and different title")), modified = 2_000_000)
        assertEquals("A longer and different title", (read() as DataResult.Ok).value.title)
        assertEquals(3, documents.opened)

        source = newSource()
        save(epub(opf(title = "After a restart")), modified = 3_000_000)
        assertEquals("After a restart", (read() as DataResult.Ok).value.title)
    }

    @Test
    fun aFileOfUnknownSizeIsReadEveryTime() {
        documents.claimedSizes["book.epub"] = null
        assertEquals("First", readBook(epub(opf(title = "First"))).title)
        assertEquals("Other", readBook(epub(opf(title = "Other"))).title)
    }

    @Test
    fun twoReadsAtTheSameTimeOpenTheFileOnce() = runBlocking {
        save(epub(opf()))
        List(4) {
            async { source.book(documents.uri("book.epub")) }
        }.awaitAll().forEach { assertTrue(it is DataResult.Ok) }
        assertEquals(1, documents.opened)
    }

    @Test
    fun aDamagedCacheIsReplaced() {
        readBook(epub(opfWithCover("c.png"), "OEBPS/c.png" to image(Color.RED)))
        val saved = cache.listFiles().orEmpty().single()
        val brokenCover = saved.readText().replace(Regex("\"cover\":\"[^\"]*\""), "\"cover\":\"AAAA\"")
        listOf("{", brokenCover).forEach {
            saved.writeText(it)
            source = newSource()
            assertNotNull((read() as DataResult.Ok).value.cover)
        }
        assertEquals(3, documents.opened)
    }

    @Test
    fun theBookIsShownWhenItCannotBeSaved() {
        save(epub(opf()))
        // A folder in the place of the saved file.
        read()
        val saved = cache.listFiles().orEmpty().single()
        saved.delete()
        File(saved, "in the way").mkdirs()
        source = newSource()

        assertTrue(read() is DataResult.Ok)
        assertTrue(read() is DataResult.Ok)
        assertEquals(2, documents.opened)
    }

    @Test
    fun theCacheKeepsOnlyTheLastBooks() {
        val count = BookCache.MAX_FILES + 5
        repeat(count) {
            save(epub(opf(title = "Book $it")), name = "$it.epub")
            read("$it.epub")
        }
        assertEquals(BookCache.MAX_FILES, cache.listFiles().orEmpty().size)

        source = newSource()
        read("${count - 1}.epub")
        assertEquals(count, documents.opened)
    }
}
