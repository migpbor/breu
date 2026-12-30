package dev.migpbor.breu.modules.reading

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.ModuleSettingsForm
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.nav.IndexStrip
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.core.setup.SetupScreen
import dev.migpbor.breu.core.setup.SetupState
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.KOREADER_PACKAGE
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.inKoreaderProvider
import dev.migpbor.breu.data.koreader.installKoreader
import dev.migpbor.breu.data.library.BookOrder
import dev.migpbor.breu.data.library.BookSeparation
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.MadeUpBook
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.library.TagFilter
import dev.migpbor.breu.data.library.add
import dev.migpbor.breu.data.library.edited
import dev.migpbor.breu.data.library.everything
import dev.migpbor.breu.data.library.opened
import dev.migpbor.breu.data.library.progress
import dev.migpbor.breu.data.library.write
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BuiltInSlots
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.brightParts
import dev.migpbor.breu.ui.theme.thatCanClose
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

/** The module on a real page, on top of the real sources and made-up books. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class LibraryModuleTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var phone: FakePhone
    private lateinit var folders: FoldersSource
    private lateinit var ownOrder: OwnOrderSource
    private lateinit var module: LibraryModule

    private var settings by mutableStateOf(ModuleSettings())
    private var closed by mutableStateOf(false)
    private var inPersiana by mutableStateOf(false)
    private var inReticula by mutableStateOf(false)
    private var coversInDots by mutableStateOf(true)
    private var strip by mutableStateOf(IndexStrip.None)
    private var pageId by mutableStateOf<String?>(null)
    private var setups = 0

    /** Of a module above this one, or 0 for a library that fills the page. */
    private var rowsAbove = 0

    /** Those of the drawings, and more states. */
    private val books = listOf(
        MadeUpBook("Memórias Póstumas de Brás Cubas", "Machado de Assis", progress(0.15), 0xFF1F3A5F.toInt()),
        MadeUpBook("Noite na Taverna", "Álvares de Azevedo", progress(0.62), 0xFF7A1F2B.toInt()),
        MadeUpBook("O Guarani", "José de Alencar", progress(0.3, "abandoned"), 0xFF2E5D34.toInt()),
        MadeUpBook("Helena", "Machado de Assis", progress(0.98, "complete"), 0xFFB5651D.toInt()),
        MadeUpBook("A Moreninha", "Joaquim Manuel de Macedo", null, 0xFF5B3A78.toInt()),
        MadeUpBook("Dom Casmurro", "Machado de Assis", null, 0xFF2B6777.toInt()),
        MadeUpBook("Iracema", "José de Alencar", progress(1.0), 0xFF8A7B1F.toInt()),
        MadeUpBook("O Alienista", "Machado de Assis", null, color = null),
        MadeUpBook("Senhora", "José de Alencar", "return {", 0xFF44546A.toInt()),
        MadeUpBook("Triste Fim de Policarpo Quaresma", "Lima Barreto", null, 0xFF99582A.toInt())
    )

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        phone.createKoreader()
        folders = FoldersSource(app, File(temporary.root, "folders.json"), File(STORAGE), UiTestSources.scope())
        val epubs = EpubSource(app, File(temporary.root, "cache"), UiTestSources.dispatcher)
        val koreader = KoreaderBooksSource(app, folders, epubs, UiTestSources.dispatcher)
        val library = LibrarySource(
            app,
            folders,
            koreader,
            epubs,
            File(temporary.root, "library"),
            UiTestSources.dispatcher
        )
        ownOrder = OwnOrderSource(File(temporary.root, "library_order.json"), UiTestSources.scope())
        module = LibraryModule(folders, library, ownOrder, KoreaderApp(app))
        // Without this, Robolectric starts activities that do not exist.
        shadowOf(app).checkActivities(true)
    }

    private fun addBooks(books: List<MadeUpBook> = this.books) {
        books.forEach(phone::add)
        phone.opened(*books.filter { it.progress != null }.take(4).toTypedArray())
        // Its content is not a book, so only its name is known.
        phone.write("Books/Quincas Borba.epub", "Damaged".encodeToByteArray())
    }

    private fun chooseFolders() = runBlocking {
        File(phone.root, "Books").mkdirs()
        val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
        folders.keep(chosen.koreader, FolderUse.Koreader)
        folders.keep(chosen.books.single(), FolderUse.Books)
        assertEquals(DataResult.Ok(Unit), folders.save(chosen))
    }

    private fun show(theme: String = "dark") {
        compose.setContent {
            val instance = ModuleInstance("library", module.id, settings, ModuleSize(PAGE_ROWS - rowsAbove))
            val above = if (rowsAbove == 0) null else ModuleInstance("above", Above.id, size = ModuleSize(rowsAbove))
            val layout = Layout(pages = listOf(Page("1", modules = listOfNotNull(above, instance)), Page("2")))
            val registry = remember { ModuleRegistry(listOf(if (closed) module.thatCanClose() else module, Above)) }
            val scope = rememberCoroutineScope()
            val setup = remember { SetupState(registry, scope, openScreen = { false }, change = { _, _ -> }) }
            BreuTheme(
                darkTheme = theme == "dark",
                theme = when {
                    closed -> AllClosed.theme
                    inPersiana -> Persiana
                    inReticula -> Reticula
                    else -> DefaultTheme
                },
                registry = if (closed) AllClosed.registry else BuiltInSlots,
                coversInDots = coversInDots
            ) {
                setup.moduleIn(layout)?.let { return@BreuTheme SetupScreen(it, setup, saveFailures = 0) }
                NavigationHost(
                    layout = layout,
                    registry = registry,
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onEdit = {},
                    onSetUp = { setups++ },
                    onSetupEntry = { module, entry -> setup.start(module, entry.draft) },
                    onSearch = {},
                    onSettingsChange = { _, change -> settings = change(settings) },
                    strip = strip
                )
            }
        }
        compose.waitForIdle()
    }

    private fun showLibrary(theme: String = "dark") {
        app.installKoreader()
        addBooks()
        chooseFolders()
        show(theme)
    }

    private fun leaveAndComeBack(whileAway: () -> Unit) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        whileAway()
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    private fun assertLine(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    private fun choose(filter: String) {
        compose.onAllNodesWithText(filter)[0].performClick()
        compose.waitForIdle()
    }

    private fun shown(title: String) = compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()

    /** Those that are on screen without a scroll, whatever the view. */
    private fun assertFilter(filter: String, vararg expected: String) {
        choose(filter)
        val titles = (books.map { it.title } + "Quincas Borba.epub").filter(::shown)
        assertEquals(filter, expected.toSet(), titles.toSet())
    }

    private fun captureFilters(view: String, theme: String) {
        settings = settings.with(LibraryModule.view, view)
        showLibrary(theme)
        assertLine(books[0].title)
        compose.captureScreen("library_${view}_all_$theme")
        assertFilter("Reading", books[0].title, "Noite na Taverna", "O Guarani", "Senhora")
        assertLine("30% read, on hold")
        assertLine("Progress not readable")
        compose.captureScreen("library_${view}_reading_$theme")
        assertFilter(
            "Not read",
            "A Moreninha",
            "Dom Casmurro",
            "O Alienista",
            "Triste Fim de Policarpo Quaresma",
            "Quincas Borba.epub"
        )
        compose.captureScreen("library_${view}_not_read_$theme")
        assertFilter("Read", "Helena", "Iracema")
        compose.captureScreen("library_${view}_read_$theme")
    }

    @Test
    fun coversDark() = captureFilters("covers", "dark")

    @Test
    fun coversLight() = captureFilters("covers", "light")

    private fun captureSubtitles(theme: String) {
        app.installKoreader()
        addBooks(
            listOf(
                MadeUpBook("Sapiens: uma breve história da humanidade", progress = progress(0.4)),
                MadeUpBook("Triste fim: de Policarpo Quaresma", progress = progress(0.1), color = 0xFF99582A.toInt()),
                MadeUpBook("Contos: edição completa e comentada", color = null)
            )
        )
        chooseFolders()
        show(theme)
        compose.captureScreen("library_covers_subtitles_$theme")
        // On screen there is only the title, and screen readers say all of it.
        assertLine("Sapiens: uma breve história da humanidade")
    }

    @Test
    fun subtitlesDark() = captureSubtitles("dark")

    @Test
    fun subtitlesLight() = captureSubtitles("light")

    @Test
    fun listDark() = captureFilters("list", "dark")

    @Test
    fun listLight() = captureFilters("list", "light")

    private fun captureGray(theme: String) {
        settings = settings.with(LibraryModule.coverColor, false)
        showLibrary(theme)
        compose.captureScreen("library_covers_gray_$theme")
    }

    @Test
    fun grayDark() = captureGray("dark")

    @Test
    fun grayLight() = captureGray("light")

    /** Each problem follows from the one before, as the user solves them. */
    private fun captureProblems(theme: String) {
        show(theme)
        assertLine("Library")
        assertLine("KOReader is not installed. Get it at koreader.rocks.")
        compose.captureScreen("library_no_koreader_$theme")

        leaveAndComeBack { app.installKoreader() }
        assertLine("Tap to choose your reading folders.")
        compose.captureScreen("library_no_folder_$theme")

        chooseFolders()
        assertLine("No books in your folders. Tap to change them.")
        compose.captureScreen("library_no_books_$theme")
        compose.onNodeWithText("No books in your folders. Tap to change them.").performClick()
        assertEquals("It leads to the folders", 1, setups)

        leaveAndComeBack {
            phone.add(books[4])
            phone.write("koreader/settings.reader.lua", CENTRAL.encodeToByteArray())
        }
        assertLine("No progress: set KOReader’s book metadata location to book folder.")
        compose.captureScreen("library_central_folder_$theme")
        choose("Read")
        assertLine("No books here.")
        compose.captureScreen("library_none_in_filter_$theme")

        leaveAndComeBack {
            phone.forgetPicks()
            phone.removeAccess(FakePhone.tree("primary:Books"))
        }
        assertLine(UNREADABLE)
        compose.captureScreen("library_unreadable_$theme")
        compose.onNodeWithText(UNREADABLE).performClick()
        assertEquals(2, setups)
    }

    @Test
    fun problemsDark() = captureProblems("dark")

    @Test
    fun problemsLight() = captureProblems("light")

    private fun captureClosed(theme: String) {
        closed = true
        showLibrary(theme)
        val line = assertLine("Library").fetchSemanticsNode()
        assertEquals(listOf("Library", "11 books"), line.config[SemanticsProperties.Text].map { it.text })
        assertTrue("Closed, it opens no book", phone.opened.none { it.endsWith(".epub") })
        compose.captureScreen("library_closed_$theme")
    }

    @Test
    fun closedDark() = captureClosed("dark")

    private fun capturePersiana(theme: String) {
        inPersiana = true
        showLibrary(theme)
        compose.captureScreen("persiana_library_covers_$theme")
        compose.onNodeWithContentDescription("Show as a list").performClick()
        compose.waitForIdle()
        // The book in focus is the only one with its author.
        assertTrue(shown("Machado de Assis"))
        assertFalse(shown("Álvares de Azevedo"))
        compose.captureScreen("persiana_library_list_$theme")
        compose.onNode(hasScrollToIndexAction()).performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, 60.dp.toPx()), endVelocity = 0f)
        }
        compose.waitForIdle()
        compose.captureScreen("persiana_library_list_scrolled_$theme")
        choose("Read")
        compose.captureScreen("persiana_library_filter_$theme")
    }

    @Test
    fun persianaDark() = capturePersiana("dark")

    @Test
    fun persianaLight() = capturePersiana("light")

    /** Every state of a book, with the progress below the covers of those that were begun. */
    private fun captureReticula(theme: String) {
        inReticula = true
        showLibrary(theme)
        compose.captureScreen("reticula_library_covers_$theme")
        val read = compose.onNodeWithText(books[0].title).fetchSemanticsNode()
        assertTrue("Screen readers still say it", "15% read" in read.config[SemanticsProperties.Text].map { it.text })
        choose("Reading")
        compose.captureScreen("reticula_library_covers_reading_$theme")
        choose("All")
        settings = settings.with(LibraryModule.coverColor, false)
        compose.captureScreen("reticula_library_covers_gray_$theme")
        settings = settings.with(LibraryModule.coverColor, true)
        coversInDots = false
        compose.captureScreen("reticula_library_covers_not_in_dots_$theme")
        coversInDots = true
        compose.onNodeWithContentDescription("Show as a list").performClick()
        compose.captureScreen("reticula_library_list_$theme")
    }

    @Test
    fun reticulaDark() = captureReticula("dark")

    @Test
    fun reticulaLight() = captureReticula("light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun reticulaInLargeText() {
        inReticula = true
        showLibrary()
        compose.captureScreen("reticula_library_covers_large_text_pt_dark")
        compose.onNodeWithContentDescription("Ver em lista").performClick()
        compose.captureScreen("reticula_library_list_large_text_pt_dark")
    }

    /** As in the drawing, where all of them are in one row. */
    @Test
    @Config(qualifiers = "+pt-rBR")
    fun inPortugueseTheFiltersOfReticulaFitInOneRow() {
        inReticula = true
        showLibrary()
        val tops = listOf("Todos", "Lendo", "Não lidos", "Lidos").map {
            compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top
        }
        assertEquals(tops.toString(), 1, tops.distinct().size)
        compose.captureScreen("reticula_library_covers_pt_dark")
    }

    /** The letters at the left, beside the back gesture, make the page leave more room there than a list draws in. */
    private fun captureBesideLetters(theme: String) {
        inPersiana = true
        strip = IndexStrip(IndexEdge.Left, backGesture = 30.dp, reach = 24.dp, left = 54.dp)
        showLibrary(theme)
        val slat = (if (theme == "dark") Persiana.paper else Persiana.dark).background.toArgb()
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            val book = compose.onNodeWithText(books.first().title, substring = true).fetchSemanticsNode().boundsInRoot
            val image = compose.screenImage()
            for (x in listOf(0, image.width - 1)) {
                assertEquals("$view at $x", slat, image.getPixel(x, book.center.y.toInt()))
            }
            compose.captureScreen("persiana_library_${view}_beside_letters_$theme")
        }
    }

    @Test
    fun persianaBesideLettersDark() = captureBesideLetters("dark")

    @Test
    fun persianaBesideLettersLight() = captureBesideLetters("light")

    /** In Persiana, the book that was touched opens and not the one in focus. */
    @Test
    fun aTapOnAClosedSlatOpensItsBook() {
        inPersiana = true
        showLibrary()
        settings = settings.with(LibraryModule.view, "list")
        compose.waitForIdle()
        compose.onNodeWithText("Noite na Taverna, 62% read").performClick()
        assertEquals(inKoreaderProvider("Books/Noite na Taverna.epub"), shadowOf(app).nextStartedActivity.data)
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun persianaInLargeText() {
        inPersiana = true
        showLibrary()
        compose.captureScreen("persiana_library_covers_large_text_pt_dark")
        compose.onNodeWithContentDescription("Ver em lista").performClick()
        compose.waitForIdle()
        compose.captureScreen("persiana_library_list_large_text_pt_dark")
    }

    @Test
    fun closedLight() = captureClosed("light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextInPortuguese() {
        showLibrary()
        compose.captureScreen("library_covers_large_text_pt_dark")
        compose.onNodeWithContentDescription("Ver em lista").performClick()
        compose.waitForIdle()
        compose.captureScreen("library_list_large_text_pt_dark")
    }

    @Test
    fun theButtonChangesTheViewAndTheSettingKeepsIt() {
        showLibrary()
        compose.onNodeWithContentDescription("Show as a list").performClick()
        assertEquals("list", settings[LibraryModule.view])
        compose.onNodeWithContentDescription("Show as covers").performClick()
        assertEquals("covers", settings[LibraryModule.view])
    }

    @Test
    fun aTapSendsTheBookToKoreaderAndChangesNothing() {
        showLibrary()
        val before = phone.everything()
        phone.writes.clear()
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            compose.onNodeWithText("Noite na Taverna").performClick()
            val request = shadowOf(app).nextStartedActivity
            assertEquals(KOREADER_PACKAGE, request.`package`)
            assertEquals(Intent.ACTION_VIEW, request.action)
            assertEquals("application/epub+zip", request.type)
            assertEquals(inKoreaderProvider("Books/Noite na Taverna.epub"), request.data)
        }
        assertEquals(before, phone.everything())
        assertEquals(emptyList<String>(), phone.writes)
    }

    /** KOReader would open its last book instead. The others stay. */
    @Test
    fun aBookThatIsGoneLeavesALineAboveTheOthers() {
        showLibrary()
        assertTrue(File(phone.root, books[1].path).delete())
        compose.onNodeWithText("Noite na Taverna").performClick()
        assertLine("Helena")
        assertNull(shadowOf(app).nextStartedActivity)
        compose.onNodeWithText("The book could not be opened. Tap to check folders.").assertIsDisplayed().performClick()
        assertEquals("It leads to the folders", 1, setups)
    }

    @Test
    fun aLongPressAndASwipeOnABookBelongToThePage() {
        showLibrary()
        compose.onNodeWithText("Noite na Taverna").performTouchInput { longClick() }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun aSwipeOnTheBooksChangesThePage() {
        showLibrary()
        compose.onNodeWithText("Noite na Taverna").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("2", pageId)
    }

    @Test
    fun aLongLibraryScrollsByItself() {
        app.installKoreader()
        val many = List(60) { MadeUpBook("Livro ${it + 100}", color = null) }
        addBooks(many)
        chooseFolders()
        show()
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            compose.onNodeWithText("Livro 159").assertDoesNotExist()
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(60)
            assertLine("Livro 159")
            // The title and the filters stay.
            assertLine("Library")
            assertLine("All")
        }
    }

    /** Every second book is being read, so that the list has two headings. */
    private fun captureFocus(theme: String) {
        app.installKoreader()
        val colors = books.mapNotNull { it.color }
        addBooks(
            List(40) {
                val progress = if (it % 2 == 0) progress(0.1 + it / 50.0) else null
                MadeUpBook("Livro ${it + 100}", "Autor", progress, colors[it % colors.size])
            }
        )
        chooseFolders()
        show(theme)
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            val list = compose.onNode(hasScrollToIndexAction())
            val places = listOf("top" to 0, "middle" to 16, "end" to 40).map { (name, item) ->
                list.performScrollToIndex(item)
                compose.captureScreen("library_${view}_focus_${name}_$theme")
                if (theme == "dark") compose.screenImage().brightParts(density = 2).single().first else 0
            }
            if (theme == "dark") assertEquals("$view: $places", places.distinct().sorted(), places)
        }
    }

    @Test
    fun focusDark() = captureFocus("dark")

    @Test
    fun focusLight() = captureFocus("light")

    /** Those of docs/design/use/library-tags, in English, and one that is in two sections. */
    private val tagged = listOf(
        MadeUpBook("Dom Casmurro", "Machado de Assis", progress(0.62), 0xFF1F5A52.toInt(), tags = listOf("Clássicos")),
        MadeUpBook(
            "Iracema",
            "José de Alencar",
            progress(0.7),
            0xFF4B5A24.toInt(),
            tags = listOf("Romance indianista, clássicos")
        ),
        MadeUpBook("O Cortiço", "Aluísio Azevedo", progress(0.18), 0xFF7A3A1E.toInt()),
        MadeUpBook("Helena", color = null, tags = listOf("Clássicos")),
        MadeUpBook("Quincas Borba", color = 0xFF4A3D7A.toInt(), tags = listOf("Clássicos")),
        MadeUpBook("O Guarani", "José de Alencar", color = 0xFF7A2418.toInt(), tags = listOf("Romance indianista")),
        MadeUpBook("Lucíola", "José de Alencar", color = 0xFF7A5A1E.toInt()),
        MadeUpBook("Senhora", "José de Alencar", color = 0xFF24427A.toInt())
    )

    private fun showTagged(theme: String, books: List<MadeUpBook> = tagged) {
        app.installKoreader()
        books.forEach(phone::add)
        phone.opened(*books.filter { it.progress != null }.toTypedArray())
        chooseFolders()
        show(theme)
    }

    /** The button, whatever it says about a filter. */
    private fun organizeButton() = compose.onNodeWithContentDescription("Organize")

    private fun filterSaid() =
        organizeButton().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun option(name: String, group: String) = compose.onNodeWithContentDescription("$name, $group")

    private fun openPanel() {
        organizeButton().performClick()
        compose.waitForIdle()
        assertLine("Show only")
    }

    /** The panel has a window of its own, which gets the keys and the taps outside it. */
    private fun inPanelWindow(action: (View) -> Unit) {
        val panel = (compose.onNode(isPopup()).fetchSemanticsNode().root as ViewRootForTest).view.rootView
        compose.runOnUiThread { action(panel) }
        compose.waitForIdle()
    }

    private fun pressBack() = inPanelWindow { panel ->
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            panel.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_BACK))
        }
    }

    private fun tapAbovePanel() = inPanelWindow { panel ->
        val now = SystemClock.uptimeMillis()
        panel.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, -20f, 0))
    }

    /** On the screen, as the places in the page. */
    private fun panelTop(): Int {
        val panel = compose.onNode(isPopup()).fetchSemanticsNode().root as ViewRootForTest
        return IntArray(2).also(panel.view::getLocationOnScreen)[1]
    }

    private fun isPanelOpen() = shown("Show only")

    private fun organize(change: (Organization) -> Organization) {
        settings = change(Organization.of(settings)).saveIn(settings)
        compose.waitForIdle()
    }

    /** In covers and in a list, on the top and at the end, with what each theme does with the item in focus. */
    private fun captureTags(name: String, theme: String) {
        showTagged(theme)
        organize { it.copy(separation = BookSeparation.Tag) }
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            compose.onNodeWithText("Clássicos").assertIsDisplayed()
            compose.onNodeWithText("4 books").assertIsDisplayed()
            compose.captureScreen("${name}_tags_${view}_$theme")
            // Eight books, one of them twice, below three names.
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(11)
            compose.waitForIdle()
            compose.onNodeWithText("No tag").assertIsDisplayed()
            compose.captureScreen("${name}_tags_${view}_end_$theme")
        }
    }

    @Test
    fun tagsDark() = captureTags("library", "dark")

    @Test
    fun tagsLight() = captureTags("library", "light")

    @Test
    fun tagsInReticulaDark() {
        inReticula = true
        captureTags("reticula_library", "dark")
    }

    @Test
    fun tagsInReticulaLight() {
        inReticula = true
        captureTags("reticula_library", "light")
    }

    @Test
    fun tagsInPersianaDark() {
        inPersiana = true
        captureTags("persiana_library", "dark")
    }

    @Test
    fun tagsInPersianaLight() {
        inPersiana = true
        captureTags("persiana_library", "light")
    }

    /** The panel says what to do, and the page shows the books as if nothing separated them. */
    private fun captureNoTags(name: String, theme: String) {
        organize { it.copy(separation = BookSeparation.Tag) }
        showTagged(theme, tagged.map { MadeUpBook(it.title, it.author, it.progress, it.color) })
        assertFalse(shown(NO_TAGS))
        openPanel()
        assertLine(NO_TAGS)
        assertLine("Dom Casmurro")
        option("Everything", "Show only").assertIsSelected()
        option("No tag", "Show only").assertDoesNotExist()
        compose.captureScreen("${name}_no_tags_$theme")
    }

    @Test
    fun noTagsDark() = captureNoTags("library", "dark")

    @Test
    fun noTagsLight() = captureNoTags("library", "light")

    @Test
    fun noTagsInReticula() {
        inReticula = true
        captureNoTags("reticula_library", "dark")
    }

    @Test
    fun noTagsInPersiana() {
        inPersiana = true
        captureNoTags("persiana_library", "dark")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun tagsInLargeText() {
        organize { it.copy(separation = BookSeparation.Tag) }
        showTagged("dark")
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            compose.captureScreen("library_tags_${view}_large_text_pt_dark")
        }
    }

    /** With the panel, what it chose, and the button that says it. The tags are the ones of the drawing. */
    private fun captureOrganize(name: String, theme: String) {
        showTagged(theme)
        openPanel()
        compose.captureScreen("${name}_organize_$theme")
        option("Tag", "Separate by").performClick()
        option("Title", "Order").performClick()
        option("Clássicos", "Show only").performClick()
        compose.waitForIdle()
        assertTrue("A choice leaves it open", isPanelOpen())
        compose.captureScreen("${name}_organize_chosen_$theme")
        pressBack()
        assertFalse(isPanelOpen())
        assertEquals("Showing only Clássicos", filterSaid())
        assertFalse("Only the section of the filter", shown("Romance indianista"))
        assertFalse(shown("O Guarani"))
        compose.captureScreen("${name}_filtered_$theme")
    }

    @Test
    fun organizeDark() = captureOrganize("library", "dark")

    @Test
    fun organizeLight() = captureOrganize("library", "light")

    @Test
    fun organizeInReticulaDark() {
        inReticula = true
        captureOrganize("reticula_library", "dark")
    }

    @Test
    fun organizeInReticulaLight() {
        inReticula = true
        captureOrganize("reticula_library", "light")
    }

    @Test
    fun organizeInPersianaDark() {
        inPersiana = true
        captureOrganize("persiana_library", "dark")
    }

    @Test
    fun organizeInPersianaLight() {
        inPersiana = true
        captureOrganize("persiana_library", "light")
    }

    private fun captureOrganizeInLargeText(name: String, theme: String) {
        showTagged(theme)
        compose.onNodeWithContentDescription("Organizar").performClick()
        compose.waitForIdle()
        compose.captureScreen("${name}_organize_large_text_pt_$theme")
        val option = compose.onNodeWithContentDescription("Romance indianista, Mostrar só")
        option.performScrollTo().performClick()
        compose.waitForIdle()
        pressBack()
        compose.captureScreen("${name}_filtered_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextDark() = captureOrganizeInLargeText("library", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextLight() = captureOrganizeInLargeText("library", "light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextInReticulaDark() {
        inReticula = true
        captureOrganizeInLargeText("reticula_library", "dark")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextInReticulaLight() {
        inReticula = true
        captureOrganizeInLargeText("reticula_library", "light")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextInPersianaDark() {
        inPersiana = true
        captureOrganizeInLargeText("persiana_library", "dark")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun organizeInLargeTextInPersianaLight() {
        inPersiana = true
        captureOrganizeInLargeText("persiana_library", "light")
    }

    /** More than fit, and one that is wider than the screen. */
    private val manyTags = List(40) {
        MadeUpBook("Livro ${it + 100}", color = null, tags = listOf("Assunto ${it + 100}"))
    } + MadeUpBook("Longo", color = null, tags = listOf(LONG_TAG))

    @Test
    fun manyTagsScrollInsideThePanelBelowTheTitle() {
        showTagged("dark", manyTags)
        fun viewButton() = compose.onNodeWithContentDescription("Show as a list").fetchSemanticsNode().boundsInRoot
        val view = viewButton()
        openPanel()
        val title = compose.onNodeWithText("Library").fetchSemanticsNode().boundsInWindow
        val top = panelTop()
        assertTrue("$top is above the end of $title", top >= title.bottom)
        compose.captureScreen("library_organize_many_tags_dark")
        option("No tag", "Show only").performScrollTo().assertIsDisplayed()
        option(LONG_TAG, "Show only").performScrollTo().performClick()
        compose.waitForIdle()
        compose.captureScreen("library_organize_many_tags_end_dark")
        pressBack()
        compose.captureScreen("library_filtered_long_tag_dark")
        // The name takes only the room between the title and the other button.
        assertEquals(view, viewButton())
        assertTrue(shown("Library"))
    }

    /** Below other modules, where there is less room under the title than the panel would take. */
    @Test
    fun aLowLibraryKeepsItsTitleToo() {
        rowsAbove = 12
        showTagged("dark", manyTags)
        openPanel()
        val title = compose.onNodeWithText("Library").fetchSemanticsNode().boundsInWindow
        val top = panelTop()
        assertTrue("It is in the lower part", title.top > 200)
        assertTrue("$top is above the end of $title", top >= title.bottom)
    }

    @Test
    fun aTapOutsideBackAndHomeCloseThePanel() {
        showTagged("dark")
        openPanel()
        tapAbovePanel()
        assertFalse("A tap outside", isPanelOpen())
        assertNull("and the book below it stays closed", shadowOf(app).nextStartedActivity)
        openPanel()
        pressBack()
        assertFalse("Back", isPanelOpen())
        openPanel()
        // Home pauses Breu before it brings it back.
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertFalse("Home", isPanelOpen())
    }

    @Test
    fun theButtonAndEveryOptionAreLargeEnoughAndSayWhatTheyAre() {
        showTagged("dark")
        for (theme in listOf<() -> Unit>({}, { inReticula = true }, {
            inReticula = false
            inPersiana = true
        })) {
            theme()
            compose.waitForIdle()
            organizeButton().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            openPanel()
            val groups = mapOf(
                "Order" to listOf("Recent", "Title", "Author", "My order"),
                "Separate by" to listOf("Nothing", "Tag", "Author"),
                "Show only" to listOf("Everything", "Clássicos", "Romance indianista", "No tag")
            )
            for ((group, names) in groups) {
                compose.onNode(hasText(group) and isHeading()).assertIsDisplayed()
                names.forEachIndexed { index, name ->
                    val option = option(name, group)
                    option.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                    val said = option.fetchSemanticsNode().config
                    assertEquals("$name, $group", index == 0, said[SemanticsProperties.Selected])
                    assertEquals("$name, $group", Role.RadioButton, said[SemanticsProperties.Role])
                }
            }
            pressBack()
        }
    }

    /** The line of the checkbox was as tall as a filter, and between the filters and the books. */
    @Test
    fun theBooksBeginRightBelowTheFilters() {
        showTagged("dark")
        compose.onNodeWithText("Separate by tags").assertDoesNotExist()
        val filters = compose.onNodeWithText("All").fetchSemanticsNode().boundsInRoot
        val books = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot
        assertEquals(8.dp.value * 2, books.top - filters.bottom, 1f)
    }

    private fun titlesInOrder(vararg titles: String) = titles.map {
        val bounds = compose.onAllNodesWithText(it)[0].fetchSemanticsNode().boundsInRoot
        it to bounds
    }.sortedWith(compareBy({ it.second.top }, { it.second.left })).map { it.first }

    /** The same choices also with the filters by reading state, which had no tags before. */
    @Test
    fun theChoicesCountInEveryFilterByState() {
        showTagged("dark")
        organize { it.copy(separation = BookSeparation.Tag) }
        assertEquals("In two sections", 2, compose.onAllNodesWithText("Iracema").fetchSemanticsNodes().size)
        choose("Reading")
        assertTrue(shown("Clássicos"))
        assertEquals(2, compose.onAllNodesWithText("Iracema").fetchSemanticsNodes().size)
        assertFalse(shown("Helena"))
        organize { it.copy(filter = TagFilter.Untagged) }
        assertTrue(shown("O Cortiço"))
        assertFalse(shown("Iracema") || shown("Senhora"))
        choose("Read")
        assertLine("No books here.")
        assertEquals("The button still says why", "Showing only No tag", filterSaid())
    }

    @Test
    fun theListKeepsItsHeadingsByStateWithTheOrderBelowEach() {
        settings = settings.with(LibraryModule.view, "list")
        showTagged("dark")
        assertEquals(
            listOf("Dom Casmurro", "Iracema", "O Cortiço"),
            titlesInOrder("O Cortiço", "Iracema", "Dom Casmurro")
        )
        organize { it.copy(order = BookOrder.Author) }
        // Its heading is below the filter with the same name.
        assertEquals(2, compose.onAllNodesWithText("Reading").fetchSemanticsNodes().size)
        assertEquals(2, compose.onAllNodesWithText("Not read").fetchSemanticsNodes().size)
        assertEquals(
            listOf("O Cortiço", "Iracema", "Dom Casmurro", "Lucíola"),
            titlesInOrder("Lucíola", "O Cortiço", "Iracema", "Dom Casmurro")
        )
        compose.captureScreen("library_list_by_author_order_dark")
    }

    @Test
    fun authorsAreSectionsToo() {
        showTagged("dark", tagged + MadeUpBook("Anônimo", author = "", color = null))
        openPanel()
        option("Author", "Separate by").performClick()
        pressBack()
        assertLine("Aluísio Azevedo")
        assertLine("José de Alencar")
        compose.captureScreen("library_authors_covers_dark")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(12)
        assertLine("No author")
    }

    /** What the panel changed is what a new start of Breu reads from the layout. */
    @Test
    fun theThreeChoicesAreSavedWithTheLayout() {
        showTagged("dark")
        openPanel()
        option("Author", "Order").performClick()
        option("Tag", "Separate by").performClick()
        option("Clássicos", "Show only").performClick()
        compose.waitForIdle()
        val expected = Organization(BookOrder.Author, BookSeparation.Tag, TagFilter.Tagged("Clássicos"))
        assertEquals(expected, Organization.of(afterRestart(settings)))
        option("No tag", "Show only").performClick()
        compose.waitForIdle()
        assertEquals(TagFilter.Untagged, Organization.of(afterRestart(settings)).filter)
        option("Everything", "Show only").performClick()
        compose.waitForIdle()
        assertEquals(TagFilter.Everything, Organization.of(afterRestart(settings)).filter)
    }

    private fun afterRestart(settings: ModuleSettings): ModuleSettings {
        val instance = ModuleInstance("library", module.id, settings)
        val saved = Layout(pages = listOf(Page("1", modules = listOf(instance)))).toJson()
        return Layout.fromJson(saved).migrated().instances.single().settings
    }

    @Test
    fun aValueThatBreuDoesNotKnowIsTheDefault() = listOf("\"by_hand\"", "5", "null", "{}").forEach { value ->
        val saved = """{"pages":[{"id":"1","modules":[{"id":"l","moduleId":"library","settings":
            {"order":$value,"separate_by":$value,"show_only":$value}}]}]}"""
        assertEquals(
            value,
            Organization(BookOrder.Recent, BookSeparation.Nothing, TagFilter.Everything),
            Organization.of(Layout.fromJson(saved).instances.single().settings)
        )
    }

    /** It stays saved, so it counts again when a book gets the tag back. */
    @Test
    fun aFilterWhoseTagIsGoneShowsEveryBook() {
        organize { it.copy(filter = TagFilter.Tagged("Poesia")) }
        showTagged("dark")
        assertTrue(shown("Dom Casmurro"))
        assertNull(filterSaid())
        openPanel()
        option("Everything", "Show only").assertIsSelected()
        option("Title", "Order").performClick()
        compose.waitForIdle()
        assertEquals(TagFilter.Tagged("Poesia"), Organization.of(settings).filter)
        pressBack()
        leaveAndComeBack { phone.write(tagged[0].editedPath, edited("Poesia").encodeToByteArray()) }
        assertTrue(shown("Dom Casmurro"))
        assertFalse(shown("Iracema"))
        assertEquals("Showing only Poesia", filterSaid())
    }

    /** A tag with one more row, so that the names are at other places than whole rows of a plain grid. */
    @Test
    fun theFocusGoesDownTheTagsInOrder() {
        organize { it.copy(separation = BookSeparation.Tag) }
        showTagged("dark", List(40) { MadeUpBook("Livro ${it + 100}", color = null, tags = listOf("Tag ${it / 5}")) })
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            val list = compose.onNode(hasScrollToIndexAction())
            val places = listOf(0, 20, 47).map { item ->
                list.performScrollToIndex(item)
                val marked = compose.screenImage().brightParts(density = 2).single().first
                // Beside a book, and never beside the name of a tag.
                val book = mapOf(0 to "Livro 100", 47 to "Livro 139")[item]
                if (book != null) {
                    val top = compose.onNodeWithText(book).fetchSemanticsNode().boundsInRoot.top
                    assertEquals("$view: $book", top, marked.toFloat(), 4f)
                }
                marked
            }
            assertEquals("$view: $places", places.distinct().sorted(), places)
        }
    }

    private fun openOrder() {
        openPanel()
        option("My order", "Order").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Change order").performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(isPanelOpen())
    }

    private fun closeOrder() {
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertTrue(shown("Library"))
    }

    private fun handle(title: String) = compose.onNodeWithTag("handle $title", useUnmergedTree = true)

    private fun place(title: String) =
        compose.onNodeWithText(title).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun act(title: String, label: String) {
        val actions = compose.onNodeWithText(title).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == label }.action() }
        compose.waitForIdle()
    }

    private fun actions(title: String) =
        compose.onNodeWithText(title).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }

    /** At rest, with a book held, and after the drop. */
    private fun captureOwnOrder(name: String, theme: String) {
        showTagged(theme)
        openPanel()
        option("My order", "Order").performClick()
        compose.waitForIdle()
        compose.captureScreen("${name}_organize_own_order_$theme")
        pressBack()
        openOrder()
        compose.captureScreen("${name}_change_order_$theme")
        handle("Iracema").performTouchInput {
            down(center)
            moveBy(Offset(0f, 150.dp.toPx()))
        }
        compose.captureScreen("${name}_change_order_dragging_$theme")
        handle("Iracema").performTouchInput { up() }
        compose.captureScreen("${name}_change_order_dropped_$theme")
    }

    @Test
    fun ownOrderDark() = captureOwnOrder("library", "dark")

    @Test
    fun ownOrderLight() = captureOwnOrder("library", "light")

    @Test
    fun ownOrderInReticulaDark() {
        inReticula = true
        captureOwnOrder("reticula_library", "dark")
    }

    @Test
    fun ownOrderInReticulaLight() {
        inReticula = true
        captureOwnOrder("reticula_library", "light")
    }

    @Test
    fun ownOrderInPersianaDark() {
        inPersiana = true
        captureOwnOrder("persiana_library", "dark")
    }

    @Test
    fun ownOrderInPersianaLight() {
        inPersiana = true
        captureOwnOrder("persiana_library", "light")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun ownOrderInLargeText() {
        showTagged("dark")
        compose.onNodeWithContentDescription("Organizar").performClick()
        compose.onNodeWithContentDescription("Minha ordem, Ordem").performScrollTo().performClick()
        compose.onNodeWithText("Mudar a ordem").performScrollTo().performClick()
        compose.waitForIdle()
        compose.captureScreen("library_change_order_large_text_pt_dark")
    }

    /** Whatever was chosen before, from the panel and from the settings of the module. */
    @Test
    fun theOwnOrderStartsWithTheOneOnScreenAndAnotherOneDoesNotEraseIt() {
        settings = settings.with(Organization.bookOrder, "author")
        showTagged("dark")
        val byAuthor = titlesInOrder("Lucíola", "O Cortiço", "Iracema", "Dom Casmurro")
        settings = settings.with(Organization.bookOrder, "own")
        compose.waitForIdle()
        assertEquals(byAuthor, titlesInOrder(*byAuthor.toTypedArray()))
        openOrder()
        act(byAuthor[2], "Move to the top")
        closeOrder()
        val own = listOf(byAuthor[2], byAuthor[0], byAuthor[1], byAuthor[3])
        assertEquals(own, titlesInOrder(*byAuthor.toTypedArray()))
        organize { it.copy(order = BookOrder.Title) }
        assertEquals(byAuthor.sorted(), titlesInOrder(*byAuthor.toTypedArray()))
        organize { it.copy(order = BookOrder.Own) }
        assertEquals(own, titlesInOrder(*byAuthor.toTypedArray()))
    }

    @Test
    fun changingTheOrderShowsEveryBookWhateverTheLibraryLeavesOut() {
        organize { it.copy(filter = TagFilter.Tagged("Clássicos"), separation = BookSeparation.Tag) }
        showTagged("dark")
        assertFalse(shown("O Guarani"))
        openOrder()
        tagged.forEach { compose.onNodeWithText(it.title).assertExists() }
        assertFalse("No sections", shown("Clássicos"))
    }

    /** In the middle, at both ends and past what is on screen. */
    @Test
    fun aScreenReaderMovesABookWithoutDragging() {
        showTagged("dark", manyTags)
        openOrder()
        assertEquals("1 of 41", place("Livro 100"))
        assertEquals(listOf("Move down", "Move to the end"), actions("Livro 100"))
        act("Livro 100", "Move down")
        assertEquals("2 of 41", place("Livro 100"))
        assertEquals("1 of 41", place("Livro 101"))
        assertEquals(listOf("Move up", "Move to the top", "Move down", "Move to the end"), actions("Livro 100"))
        act("Livro 100", "Move to the end")
        compose.onNodeWithText("Livro 100").assertIsDisplayed()
        assertEquals("41 of 41", place("Livro 100"))
        assertEquals(listOf("Move up", "Move to the top"), actions("Livro 100"))
        act("Livro 100", "Move up")
        assertEquals("40 of 41", place("Livro 100"))
        act("Livro 100", "Move to the top")
        compose.onNodeWithText("Livro 100").assertIsDisplayed()
        assertEquals("1 of 41", place("Livro 100"))
    }

    /** The finger goes to the edge once and stays there, while the list scrolls below it. */
    @Test
    fun oneDragTakesTheFirstBookToTheEndAndBack() {
        showTagged("dark", List(60) { MadeUpBook("Livro ${it + 100}", color = null) })
        openOrder()
        val list = compose.onNode(hasScrollToIndexAction()).fetchSemanticsNode().boundsInRoot
        fun dragTo(y: Float) {
            // On the screen, because the row goes away from under the finger.
            val from = handle("Livro 100").fetchSemanticsNode().boundsInRoot.center
            compose.onRoot().performTouchInput {
                down(from)
                moveTo(Offset(from.x, (from.y + y) / 2))
                moveTo(Offset(from.x, y))
            }
            compose.waitForIdle()
            compose.onRoot().performTouchInput { up() }
            compose.waitForIdle()
        }
        dragTo(list.bottom - 2)
        assertEquals("60 of 60", place("Livro 100"))
        assertEquals("59 of 60", place("Livro 159"))
        dragTo(list.top + 2)
        assertEquals("1 of 60", place("Livro 100"))
        assertEquals("2 of 60", place("Livro 101"))
        dragTo(list.bottom - 2)
        closeOrder()
        assertTrue(shown("Livro 101"))
        assertFalse(shown("Livro 100"))
    }

    @Test
    fun aMoveThatCannotBeSavedBringsTheSavedOrderBack() {
        showTagged("dark")
        openOrder()
        val first = tagged.map { it.title }.single { place(it).startsWith("1 ") }
        val blocked = File(temporary.root, "library_order.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocked.writeText("")
        act(first, "Move to the end")
        assertLine("The change could not be saved. Try again.")
        assertEquals("1 of ${tagged.size}", place(first))
        compose.captureScreen("library_change_order_not_saved_dark")
        assertTrue(blocked.parentFile!!.deleteRecursively())
        act(first, "Move to the end")
        assertEquals("${tagged.size} of ${tagged.size}", place(first))
        assertFalse(shown("The change could not be saved. Try again."))
    }

    @Test
    fun aDamagedOrderShowsTheRecentOne() {
        File(temporary.root, "library_order.json").writeText("{")
        showTagged("dark")
        val titles = tagged.map { it.title }.filter(::shown).toTypedArray()
        val recent = titlesInOrder(*titles)
        organize { it.copy(order = BookOrder.Title) }
        assertNotEquals(recent, titlesInOrder(*titles))
        organize { it.copy(order = BookOrder.Own) }
        assertEquals(recent, titlesInOrder(*titles))
        assertEquals("{", File(temporary.root, "library_order.json").readText())
    }

    @Test
    fun theDefaultLayoutHasItOnThePageBeforeTheStartPage() {
        val page = DefaultLayout.pages.first()
        assertEquals(DefaultPages.LIBRARY, page.id)
        assertEquals(listOf(module.id), page.modules.map { it.moduleId })
        assertEquals(1, DefaultLayout.startIndex)
        val instance = ModuleInstance("library", module.id)
        compose.setContent {
            BreuTheme { Column { ModuleSettingsForm(PlacedModule(instance, module), {}, {}, null, onChange = {}) } }
        }
        compose.onNodeWithText("Covers").assertIsSelected()
        compose.onNodeWithText("Show the covers in color").assertIsOn()
        compose.onAllNodesWithText("Can use more battery.").assertCountEquals(2)
    }

    /** What is above a library that does not fill its page. */
    private object Above : BreuModule {
        override val id = "above"
        override val name = R.string.clock
        override val description = R.string.clock
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(3))
        override val permissions = emptySet<String>()

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Text("Above", modifier, style = BreuTheme.typography.body)

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly
    }

    private companion object {
        const val UNREADABLE = "Books not readable. Tap to check folders."
        const val NO_TAGS =
            "No book has a tag. In calibre, save them inside the books with “Embed metadata”."
        const val LONG_TAG = "Uma tag muito mais longa do que qualquer linha da tela de um telefone consegue mostrar"
        const val CENTRAL = """return { ["document_metadata_folder"] = "dir" }"""
    }
}
