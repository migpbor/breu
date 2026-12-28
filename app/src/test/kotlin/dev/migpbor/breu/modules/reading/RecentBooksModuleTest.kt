package dev.migpbor.breu.modules.reading

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.edit.ModuleSettingsForm
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.CoverDecodes
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.books.epub
import dev.migpbor.breu.data.books.epubResource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.koreader.KOREADER_PACKAGE
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.inKoreaderProvider
import dev.migpbor.breu.data.koreader.installKoreader
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BuiltInSlots
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.ProgressSize
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The module on a real page, on top of the real sources and copies of the files that KOReader made. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [CoverDecodes::class])
class RecentBooksModuleTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var module: RecentBooksModule

    /** With covers, unless a test is about the lines without them. */
    private var settings by mutableStateOf(ModuleSettings().with(RecentBooksModule.style, "covers"))
    private var size by mutableStateOf<ModuleSize?>(ModuleSize(15))
    private val otherProgress = RecordedProgress()
    private var drawsOtherProgress by mutableStateOf(false)
    private var closed by mutableStateOf(false)
    private var pageId by mutableStateOf<String?>(null)
    private var setups = 0
    private var edits = 0

    private val cache
        get() = File(temporary.root, "cache")

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        val fixtures = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
        fixtures.resolve("Books").copyRecursively(phone.root.resolve("Books"))
        listOf("settings.reader.lua", "history.lua").forEach {
            fixtures.resolve(it).copyTo(phone.root.resolve("koreader/$it"))
        }
        folders = FoldersSource(app, File(temporary.root, "folders.json"), File(STORAGE), UiTestSources.scope())
        module = moduleWith(app)
        // Without this, Robolectric starts activities that do not exist.
        shadowOf(app).checkActivities(true)
    }

    private fun moduleWith(context: Context) = RecentBooksModule(
        folders,
        KoreaderBooksSource(
            app,
            folders,
            EpubSource(app, cache, UiTestSources.dispatcher),
            UiTestSources.dispatcher
        ),
        KoreaderApp(context)
    )

    private fun installKoreader() = app.installKoreader()

    private fun chooseFolders() = runBlocking {
        val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
        folders.keep(chosen.koreader, FolderUse.Koreader)
        folders.keep(chosen.books.single(), FolderUse.Books)
        assertEquals(DataResult.Ok(Unit), folders.save(chosen))
    }

    private fun show(theme: String = "dark", module: RecentBooksModule = this.module) {
        compose.setContent {
            val pages =
                listOf(Page("1", modules = listOf(ModuleInstance("books", module.id, settings, size))), Page("2"))
            BreuTheme(
                darkTheme = theme == "dark",
                theme = when {
                    closed -> AllClosed.theme
                    drawsOtherProgress -> otherProgress.theme
                    else -> DefaultTheme
                },
                registry = when {
                    closed -> AllClosed.registry
                    drawsOtherProgress -> otherProgress.registry
                    else -> BuiltInSlots
                }
            ) {
                NavigationHost(
                    layout = Layout(pages = pages),
                    registry = ModuleRegistry(listOf(module)),
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onEdit = { edits++ },
                    onSetUp = { setups++ },
                    onSearch = {}
                )
            }
        }
        compose.waitForIdle()
    }

    private val history
        get() = File(phone.root, "koreader/history.lua")

    private fun progressFile(book: String) = File(phone.root, "Books/$book.sdr/metadata.epub.lua")

    private fun File.edit(old: String, new: String) {
        val text = readText()
        assertTrue("$old is not in $name", old in text)
        writeText(text.replace(old, new))
    }

    /** A history of twelve books, the newest first, with covers of the largest size that the cache keeps. */
    private fun openTwelveBooks() {
        val fixture = File(phone.root, "Books/Just started.sdr/metadata.epub.lua")
        val entries = TITLES.mapIndexed { index, title ->
            val opf = epubResource("epub3.opf").decodeToString()
                .replace("As Farpas &amp; outros textos", title)
                .encodeToByteArray()
            File(phone.root, "Books/Book $index.epub").writeBytes(epub(opf, "OEBPS/cover.png" to colorCover(index)))
            fixture.copyTo(progressFile("Book $index"))
            """[${index + 1}] = { ["time"] = ${2_000_000_000 - index}, ["file"] = "$STORAGE/Books/Book $index.epub" },"""
        }
        history.writeText(entries.joinToString("\n", prefix = "return {\n", postfix = "\n}\n"))
    }

    private fun colorCover(index: Int): ByteArray {
        val cover = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888)
        val hue = index * 360f / TITLES.size
        Canvas(cover).apply {
            drawColor(Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.6f)))
            drawCircle(240f, 270f, 130f, Paint().apply { color = 0xFFFFB300.toInt() })
            drawRect(0f, 530f, 480f, 720f, Paint().apply { color = Color.HSVToColor(floatArrayOf(hue, 0.8f, 0.3f)) })
        }
        return ByteArrayOutputStream().also { cover.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun leaveAndComeBack(whileAway: () -> Unit) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        whileAway()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    private fun showsColor(): Boolean {
        val image = compose.screenImage()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        // Rounding in the filter may leave the channels one step apart.
        return pixels.any {
            val channels = listOf(Color.red(it), Color.green(it), Color.blue(it))
            channels.max() - channels.min() > 4
        }
    }

    private fun assertLine(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun assertNothingScrolls() = compose.onAllNodes(hasScrollAction()).assertCountEquals(0)

    private fun showOnly(count: String) {
        settings = settings.with(RecentBooksModule.count, count)
        compose.waitForIdle()
    }

    private fun captureCounts(theme: String) {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        show(theme)
        assertLine(TITLES[2])
        compose.onNodeWithText(TITLES[5]).assertDoesNotExist()
        assertTrue(showsColor())
        compose.captureScreen("recent_books_5_$theme")

        showOnly("3")
        assertLine(TITLES[2])
        compose.onNodeWithText(TITLES[3]).assertDoesNotExist()
        compose.captureScreen("recent_books_3_$theme")

        settings = settings.with(RecentBooksModule.coverColor, false)
        assertFalse(showsColor())
        compose.captureScreen("recent_books_gray_$theme")

        settings = settings.with(RecentBooksModule.coverColor, true)
        showOnly("10")
        compose.captureScreen("recent_books_10_$theme")
        assertNothingScrolls()
        // On the whole page there is room for seven, and never for half of one.
        size = ModuleSize(PAGE_ROWS)
        assertLine(TITLES[6])
        compose.onNodeWithText(TITLES[8]).assertDoesNotExist()
        compose.captureScreen("recent_books_10_whole_page_$theme")
    }

    @Test
    fun countsDark() = captureCounts("dark")

    @Test
    fun countsLight() = captureCounts("light")

    private fun captureCompact(theme: String) {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        settings = ModuleSettings()
        size = null
        CoverDecodes.reset()
        show(theme)
        TITLES.take(5).forEach(::assertLine)
        assertFalse("No cover", showsColor())
        val (title, number) = listOf(TITLES[0], "0% read").map {
            compose.onAllNodesWithText(it, useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        }
        assertTrue("In one line", number.top < title.bottom && number.left > title.right - 1)
        assertNothingScrolls()
        compose.captureScreen("recent_books_compact_$theme")

        // What the default page gives them.
        size = ModuleSize(4)
        TITLES.take(2).forEach(::assertLine)
        compose.onNodeWithText(TITLES[2]).assertIsNotDisplayed()
        compose.captureScreen("recent_books_compact_two_$theme")

        // A place too low for a cover shows the lines, whatever the setting says.
        settings = settings.with(RecentBooksModule.style, "covers")
        TITLES.take(2).forEach(::assertLine)
        assertFalse(showsColor())
        size = ModuleSize(9)
        assertLine(TITLES[0])
        assertTrue(showsColor())
    }

    @Test
    fun compactDark() = captureCompact("dark")

    @Test
    fun compactLight() = captureCompact("light")

    /** The books of the fixtures: finished, left at the first and last page, without cover and without progress. */
    private fun captureFixtures(theme: String) {
        installKoreader()
        chooseFolders()
        showOnly("10")
        size = ModuleSize(PAGE_ROWS)
        show(theme)
        assertLine("Damaged progress")
        assertLine("The progress could not be read.")
        compose.onNodeWithText(CURRENT).assertDoesNotExist()
        compose.captureScreen("recent_books_states_$theme")
    }

    @Test
    fun fixturesDark() = captureFixtures("dark")

    @Test
    fun fixturesLight() = captureFixtures("light")

    /** Each problem follows from the one before, as the user solves them. */
    private fun captureProblems(theme: String) {
        show(theme)
        assertLine("KOReader is not installed.")
        compose.captureScreen("recent_books_no_koreader_$theme")

        leaveAndComeBack { installKoreader() }
        assertLine("Tap to choose your reading folders.")
        compose.captureScreen("recent_books_no_folders_$theme")

        val saved = history.readText()
        assertTrue(history.delete())
        chooseFolders()
        assertLine(NO_BOOKS)
        compose.onNodeWithText(NO_BOOKS).assertHasNoClickAction()
        compose.captureScreen("recent_books_no_history_$theme")

        leaveAndComeBack { history.writeText(saved.take(300)) }
        assertLine(UNREADABLE)
        compose.captureScreen("recent_books_unreadable_$theme")

        leaveAndComeBack {
            history.writeText(saved)
            val reader = File(phone.root, "koreader/settings.reader.lua")
            reader.writeText(reader.readText().replace("""_folder"] = "doc"""", """_folder"] = "dir""""))
            progressFile("Finished").delete()
        }
        assertLine("No progress: set KOReader’s book metadata location to book folder.")
        assertLine("Finished")
        compose.captureScreen("recent_books_central_folder_$theme")
    }

    @Test
    fun problemsDark() = captureProblems("dark")

    @Test
    fun problemsLight() = captureProblems("light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextInPortuguese() {
        installKoreader()
        chooseFolders()
        show()
        assertLine("Just started")
        compose.captureScreen("recent_books_large_text_pt_dark")
    }

    @Test
    fun theThemeChoosesHowTheProgressIsDrawn() {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        progressFile("Book 0").edit("0.0041666666666667", "0.25")
        showOnly("3")
        show()
        assertEquals(emptySet<RecordedProgress.Drawing>(), otherProgress.drawings)
        val before = compose.screenImage()
        drawsOtherProgress = true
        assertFalse("The line is still there", before.sameAs(compose.screenImage()))
        assertEquals(
            setOf(0.25f, 0.0041666666666667f).map {
                RecordedProgress.Drawing(it, finished = false, ProgressSize.Compact)
            }.toSet(),
            otherProgress.drawings
        )
        assertLine("25% read")
    }

    /** At 100% without the mark of KOReader, and with it at 80%. */
    @Test
    fun aFinishedBookSaysReadWithoutAPercentageAndHasItsProgressFull() {
        installKoreader()
        chooseFolders()
        progressFile("Finished").edit("[\"percent_finished\"] = 1", "[\"percent_finished\"] = 0.8")
        history.writeText(
            listOf("Finished", "Last page").mapIndexed { index, book ->
                """[${index + 1}] = { ["time"] = ${2_000_000_000 - index}, ["file"] = "$STORAGE/Books/$book.epub" },"""
            }.joinToString("\n", prefix = "return {\n", postfix = "\n}\n")
        )
        drawsOtherProgress = true
        show()
        val books = listOf("Finished", "Last page")
        books.forEach { compose.onNodeWithText(it).assertSaysOnly(it, "Ann Example", "Read") }
        assertEquals(
            setOf(RecordedProgress.Drawing(1f, finished = true, ProgressSize.Compact)),
            otherProgress.drawings
        )
        drawsOtherProgress = false
        books.forEach { compose.onNodeWithText(it).assertSaysOnly(it, "Ann Example", "Read") }
    }

    @Test
    fun aTapSendsThatBookToKoreader() {
        installKoreader()
        chooseFolders()
        show()
        compose.onNodeWithText("Last page").performClick()

        val request = shadowOf(app).nextStartedActivity
        assertEquals(KOREADER_PACKAGE, request.`package`)
        assertEquals(Intent.ACTION_VIEW, request.action)
        assertEquals("application/epub+zip", request.type)
        assertEquals(inKoreaderProvider("Books/Last page.epub"), request.data)
        assertEquals(0, edits)
    }

    private fun assertRowsOpenTheirOwnFiles(files: List<String>) = files.forEachIndexed { row, file ->
        val title = TITLES[file.removePrefix("Book ").toInt()]
        compose.onNodeWithText(title).performClick()
        assertEquals("Row $row", inKoreaderProvider("Books/$file.epub"), shadowOf(app).nextStartedActivity.data)
    }

    @Test
    fun eachRowOpensItsOwnFileAlsoAfterTheListChanges() {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        showOnly("10")
        size = ModuleSize(PAGE_ROWS)
        show()
        assertRowsOpenTheirOwnFiles((0..6).map { "Book $it" })

        // As after reading the fourth book and going back to the one that was current.
        leaveAndComeBack {
            val lines = history.readLines().filter { "Book" in it }
            val moved = listOf(lines[3]) + (lines - lines[3])
            history.writeText(
                moved.mapIndexed { index, line -> line.replaceBefore(" = {", "[${index + 1}]") }
                    .joinToString("\n", prefix = "return {\n", postfix = "\n}\n")
            )
        }
        assertRowsOpenTheirOwnFiles(listOf(3, 0, 1, 2, 4, 5, 6).map { "Book $it" })
    }

    /** KOReader would open its last book instead. */
    @Test
    fun aBookThatIsGoneLeavesALineAndDoesNotStartKoreader() {
        installKoreader()
        chooseFolders()
        show()
        assertTrue(File(phone.root, "Books/Last page.epub").delete())
        compose.onNodeWithText("Last page").performClick()
        assertLine(UNREADABLE)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aLongPressAndASwipeOnABookBelongToThePage() {
        installKoreader()
        chooseFolders()
        show()
        compose.onNodeWithText("Last page").performTouchInput { longClick() }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
        compose.chooseInMenu("Edit page")
        assertEquals(1, edits)
        compose.onNodeWithText("Last page").performTouchInput { swipeLeft() }
        assertEquals("2", pageId)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun theUnreadableLineStartsTheSetup() {
        installKoreader()
        chooseFolders()
        history.writeText("return")
        show()
        compose.onNodeWithText(UNREADABLE).performClick()
        assertEquals(1, setups)
    }

    @Test
    fun aBookThatCannotBeSharedLeavesALine() {
        installKoreader()
        chooseFolders()
        val refusing = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) = throw SecurityException("No access")
        }
        show(module = moduleWith(refusing))
        compose.onNodeWithText("Last page").performClick()
        assertLine(UNREADABLE)
    }

    /**
     * A cover can only be decoded from its EPUB or from the cache on the phone. With the cache deleted, decoding one
     * again would open its EPUB, so covers on screen with no file opened are the ones already in memory.
     */
    @Test
    fun resizingAndComingBackDecodeNoCoverAgain() {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        showOnly("10")
        show()
        assertLine(TITLES[0])
        assertEquals("Each book was read once", 10, phone.opened.count { it.endsWith(".epub") })
        assertEquals(10, checkNotNull(cache.listFiles()).size)
        assertTrue(cache.deleteRecursively())
        phone.opened.clear()

        repeat(2) {
            size = ModuleSize(PAGE_ROWS)
            assertLine(TITLES[6])
            assertTrue(showsColor())
            size = ModuleSize(15)
            assertLine(TITLES[0])
        }
        pageId = "2"
        compose.waitForIdle()
        compose.onNodeWithText(TITLES[0]).assertIsNotDisplayed()
        pageId = "1"
        compose.waitForIdle()
        assertLine(TITLES[0])
        assertTrue(showsColor())
        leaveAndComeBack { }
        assertLine(TITLES[0])
        assertTrue(showsColor())

        assertEquals(emptyList<String>(), phone.opened)
        assertFalse("Nothing was cached again", cache.exists())
    }

    private fun assertClosedLine(summary: String, name: String = "Recent books") {
        val line = compose.onNodeWithText(name).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(listOf(name, summary), line.config[SemanticsProperties.Text].map { it.text })
    }

    /** Each problem follows from the one before, as the user solves them. */
    private fun captureClosed(theme: String) {
        closed = true
        show(theme)
        assertClosedLine("KOReader is not installed.")
        compose.captureScreen("recent_books_closed_no_koreader_$theme")

        leaveAndComeBack { installKoreader() }
        assertClosedLine("Tap to choose your reading folders.")
        compose.captureScreen("recent_books_closed_no_folders_$theme")

        chooseFolders()
        compose.waitForIdle()
        // The latest one is the finished book of the fixtures.
        assertClosedLine("5 books · Finished")
        compose.captureScreen("recent_books_closed_finished_$theme")

        val saved = history.readText()
        leaveAndComeBack { history.writeText(saved.take(300)) }
        assertClosedLine(UNREADABLE)
        compose.captureScreen("recent_books_closed_unreadable_$theme")

        leaveAndComeBack { history.delete() }
        assertClosedLine(NO_BOOKS)
        compose.captureScreen("recent_books_closed_none_$theme")
    }

    @Test
    fun closedDark() = captureClosed("dark")

    @Test
    fun closedLight() = captureClosed("light")

    private fun captureClosedLongTitle(theme: String) {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        history.edit("/Book 0.epub", "/Gone.epub")
        showOnly("10")
        closed = true
        show(theme)
        assertClosedLine("10 books · ${TITLES[1]}")
        compose.captureScreen("recent_books_closed_long_title_$theme")
    }

    @Test
    fun closedLongTitleDark() = captureClosedLongTitle("dark")

    @Test
    fun closedLongTitleLight() = captureClosedLongTitle("light")

    @Test
    @Config(qualifiers = "+pt-rBR")
    fun oneClosedBookInPortuguese() {
        installKoreader()
        chooseFolders()
        history.writeText("""return { { ["time"] = 1, ["file"] = "$STORAGE/Books/Finished.epub" } }""")
        closed = true
        show()
        assertClosedLine("1 livro · Finished", name = "Livros recentes")
    }

    @Test
    fun closedBooksDecodeNoCover() {
        installKoreader()
        chooseFolders()
        openTwelveBooks()
        closed = true
        CoverDecodes.reset()
        show()
        assertClosedLine("5 books · ${TITLES[0]}")
        assertEquals(0, CoverDecodes.count)
        assertEquals("Only the latest book was opened", 1, cache.listFiles().orEmpty().size)

        closed = false
        compose.waitForIdle()
        assertTrue("The open books have their covers", showsColor())
        assertTrue(CoverDecodes.count > 0)
    }

    @Test
    fun theDefaultLayoutHoldsTheModuleAndItsColorSettingHasTheBatteryNote() {
        assertTrue(DefaultLayout.pages.first { it.id == DefaultPages.READING }.modules.any { it.moduleId == module.id })
        val instance = ModuleInstance("books", module.id)
        compose.setContent {
            BreuTheme { Column { ModuleSettingsForm(PlacedModule(instance, module), {}, {}, null, onChange = {}) } }
        }
        compose.onNodeWithText("5 books").assertIsSelected()
        listOf("3 books", "10 books").forEach { compose.onNodeWithText(it).assertIsNotSelected() }
        compose.onNodeWithText("Titles in one line").assertIsSelected()
        compose.onNodeWithText("Show the covers in color").assertIsOn()
        // Of the style with covers and of their color.
        compose.onAllNodesWithText("Can use more battery.").assertCountEquals(2)
    }

    private companion object {
        const val CURRENT = "Memórias de um coração à toa"
        const val NO_BOOKS = "No other recent books in KOReader."
        const val UNREADABLE = "Books not readable. Tap to check folders."
        val TITLES = listOf(
            "Dom Casmurro",
            "História da vida do capitão que atravessou sete mares à procura de uma ilha que ninguém mais viu",
            "Quincas Borba",
            "O Cortiço",
            "Iracema",
            "Helena",
            "Lucíola",
            "Til",
            "Senhora",
            "Esaú e Jacó",
            "Ressurreição",
            "Inocência"
        )
    }
}
