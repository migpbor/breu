package dev.migpbor.breu.modules.reading

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.ModuleSettingsForm
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.nav.IndexStrip
import dev.migpbor.breu.core.nav.NavigationHost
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
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.MadeUpBook
import dev.migpbor.breu.data.library.add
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
    private lateinit var module: LibraryModule

    private var settings by mutableStateOf(ModuleSettings())
    private var closed by mutableStateOf(false)
    private var inPersiana by mutableStateOf(false)
    private var inReticula by mutableStateOf(false)
    private var coversInDots by mutableStateOf(true)
    private var strip by mutableStateOf(IndexStrip.None)
    private var pageId by mutableStateOf<String?>(null)
    private var setups = 0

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
        module = LibraryModule(folders, library, KoreaderApp(app))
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
            val instance = ModuleInstance("library", module.id, settings, ModuleSize(PAGE_ROWS))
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
                NavigationHost(
                    layout = Layout(pages = listOf(Page("1", modules = listOf(instance)), Page("2"))),
                    registry = ModuleRegistry(listOf(if (closed) module.thatCanClose() else module)),
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onEdit = {},
                    onSetUp = { setups++ },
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

    private fun checkbox() = compose.onNodeWithText("Separate by tags")

    /** In covers and in a list, on the top and at the end, with what each theme does with the item in focus. */
    private fun captureTags(name: String, theme: String) {
        showTagged(theme)
        checkbox().assertIsOff().performClick()
        assertTrue("It is saved", settings[LibraryModule.byTags])
        checkbox().assertIsOn()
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

    /** The books stay below the line that says what to do. */
    private fun captureNoTags(name: String, theme: String) {
        showTagged(theme, tagged.map { MadeUpBook(it.title, it.author, it.progress, it.color) })
        checkbox().performClick()
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            assertLine(NO_TAGS)
            assertLine("Dom Casmurro")
            compose.captureScreen("${name}_no_tags_${view}_$theme")
        }
        choose("Read")
        compose.onNodeWithText(NO_TAGS).assertDoesNotExist()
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
        settings = settings.with(LibraryModule.byTags, true)
        showTagged("dark")
        for (view in listOf("covers", "list")) {
            settings = settings.with(LibraryModule.view, view)
            compose.waitForIdle()
            compose.captureScreen("library_tags_${view}_large_text_pt_dark")
        }
    }

    @Test
    fun theOtherFiltersHaveNoTags() {
        settings = settings.with(LibraryModule.byTags, true)
        showTagged("dark")
        assertEquals("In two sections", 2, compose.onAllNodesWithText("Iracema").fetchSemanticsNodes().size)
        choose("Reading")
        checkbox().assertDoesNotExist()
        assertFalse(shown("Clássicos"))
        assertEquals(1, compose.onAllNodesWithText("Iracema").fetchSemanticsNodes().size)
        choose("All")
        checkbox().assertIsOn()
        assertTrue(shown("Clássicos"))
    }

    /** A tag with one more row, so that the names are at other places than whole rows of a plain grid. */
    @Test
    fun theFocusGoesDownTheTagsInOrder() {
        settings = settings.with(LibraryModule.byTags, true)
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

    private companion object {
        const val UNREADABLE = "Books not readable. Tap to check folders."
        const val NO_TAGS =
            "No book has a tag. In calibre, save them inside the books with “Embed metadata”."
        const val CENTRAL = """return { ["document_metadata_folder"] = "dir" }"""
    }
}
