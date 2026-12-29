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
import androidx.compose.ui.test.assertIsOn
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
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.KOREADER_ACTIVITY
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
import dev.migpbor.breu.ui.theme.HalftoneCover
import dev.migpbor.breu.ui.theme.HalftoneLook
import dev.migpbor.breu.ui.theme.Halftones
import dev.migpbor.breu.ui.theme.PlainCover
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.brightParts
import dev.migpbor.breu.ui.theme.halftoneOf
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt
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

/** The module on a real page, on top of the real sources and a copy of the files that KOReader made. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [CoverDecodes::class])
class CurrentBookModuleTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var module: CurrentBookModule
    private var settings by mutableStateOf(ModuleSettings())
    private val otherProgress = RecordedProgress()
    private var drawsOtherProgress by mutableStateOf(false)
    private var inReticula by mutableStateOf(false)
    private var halftones = Halftones()

    /** The launcher then shows no page. */
    private var inSettings by mutableStateOf(false)
    private var closed by mutableStateOf(false)
    private var pageId by mutableStateOf<String?>(null)
    private var setups = 0
    private var edits = 0

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        val fixtures = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
        fixtures.resolve("Books").copyRecursively(phone.root.resolve("Books"))
        fixtures.resolve("settings.reader.lua").copyTo(phone.root.resolve("koreader/settings.reader.lua"))
        folders = FoldersSource(app, File(temporary.root, "folders.json"), File(STORAGE), UiTestSources.scope())
        module = moduleWith(app)
        // Without this, Robolectric starts activities that do not exist.
        shadowOf(app).checkActivities(true)
    }

    private fun moduleWith(context: Context) = CurrentBookModule(
        folders,
        KoreaderBooksSource(
            app,
            folders,
            EpubSource(app, File(temporary.root, "cache"), UiTestSources.dispatcher),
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

    private fun show(theme: String = "dark", module: CurrentBookModule = this.module) {
        compose.setContent {
            val pages = listOf(Page("1", modules = listOf(ModuleInstance("book", "current_book", settings))), Page("2"))
            BreuTheme(
                darkTheme = theme == "dark",
                theme = when {
                    closed -> AllClosed.theme
                    drawsOtherProgress -> otherProgress.theme
                    inReticula -> Reticula
                    else -> DefaultTheme
                },
                registry = when {
                    closed -> AllClosed.registry
                    drawsOtherProgress -> otherProgress.registry
                    else -> BuiltInSlots.copy(cover = listOf(PlainCover, HalftoneCover(halftones)))
                }
            ) {
                if (inSettings) return@BreuTheme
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

    private val readerSettings
        get() = File(phone.root, "koreader/settings.reader.lua")

    private fun progressFile(book: String) = File(phone.root, "Books/$book.sdr/metadata.epub.lua")

    /** Changes the file as KOReader does, which gives it a new date. */
    private fun File.edit(old: String, new: String) {
        val text = readText()
        assertTrue("$old is not in $name", old in text)
        val date = lastModified()
        writeText(text.replace(old, new))
        assertTrue(setLastModified(date + 1_000))
    }

    /** As if KOReader had opened the file [name] last. */
    private fun open(name: String) = readerSettings.edit("/Books/$CURRENT.epub", "/Books/$name")

    /** A new book with a cover in color, left at 47%. */
    private fun openBookInColor(title: String) {
        val opf = epubResource("epub3.opf").decodeToString()
            .replace("As Farpas &amp; outros textos", title)
            .encodeToByteArray()
        File(phone.root, "Books/Color.epub").writeBytes(epub(opf, "OEBPS/cover.png" to colorCover()))
        progressFile(CURRENT).copyTo(progressFile("Color"))
        open("Color.epub")
    }

    private fun colorCover(): ByteArray {
        val cover = Bitmap.createBitmap(300, 450, Bitmap.Config.ARGB_8888)
        val sun = Paint().apply { color = 0xFFFFB300.toInt() }
        Canvas(cover).apply {
            drawColor(0xFF1E5AA8.toInt())
            drawCircle(150f, 170f, 80f, sun)
            drawRect(0f, 330f, 300f, 450f, Paint().apply { color = 0xFFC62828.toInt() })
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

    private fun captureCover(theme: String) {
        installKoreader()
        chooseFolders()
        openBookInColor("As Farpas")
        show(theme)
        assertLine("As Farpas")
        assertLine("Ramalho Ortigão")
        assertLine("47% read")
        assertTrue(showsColor())
        compose.captureScreen("current_book_color_$theme")

        settings = settings.with(CurrentBookModule.coverColor, false)
        assertFalse(showsColor())
        compose.captureScreen("current_book_gray_$theme")
    }

    @Test
    fun coverDark() = captureCover("dark")

    @Test
    fun coverLight() = captureCover("light")

    private fun captureNoCover(theme: String) {
        installKoreader()
        chooseFolders()
        open("No cover.epub")
        show(theme)
        assertLine("No cover")
        assertLine("15% read")
        compose.captureScreen("current_book_no_cover_$theme")
    }

    @Test
    fun noCoverDark() = captureNoCover("dark")

    @Test
    fun noCoverLight() = captureNoCover("light")

    private fun captureLongTitle(theme: String) {
        installKoreader()
        chooseFolders()
        openBookInColor(LONG_TITLE)
        show(theme)
        assertLine(LONG_TITLE)
        assertLine("47% read")
        compose.captureScreen("current_book_long_title_$theme")
    }

    @Test
    fun longTitleDark() = captureLongTitle("dark")

    @Test
    fun longTitleLight() = captureLongTitle("light")

    /** Each problem follows from the one before, as the user solves them. */
    private fun captureProblems(theme: String) {
        show(theme)
        assertLine("KOReader is not installed. Get it at koreader.rocks.")
        compose.captureScreen("current_book_no_koreader_$theme")

        leaveAndComeBack { installKoreader() }
        assertLine("Your current book")
        assertLine("Choose folders")
        compose.captureScreen("current_book_no_folders_$theme")

        val saved = readerSettings.readText()
        readerSettings.edit("\"lastfile\"", "\"other\"")
        chooseFolders()
        assertLine(NO_BOOK)
        compose.captureScreen("current_book_none_opened_$theme")

        leaveAndComeBack { readerSettings.writeText(saved.take(1_500)) }
        assertLine(UNREADABLE)
        compose.captureScreen("current_book_unreadable_$theme")

        leaveAndComeBack {
            readerSettings.writeText(saved)
            open("Damaged progress.epub")
        }
        assertLine("Damaged progress")
        assertLine("The progress could not be read.")
        compose.captureScreen("current_book_progress_unreadable_$theme")

        leaveAndComeBack {
            readerSettings.edit("Damaged progress.epub", "No progress.epub")
            readerSettings.edit(
                """["document_metadata_folder"] = "doc"""",
                """["document_metadata_folder"] = "hash""""
            )
        }
        assertLine("No progress")
        assertLine("No progress: set KOReader’s book metadata location to book folder.")
        compose.captureScreen("current_book_central_folder_$theme")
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
        assertLine(CURRENT)
        compose.captureScreen("current_book_large_text_pt_dark")
    }

    @Test
    fun aTapSendsTheBookToKoreader() {
        installKoreader()
        chooseFolders()
        show()
        compose.onNodeWithText(CURRENT).performClick()

        val request = shadowOf(app).nextStartedActivity
        assertEquals(KOREADER_PACKAGE, request.`package`)
        assertEquals(Intent.ACTION_VIEW, request.action)
        assertEquals("application/epub+zip", request.type)
        assertEquals(inKoreaderProvider("Books/$CURRENT.epub"), request.data)
        assertEquals(0, edits)
    }

    /** KOReader would open its last book instead. */
    @Test
    fun aBookThatIsGoneLeavesItsLineAndDoesNotStartKoreader() {
        installKoreader()
        chooseFolders()
        show()
        assertTrue(File(phone.root, "Books/$CURRENT.epub").delete())
        compose.onNodeWithText(CURRENT).performClick()
        assertLine(UNREADABLE)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aLongPressAndASwipeOnTheBookBelongToThePage() {
        installKoreader()
        chooseFolders()
        show()
        compose.onNodeWithText(CURRENT).performTouchInput { longClick() }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
        compose.chooseInMenu("Edit page")
        assertEquals(1, edits)
        compose.onNodeWithText(CURRENT).performTouchInput { swipeLeft() }
        assertEquals("2", pageId)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun theLinesThatNeedTheFoldersStartTheirSetup() {
        installKoreader()
        show()
        compose.onNodeWithText("Choose folders").performClick()
        assertEquals(1, setups)

        chooseFolders()
        compose.waitForIdle()
        assertLine(CURRENT)
        leaveAndComeBack {
            phone.forgetPicks()
            phone.kept().forEach(phone::removeAccess)
        }
        compose.onNodeWithText(UNREADABLE).performClick()
        assertEquals(2, setups)
    }

    @Test
    fun aBookThatIsGoneShowsTheLineOfNoBook() {
        installKoreader()
        chooseFolders()
        assertTrue(File(phone.root, "Books/$CURRENT.epub").delete())
        show()
        compose.onNodeWithText(NO_BOOK).assertIsDisplayed().assertHasNoClickAction()
    }

    private fun captureOutside(theme: String) {
        installKoreader()
        chooseFolders()
        open("../Download/One.epub")
        show(theme)
        compose.captureScreen("current_book_outside_$theme")
        compose.onNodeWithText(OUTSIDE).assertIsDisplayed().performClick()
        assertEquals("It leads to the folders", 1, setups)

        closed = true
        assertClosedLine(OUTSIDE)
        compose.captureScreen("current_book_closed_outside_$theme")
    }

    @Test
    fun aBookOutsideTheFoldersLeadsToThemDark() = captureOutside("dark")

    @Test
    fun aBookOutsideTheFoldersLeadsToThemLight() = captureOutside("light")

    @Test
    fun koreaderRemovedAfterTheReadLeavesItsLine() {
        installKoreader()
        chooseFolders()
        show()
        shadowOf(app.packageManager).removeActivity(KOREADER_ACTIVITY)
        compose.onNodeWithText(CURRENT).performClick()
        assertLine("KOReader is not installed. Get it at koreader.rocks.")

        leaveAndComeBack { installKoreader() }
        assertLine(CURRENT)
    }

    @Test
    fun aBookThatCannotBeSharedLeavesItsLine() {
        installKoreader()
        chooseFolders()
        val refusing = object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) = throw SecurityException("No access")
        }
        show(module = moduleWith(refusing))
        compose.onNodeWithText(CURRENT).performClick()
        assertLine(UNREADABLE)
    }

    @Test
    fun comingBackShowsTheNewProgress() {
        installKoreader()
        chooseFolders()
        show()
        assertLine("47% read")
        leaveAndComeBack { progressFile(CURRENT).edit("0.46666666666667", "0.55") }
        assertLine("55% read")
    }

    @Test
    fun aBookOnHoldAndAFinishedOneSaySo() {
        installKoreader()
        chooseFolders()
        progressFile(CURRENT).edit("\"reading\"", "\"abandoned\"")
        show()
        assertLine("47% read, on hold")
        leaveAndComeBack { progressFile(CURRENT).edit("percent_finished", "other") }
        assertLine("On hold")
        leaveAndComeBack { open("Finished.epub") }
        compose.onNodeWithText("100% read").assertDoesNotExist()
        // Only the title of this book.
        compose.onAllNodesWithText("Finished", useUnmergedTree = true).assertCountEquals(1)
        assertLine("Read")
    }

    @Test
    fun theThemeChoosesHowTheProgressIsDrawn() {
        installKoreader()
        chooseFolders()
        show()
        assertEquals(emptySet<RecordedProgress.Drawing>(), otherProgress.drawings)
        val before = compose.screenImage()
        drawsOtherProgress = true
        assertFalse("The line is still there", before.sameAs(compose.screenImage()))
        assertEquals(
            setOf(RecordedProgress.Drawing(0.46666666666667f, finished = false, ProgressSize.Full)),
            otherProgress.drawings
        )
        assertLine("47% read")
    }

    /** At 100% without the mark of KOReader, and with it at 80%. */
    @Test
    fun aFinishedBookSaysReadWithoutAPercentageAndHasItsProgressFull() {
        installKoreader()
        chooseFolders()
        progressFile("Finished").edit("[\"percent_finished\"] = 1", "[\"percent_finished\"] = 0.8")
        drawsOtherProgress = true
        open("Last page.epub")
        show()
        val full = setOf(RecordedProgress.Drawing(1f, finished = true, ProgressSize.Full))
        compose.onNodeWithText("Last page").assertSaysOnly("Read", "Continue", "Last page", "Ann Example")
        assertEquals(full, otherProgress.drawings)
        drawsOtherProgress = false
        compose.onNodeWithText("Last page").assertSaysOnly("Read", "Continue", "Last page", "Ann Example")

        // Compose draws again only what changed, and this progress does not, so it starts again from the line.
        leaveAndComeBack { readerSettings.edit("Last page.epub", "Finished.epub") }
        compose.onNodeWithText("Finished").assertSaysOnly("Read", "Continue", "Finished", "Ann Example")
        otherProgress.drawings.clear()
        drawsOtherProgress = true
        compose.onNodeWithText("Finished").assertSaysOnly("Read", "Continue", "Finished", "Ann Example")
        assertEquals(full, otherProgress.drawings)
    }

    /** The text says it, and the dots nothing. */
    @Test
    fun reticulaReadsTheProgressOnce() {
        installKoreader()
        chooseFolders()
        inReticula = true
        open("Last page.epub")
        show()
        compose.onNodeWithText("Last page").assertSaysOnly("Last page", "Ann Example", "Read", "Continue")
        leaveAndComeBack {
            progressFile("Last page").edit("[\"percent_finished\"] = 1", "[\"percent_finished\"] = 0.47")
        }
        compose.onNodeWithText("Last page").assertSaysOnly("Last page", "Ann Example", "47% read", "Continue")
    }

    /** Neither a new read of the book nor another setting and back draws the dots of its cover again. */
    @Test
    fun reticulaDrawsTheDotsOfACoverOnce() {
        installKoreader()
        chooseFolders()
        openBookInColor("As Farpas")
        inReticula = true
        val drawn = mutableListOf<HalftoneLook>()
        halftones = Halftones { cover, look ->
            drawn += look
            halftoneOf(cover, look)
        }
        show()
        // Each picture draws the whole screen again.
        assertTrue(showsColor())
        assertEquals(1, drawn.size)
        // Opened again after another page, after the settings, and after Breu was away while KOReader saved.
        for ((page, hasCover) in listOf("2" to false, "1" to true)) {
            pageId = page
            compose.waitForIdle()
            assertEquals(hasCover, showsColor())
        }
        inSettings = true
        compose.onNodeWithText("47% read").assertDoesNotExist()
        inSettings = false
        assertTrue(showsColor())
        assertEquals(1, drawn.size)
        leaveAndComeBack { progressFile("Color").edit("] = 0.46666666666667", "] = 0.5") }
        compose.onNodeWithText("50% read").assertIsDisplayed()
        assertTrue(showsColor())
        assertEquals(1, drawn.size)

        settings = settings.with(CurrentBookModule.coverColor, false)
        assertFalse(showsColor())
        assertEquals(listOf(true, false), drawn.map { it.inColor })
        settings = settings.with(CurrentBookModule.coverColor, true)
        assertTrue(showsColor())
        assertEquals(2, drawn.size)
    }

    private fun captureStatesInReticula(theme: String) {
        inReticula = true
        show(theme)
        compose.captureScreen("reticula_current_book_no_koreader_$theme")
        installKoreader()
        leaveAndComeBack {}
        compose.captureScreen("reticula_current_book_no_folders_$theme")
        chooseFolders()
        openBookInColor("As Farpas e outros textos: crônicas de um tempo que não volta mais")
        progressFile("Color").writeText("return")
        leaveAndComeBack {}
        compose.captureScreen("reticula_current_book_unreadable_progress_$theme")
    }

    @Test
    fun statesInReticulaDark() = captureStatesInReticula("dark")

    @Test
    fun statesInReticulaLight() = captureStatesInReticula("light")

    /** What the text beside the cover says at each progress, and how much of the line of the page is bright. */
    private fun captureProgress(theme: String) {
        installKoreader()
        chooseFolders()
        openBookInColor("As Farpas")
        show(theme)
        var saved = "0.46666666666667"
        // Null for the 8 dp that a started book has at least.
        listOf(
            Triple("0", "0% read", 0f),
            Triple("0.01", "1% read", null),
            Triple("0.47", "47% read", 0.47f),
            Triple("1", "Read", 1f)
        ).forEach { (fraction, text, share) ->
            leaveAndComeBack { progressFile("Color").edit("] = $saved", "] = $fraction") }
            saved = fraction
            assertProgress(theme, text, share)
            compose.captureScreen("current_book_at_${(fraction.toFloat() * 100).roundToInt()}_$theme")
        }
        leaveAndComeBack {
            progressFile("Color").edit("] = 1,", "] = 0.8,")
            progressFile("Color").edit("\"reading\"", "\"complete\"")
        }
        assertProgress(theme, "Read", 1f)
        compose.captureScreen("current_book_finished_at_80_$theme")

        leaveAndComeBack { assertTrue(progressFile("Color").delete()) }
        assertProgress(theme, null, 0f)
        compose.captureScreen("current_book_without_progress_$theme")
    }

    private fun assertProgress(theme: String, text: String?, share: Float?) {
        val book = compose.onNodeWithText("As Farpas").fetchSemanticsNode()
        val spoken = book.config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOfNotNull(text, "Continue", "As Farpas", "Ramalho Ortigão"), spoken)
        if (theme != "dark") return
        // The whole line of the page, which ends above the dots.
        val read = share?.let { ((780 - 48) * 2 * it).roundToInt() } ?: 16
        val expected = listOf(0 until read).filterNot { it.isEmpty() }
        assertEquals(text, expected, compose.screenImage().brightParts(density = 2))
    }

    @Test
    fun progressDark() = captureProgress("dark")

    @Test
    fun progressLight() = captureProgress("light")

    private fun captureFinished(theme: String) {
        installKoreader()
        chooseFolders()
        open("Finished.epub")
        show(theme)
        assertLine("Read")
        compose.captureScreen("current_book_finished_$theme")
    }

    @Test
    fun finishedDark() = captureFinished("dark")

    @Test
    fun finishedLight() = captureFinished("light")

    /** The summary follows the name in the closed line. */
    private fun assertClosedLine(summary: String) =
        assertEquals(listOf("Current book", summary), closedLine("Current book"))

    private fun closedLine(name: String) = compose.onNodeWithText(name).assertIsDisplayed().fetchSemanticsNode()
        .config[SemanticsProperties.Text].map { it.text }

    /** Each problem follows from the one before, as the user solves them. */
    private fun captureClosed(theme: String) {
        closed = true
        show(theme)
        assertClosedLine("KOReader is not installed. Get it at koreader.rocks.")
        compose.captureScreen("current_book_closed_no_koreader_$theme")

        leaveAndComeBack { installKoreader() }
        assertClosedLine("Tap to choose your reading folders.")
        compose.captureScreen("current_book_closed_no_folders_$theme")

        chooseFolders()
        compose.waitForIdle()
        assertClosedLine("47% read · $CURRENT")
        compose.captureScreen("current_book_closed_$theme")

        leaveAndComeBack { open("Finished.epub") }
        assertClosedLine("Read · Finished")
        compose.captureScreen("current_book_closed_finished_$theme")

        val saved = readerSettings.readText()
        leaveAndComeBack { readerSettings.writeText(saved.take(1_500)) }
        assertClosedLine(UNREADABLE)
        compose.captureScreen("current_book_closed_unreadable_$theme")

        leaveAndComeBack { readerSettings.writeText(saved.replace("\"lastfile\"", "\"other\"")) }
        assertClosedLine(NO_BOOK)
        compose.captureScreen("current_book_closed_none_opened_$theme")
    }

    @Test
    fun closedDark() = captureClosed("dark")

    @Test
    fun closedLight() = captureClosed("light")

    private fun captureClosedLongTitle(theme: String) {
        installKoreader()
        chooseFolders()
        openBookInColor(LONG_TITLE)
        closed = true
        show(theme)
        assertClosedLine("47% read · $LONG_TITLE")
        compose.captureScreen("current_book_closed_long_title_$theme")
    }

    @Test
    fun closedLongTitleDark() = captureClosedLongTitle("dark")

    @Test
    fun closedLongTitleLight() = captureClosedLongTitle("light")

    /** The title stays, and comes first, because the line of the open module may be longer than the screen. */
    @Test
    fun aClosedBookSaysWhyItsProgressIsNotKnown() {
        installKoreader()
        chooseFolders()
        open("Damaged progress.epub")
        closed = true
        show()
        assertClosedLine("Damaged progress · The progress could not be read.")
        leaveAndComeBack { readerSettings.edit("Damaged progress.epub", "No progress.epub") }
        assertClosedLine("No progress")
    }

    /** Neither the first time the book is read, nor from what an earlier run saved with its cover. */
    @Test
    fun aClosedBookDecodesNoCover() {
        installKoreader()
        chooseFolders()
        openBookInColor("As Farpas")
        closed = true
        CoverDecodes.reset()
        show()
        assertClosedLine("47% read · As Farpas")
        assertEquals(0, CoverDecodes.count)

        closed = false
        compose.waitForIdle()
        assertTrue("The open book has its cover", showsColor())
        assertTrue(CoverDecodes.count > 0)
    }

    @Test
    fun aClosedBookThatWasSavedWithItsCoverDecodesNone() {
        installKoreader()
        chooseFolders()
        openBookInColor("As Farpas")
        var shown by mutableStateOf(module)
        compose.setContent {
            BreuTheme(theme = if (closed) AllClosed.theme else DefaultTheme, registry = AllClosed.registry) {
                NavigationHost(
                    layout = Layout(pages = listOf(Page("1", modules = listOf(ModuleInstance("book", module.id))))),
                    registry = ModuleRegistry(listOf(shown)),
                    pageId = null,
                    onPageChange = {},
                    onEdit = {},
                    onSetUp = {},
                    onSearch = {}
                )
            }
        }
        assertTrue(showsColor())

        // As after a restart: only the files of the cache are left.
        CoverDecodes.reset()
        closed = true
        shown = moduleWith(app)
        compose.waitForIdle()
        assertClosedLine("47% read · As Farpas")
        assertEquals(0, CoverDecodes.count)
    }

    @Test
    fun theDefaultLayoutHoldsTheModuleAndItsOneSettingHasTheBatteryNote() {
        assertTrue(DefaultLayout.pages.first { it.id == DefaultPages.READING }.modules.any { it.moduleId == module.id })
        val instance = ModuleInstance("book", module.id)
        compose.setContent {
            BreuTheme { Column { ModuleSettingsForm(PlacedModule(instance, module), {}, {}, null, onChange = {}) } }
        }
        compose.onNodeWithText("Show the cover in color").assertIsOn()
        assertLine("Can use more battery.")
    }

    private companion object {
        const val CURRENT = "Memórias de um coração à toa"
        const val OUTSIDE = "Book outside your folders. Tap to add its folder."
        const val NO_BOOK = "No current book. Open one in KOReader."
        const val UNREADABLE = "Book not readable. Tap to check folders."
        const val LONG_TITLE =
            "História da vida do capitão que atravessou sete mares à procura de uma ilha que ninguém mais viu " +
                "e do livro que escreveu na volta"
    }
}
