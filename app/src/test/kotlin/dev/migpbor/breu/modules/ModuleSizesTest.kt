package dev.migpbor.breu.modules

import android.Manifest
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.DefaultPages
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.core.nav.OpenModules
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.books.epub
import dev.migpbor.breu.data.books.epubResource
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.calendar.FakeCalendars
import dev.migpbor.breu.data.calendar.allDay
import dev.migpbor.breu.data.calendar.timed
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.KOREADER_ACTIVITY
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.installKoreader
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.data.tips.Gesture
import dev.migpbor.breu.data.tips.GestureTipsSource
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.FavoritesModule
import dev.migpbor.breu.modules.calendar.CalendarModule
import dev.migpbor.breu.modules.calendar.waitForCalendar
import dev.migpbor.breu.modules.clock.ClockModule
import dev.migpbor.breu.modules.reading.CurrentBookModule
import dev.migpbor.breu.modules.reading.LibraryModule
import dev.migpbor.breu.modules.reading.RecentBooksModule
import dev.migpbor.breu.modules.reading.RecordedProgress
import dev.migpbor.breu.modules.tasks.TasksModule
import dev.migpbor.breu.modules.tips.GestureTipsModule
import dev.migpbor.breu.modules.widget.FakeWidgetHost
import dev.migpbor.breu.modules.widget.WidgetModule
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.LinedReticula
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.TextSize
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.dottedDividerTops
import dev.migpbor.breu.ui.theme.dottedDividers
import dev.migpbor.breu.ui.theme.orDefault
import dev.migpbor.breu.ui.theme.toTypography
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** How the modules use the space of each size, on a real page and on top of the real sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w360dp-h780dp-xhdpi", shadows = [FakeWidgetHost::class])
class ModuleSizesTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var phone: FakePhone
    private lateinit var registry: ModuleRegistry
    private lateinit var favorites: FavoritesSource
    private lateinit var tasks: TasksSource

    /** Without folders and without favorites. */
    private lateinit var newInstall: ModuleRegistry
    private lateinit var tips: GestureTipsSource
    private var setups = mutableListOf<String>()
    private var time = LocalDateTime.of(2026, 9, 30, 21, 41)
    private var modules by mutableStateOf(emptyList<ModuleInstance>())
    private var closed by mutableStateOf(false)
    private val inside = RecordedProgress()
    private var drawsProgressInside by mutableStateOf(false)
    private var inReticula by mutableStateOf(false)
    private var coversInDots by mutableStateOf(true)
    private var customTheme by mutableStateOf<Theme?>(null)
    private var inLinedReticula by mutableStateOf(false)
    private var inPersiana by mutableStateOf(false)

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        val fixtures = File(checkNotNull(javaClass.getResource("/koreader")).toURI())
        fixtures.resolve("Books").copyRecursively(phone.root.resolve("Books"))
        fixtures.resolve("settings.reader.lua").copyTo(phone.root.resolve("koreader/settings.reader.lua"))
        app.installKoreader()
        addBooks()
        tips = GestureTipsSource(File(temporary.root, "tips.json"), UiTestSources.scope())
        val folders = foldersIn("folders.json")
        val apps = AppsSource(app, UiTestSources.scope())
        val icons = AppIconSource(app, UiTestSources.dispatcher)
        favorites = FavoritesSource(apps, File(temporary.root, "favorites.json"), UiTestSources.scope())
        val books = KoreaderBooksSource(
            app,
            folders,
            EpubSource(app, File(temporary.root, "cache"), UiTestSources.dispatcher),
            UiTestSources.dispatcher
        )
        val koreader = KoreaderApp(app)
        val clock = ClockSource(app) { time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        tasks = TasksSource(app, File(temporary.root, "tasks.db"), UiTestSources.scope())
        val noTasks = TasksSource(app, File(temporary.root, "no_tasks.db"), UiTestSources.scope())
        val permissions = PermissionSource(app, File(temporary.root, "permissions.json"), UiTestSources.scope())
        val reminders = ReminderPermissions(app, permissions)
        val library = LibraryModule(
            folders,
            LibrarySource(
                app,
                folders,
                books,
                EpubSource(app, File(temporary.root, "cache"), UiTestSources.dispatcher),
                File(temporary.root, "library"),
                UiTestSources.dispatcher
            ),
            OwnOrderSource(File(temporary.root, "library_order.json"), UiTestSources.scope()),
            koreader
        )
        fun registryOf(
            folders: FoldersSource,
            books: KoreaderBooksSource,
            favorites: FavoritesSource,
            tasks: TasksSource
        ) = ModuleRegistry(
            listOf(
                ClockModule(clock),
                CalendarModule(CalendarSource(app, UiTestSources.dispatcher), tasks, clock, permissions),
                TasksModule(tasks, clock, reminders),
                CurrentBookModule(folders, books, koreader),
                RecentBooksModule(folders, books, koreader),
                FavoritesModule(apps, icons, favorites),
                AppListModule(apps, icons, favorites),
                WidgetModule(WidgetSource(app, UiTestSources.dispatcher)),
                GestureTipsModule(tips)
            )
        )
        registry = registryOf(folders, books, favorites, tasks).let { ModuleRegistry(it.modules + library) }
        val noFolders = foldersIn("no_folders.json")
        newInstall = registryOf(
            noFolders,
            KoreaderBooksSource(
                app,
                noFolders,
                EpubSource(app, File(temporary.root, "no_cache"), UiTestSources.dispatcher),
                UiTestSources.dispatcher
            ),
            FavoritesSource(apps, File(temporary.root, "no_favorites.json"), UiTestSources.scope()),
            noTasks
        )
        installedApps.forEachIndexed { index, app -> installApp(app, icon(index)) }
        runBlocking {
            installedApps.forEach { icons.icon(it) }
            val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
            folders.keep(chosen.koreader, FolderUse.Koreader)
            folders.keep(chosen.books.single(), FolderUse.Books)
            assertEquals(DataResult.Ok(Unit), folders.save(chosen))
            installedApps.forEach { favorites.pin(it).join() }
        }
    }

    private fun foldersIn(file: String) =
        FoldersSource(app, File(temporary.root, file), File(STORAGE), UiTestSources.scope())

    private val installedApps =
        listOf("Agenda", "Banco", "Câmera", "Fotos", "Mapas", "Música", "Notas", "Relógio", "Telefone")
            .map { App("com.$it", "com.$it.Main", it) }

    private fun color(index: Int, value: Float) = Color.HSVToColor(floatArrayOf(index * 40f, 0.7f, value))

    private fun icon(index: Int) = LayerDrawable(
        arrayOf(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(index, 0.8f))
            },
            ColorDrawable(Color.WHITE)
        )
    ).apply { setLayerInset(1, 32, 32, 32, 32) }

    /** The current book and six others in the history, with covers. The second recent one has a long title. */
    private fun addBooks() {
        val progress = File(phone.root, "Books/Memórias de um coração à toa.sdr/metadata.epub.lua")
        val entries = TITLES.mapIndexed { index, title ->
            write("Book $index", title, index)
            progress.copyTo(File(phone.root, "Books/Book $index.sdr/metadata.epub.lua"))
            """[${index + 1}] = { ["time"] = ${2_000_000_000 - index}, ["file"] = "$STORAGE/Books/Book $index.epub" },"""
        }
        File(phone.root, "koreader/history.lua")
            .writeText(entries.joinToString("\n", prefix = "return {\n", postfix = "\n}\n"))
        val settings = File(phone.root, "koreader/settings.reader.lua")
        settings.writeText(settings.readText().replace("/Memórias de um coração à toa.epub", "/Book 0.epub"))
    }

    private fun write(file: String, title: String, index: Int, cover: ByteArray? = cover(index)) {
        val opf = epubResource("epub3.opf").decodeToString()
            .replace("As Farpas &amp; outros textos", title)
            .encodeToByteArray()
        File(phone.root, "Books/$file.epub").writeBytes(
            if (cover == null) epub(opf) else epub(opf, "OEBPS/cover.png" to cover)
        )
    }

    private fun cover(index: Int): ByteArray {
        val cover = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888)
        Canvas(cover).apply {
            drawColor(color(index, 0.6f))
            drawCircle(240f, 270f, 130f, Paint().apply { color = 0xFFFFB300.toInt() })
            drawRect(0f, 530f, 480f, 720f, Paint().apply { color = color(index, 0.3f) })
        }
        return ByteArrayOutputStream().also { cover.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun show(theme: String = "dark", hours: Int = 12) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "$hours")
        compose.setContent {
            val pages = listOf(Page("1", modules = modules), Page("2"))
            BreuTheme(
                darkTheme = theme == "dark",
                theme = when {
                    closed -> AllClosed.theme
                    drawsProgressInside -> inside.theme
                    customTheme != null -> checkNotNull(customTheme)
                    inLinedReticula -> LinedReticula
                    inReticula -> Reticula
                    inPersiana -> Persiana
                    else -> DefaultTheme
                },
                registry = if (drawsProgressInside) inside.registry else AllClosed.registry,
                coversInDots = coversInDots
            ) {
                NavigationHost(Layout(pages = pages), registry, null, {}, {}, {}, {})
            }
        }
    }

    /** With the sizes that the user set by hand, which a page with room to spare does not change either. */
    private fun place(vararg sizes: Pair<String, ModuleSize?>) {
        modules = sizes.map { (id, size) -> ModuleInstance(id, id, size = size, heightChosen = size != null) }
        compose.waitForIdle()
    }

    private fun captureSizes(id: String, large: ModuleSize, theme: String) {
        val sizes = checkNotNull(registry.find(id)).sizes
        show(theme)
        // A module that fills its page has no size at first.
        val default = sizes.default.takeUnless { sizes.fillsPage }
        for ((name, size) in listOf("minimum" to sizes.minimum, "default" to default, "large" to large)) {
            place(id to size)
            compose.captureScreen("size_${id}_${name}_$theme")
        }
    }

    @Test
    fun clockDark() = captureSizes("clock", ModuleSize(15), "dark")

    @Test
    fun clockLight() = captureSizes("clock", ModuleSize(15), "light")

    @Test
    fun currentBookDark() = captureSizes("current_book", ModuleSize(18), "dark")

    @Test
    fun currentBookLight() = captureSizes("current_book", ModuleSize(18), "light")

    @Test
    fun recentBooksDark() = captureSizes("recent_books", ModuleSize(24), "dark")

    @Test
    fun recentBooksLight() = captureSizes("recent_books", ModuleSize(24), "light")

    @Test
    fun favoritesDark() = captureSizes("favorites", ModuleSize(18), "dark")

    @Test
    fun favoritesLight() = captureSizes("favorites", ModuleSize(18), "light")

    @Test
    fun appListDark() = captureSizes("app_list", ModuleSize(PAGE_ROWS), "dark")

    @Test
    fun appListLight() = captureSizes("app_list", ModuleSize(PAGE_ROWS), "light")

    private data class ShownText(val text: String, val bounds: Rect, val layout: TextLayoutResult)

    /**
     * Every text on screen, with the whole space it takes, also outside its module. Without the titles inside the days of
     * the calendar, which are cut on purpose and are whole in the list below it: `CalendarModuleTest` checks them.
     */
    private fun texts(): List<ShownText> = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 0 }
        .mapNotNull { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.single()
            if (layout.layoutInput.style.fontSize == DefaultTheme.type.dayTitle.size.sp) return@mapNotNull null
            val text = layout.layoutInput.text.text
            val whole = Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
            // The font of the clock has empty space above its digits, which the page may cut.
            val needed = if (':' in text) whole.copy(top = whole.digitsTop(layout)) else whole
            assertEquals("$text is cut by its module", needed, node.boundsInRoot.copy(top = maxOf(needed.top, 0f)))
            ShownText(text, whole, layout)
        }

    /** The digits of Literata are three quarters as tall as the size of the font. */
    private fun Rect.digitsTop(layout: TextLayoutResult) =
        top + layout.firstBaseline - layout.layoutInput.style.fontSize.value * compose.density.density * 0.75f

    private fun assertNoTextIsCut() = texts().forEach { (text, _, layout) ->
        assertTrue("$text is cut", (0 until layout.lineCount).none(layout::isLineEllipsized))
        assertTrue("$text is cut below", !layout.didOverflowHeight)
        assertTrue(
            "$text is cut at the side",
            layout.multiParagraph.maxIntrinsicWidth <= layout.size.width + 1 || layout.lineCount > 1
        )
    }

    /** The first acceptance criterion of issue 100. */
    private fun captureOnePage(theme: String) {
        show(theme)
        place("clock" to null, "current_book" to null, "recent_books" to null)
        listOf(TITLES[0], TITLES[1], TITLES[2], TITLES[3]).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertNoTextIsCut()
        compose.captureScreen("page_reading_modules_$theme")
    }

    @Test
    fun clockCurrentBookAndThreeRecentBooksFitDark() = captureOnePage("dark")

    @Test
    fun clockCurrentBookAndThreeRecentBooksFitLight() = captureOnePage("light")

    /** With the bars of Android, which take part of the 780 dp. */
    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun theSamePageFitsBelowTheBarsOfAndroid() {
        show(hours = 24)
        place("clock" to null, "current_book" to null, "recent_books" to null)
        (0..3).forEach { compose.onNodeWithText(TITLES[it]).assertIsDisplayed() }
        assertNoTextIsCut()
    }

    /** A few in the month, and allowed to be read. */
    private fun addEvents() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
        val zone = ZoneId.systemDefault()
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 9, day, hour, 0).atZone(zone).toOffsetDateTime().toString()
        val events = listOf(
            allDay(1, "Aniversário da Ana", "2026-09-30"),
            timed(2, "Dentista", at(30, 9), at(30, 10)),
            timed(3, "Reunião", at(16, 14), at(16, 15)),
            timed(4, "Cinema", at(16, 20), at(16, 22)),
            allDay(5, "Viagem", "2026-09-04", "2026-09-07")
        )
        FakeCalendars().also { it.events = events }.install()
    }

    private fun showDefault(
        registry: ModuleRegistry,
        pageId: String,
        theme: String = "dark",
        look: Theme = DefaultTheme,
        layout: Layout = DefaultLayout
    ) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        if (registry === this.registry) addEvents()
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = look) {
                NavigationHost(layout, registry, pageId, {}, {}, { setups += it.moduleId }, {})
            }
        }
        compose.waitForIdle()
        val page = layout.pages.single { it.id == pageId }
        if (page.modules.any { it.moduleId == "calendar" }) compose.waitForCalendar()
    }

    private fun captureDefault(state: String, registry: ModuleRegistry, pageId: String, theme: String) {
        showDefault(registry, pageId, theme)
        compose.captureScreen("default_${pageId}_${state}_$theme")
        assertNoTextIsCut()
    }

    @Test
    fun defaultReadingWithoutFoldersDark() = captureDefault("no_folders", newInstall, "reading", "dark")

    @Test
    fun defaultReadingWithoutFoldersLight() = captureDefault("no_folders", newInstall, "reading", "light")

    @Test
    fun defaultReadingWithFoldersDark() = captureDefault("folders", registry, "reading", "dark")

    @Test
    fun defaultReadingWithFoldersLight() = captureDefault("folders", registry, "reading", "light")

    @Test
    fun defaultEverydayWithoutFavoritesDark() = captureDefault("no_favorites", newInstall, "everyday", "dark")

    @Test
    fun defaultEverydayWithoutFavoritesLight() = captureDefault("no_favorites", newInstall, "everyday", "light")

    @Test
    fun defaultEverydayWithFavoritesDark() = captureDefault("favorites", registry, "everyday", "dark")

    @Test
    fun defaultEverydayWithFavoritesLight() = captureDefault("favorites", registry, "everyday", "light")

    /** The first page as the S25 shows it, below its status bar and above its gesture bar. */
    private fun assertTheFirstPageHasEverything(name: String) {
        val titles = listOf(
            "O capitão que atravessou os sete mares e voltou só: fim",
            "O capitão que atravessou os sete mares e nunca voltou x",
            "Memórias póstumas de um certo defunto autor muito amado"
        )
        titles.forEachIndexed { index, title ->
            assertEquals(title, 55, title.length)
            write("Book $index", title, index)
        }
        showDefault(registry, "reading")
        compose.captureScreen(name)
        assertNoTextIsCut()
        compose.onNodeWithContentDescription("Página 2 de 3").assertIsDisplayed()
        val shown = texts().map { it.text }
        val book = listOf("Continuar", "O capitão que atravessou os sete mares e voltou só", "fim", "Ramalho Ortigão")
        val expected = listOf("21:41", "quarta-feira, 30 de setembro") + book + titles.drop(1) +
            installedApps.take(8).map { it.label }
        assertEquals(expected.toSet(), shown.toSet())
        assertEquals(expected.size, shown.size)
        assertNothingOverlaps()
    }

    private fun assertNothingOverlaps() {
        val texts = texts()
        texts.forEachIndexed { index, one ->
            texts.drop(index + 1).forEach { other ->
                // The font of the clock has empty space around its digits.
                val digits = ':' in one.text && one.text.first().isDigit()
                assertTrue("${one.text} over ${other.text}", digits || !one.bounds.deflate(1f).overlaps(other.bounds))
            }
        }
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun theFirstPageFitsTheS25() = assertTheFirstPageHasEverything("default_reading_long_titles_pt")

    /** Taller bars, as on an emulator. */
    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun theFirstPageFitsBelowTallerBars() =
        assertTheFirstPageHasEverything("default_reading_long_titles_taller_bars_pt")

    /** The page goes on in one more screen, and what does not fit in a line is in the next one or shortened. */
    private fun captureLargeFirstPage(theme: String) {
        showDefault(registry, "reading", theme)
        compose.captureScreen("default_reading_large_text_pt_$theme")
        assertNothingOverlaps()
        val book = compose.onNodeWithText(TITLES[0]).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        listOf(TITLES[1], TITLES[2]).forEach {
            val row = compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue("$it is below the book", row.top >= book.bottom)
            assertTrue("$it can be touched", row.height >= 40 * compose.density.density)
        }
        compose.onNodeWithContentDescription("Página 2 de 5").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        installedApps.take(4).forEach { compose.onNodeWithText(it.label).assertIsDisplayed() }
        assertNothingOverlaps()
        compose.captureScreen("default_reading_more_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun theFirstPageInLargeTextDark() = captureLargeFirstPage("dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun theFirstPageInLargeTextLight() = captureLargeFirstPage("light")

    /** The calendar has a screen of its own there, with the favorites in the next one. */
    private fun captureLargeEveryday(theme: String) {
        showDefault(registry, "everyday", theme)
        compose.captureScreen("default_everyday_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun everydayInLargeTextDark() = captureLargeEveryday("dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun everydayInLargeTextLight() = captureLargeEveryday("light")

    private fun removeKoreader() = shadowOf(app.packageManager).removeActivity(KOREADER_ACTIVITY)

    @Test
    fun defaultReadingWithoutKoreaderDark() {
        removeKoreader()
        captureDefault("no_koreader", newInstall, "reading", "dark")
        assertEquals(1, texts().count { it.text == "KOReader is not installed. Get it at koreader.rocks." })
    }

    @Test
    fun defaultReadingWithoutKoreaderLight() {
        removeKoreader()
        captureDefault("no_koreader", newInstall, "reading", "light")
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun defaultReadingWithoutFoldersInLargeTextDark() =
        captureDefault("no_folders_large_text_pt", newInstall, "reading", "dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun defaultReadingWithoutFoldersInLargeTextLight() =
        captureDefault("no_folders_large_text_pt", newInstall, "reading", "light")

    @Test
    fun onlyOneModuleOfTheReadingPageAsksForTheFolders() {
        showDefault(newInstall, "reading")
        assertEquals(1, texts().count { "folders" in it.text })
        compose.onNodeWithText("Choose folders").performClick()
        assertEquals(listOf("current_book"), setups)
    }

    /** Alone, or above the current book, it is the one that asks. */
    @Test
    fun theRecentBooksAskForTheFoldersWhenNoModuleBeforeThemDoes() {
        registry = newInstall
        show()
        for (others in listOf(emptyList(), listOf("current_book"))) {
            place(*(listOf("clock", "recent_books") + others).map { it to null }.toTypedArray())
            assertEquals(1, texts().count { "folders" in it.text })
            compose.onNodeWithText("Tap to choose your reading folders.").assertIsDisplayed()
        }
    }

    /** The smallest size, with the bars of Android. */
    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun theInvitationFitsAtTheSmallestSize() {
        registry = newInstall
        show()
        place("current_book" to ModuleSize(6))
        compose.onNodeWithText("Escolher pastas").assertIsDisplayed()
        assertNoTextIsCut()
    }

    /** From the top of the capitals to the bottom of the letters, without the empty space that the font has around them. */
    private fun ShownText.letters(): Rect {
        val size = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toPx() }
        return bounds.copy(
            top = bounds.top + layout.firstBaseline - size * 0.75f,
            // The digits of the time end at their baseline.
            bottom = bounds.top + layout.lastBaseline + if (':' in text) 0f else size * 0.25f
        )
    }

    /** In an open slat a title has only the height of its lines, and the empty space goes over what is around it. */
    private fun assertNoLettersOverlap() {
        val texts = texts()
        texts.forEachIndexed { index, one ->
            texts.drop(index + 1).forEach { other ->
                assertTrue("${one.text} over ${other.text}", !one.letters().overlaps(other.letters()))
            }
        }
    }

    /** The first acceptance criterion of issue 89: the clock is closed and the current book is open. */
    private fun captureReadingInPersiana(state: String, registry: ModuleRegistry, theme: String) {
        showDefault(registry, "reading", theme, Persiana)
        compose.captureScreen("persiana_default_reading_${state}_$theme")
        compose.onNode(hasText("Clock") and hasStateDescription("Closed")).assertIsDisplayed()
        compose.onNode(hasContentDescription("Current book") and hasStateDescription("Open")).assertIsDisplayed()
        assertNoLettersOverlap()
    }

    @Test
    fun readingInPersianaDark() = captureReadingInPersiana("folders", registry, "dark")

    @Test
    fun readingInPersianaLight() = captureReadingInPersiana("folders", registry, "light")

    @Test
    fun readingInPersianaWithoutFoldersDark() = captureReadingInPersiana("no_folders", newInstall, "dark")

    @Test
    fun readingInPersianaWithoutFoldersLight() = captureReadingInPersiana("no_folders", newInstall, "light")

    @Test
    fun readingInPersianaWithoutKoreaderDark() {
        removeKoreader()
        captureReadingInPersiana("no_koreader", newInstall, "dark")
    }

    @Test
    fun readingInPersianaWithoutKoreaderLight() {
        removeKoreader()
        captureReadingInPersiana("no_koreader", newInstall, "light")
    }

    /** Both pages of the default layout with modules that the theme arranges, for a theme besides the default one. */
    private fun captureDefaultInReticula(theme: String) {
        var pageId by mutableStateOf("reading")
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        addEvents()
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = Reticula) {
                NavigationHost(DefaultLayout, registry, pageId, {}, {}, {}, {})
            }
        }
        compose.waitForIdle()
        for (page in listOf("reading", "everyday")) {
            pageId = page
            compose.waitForIdle()
            if (page == "everyday") compose.waitForCalendar()
            compose.captureScreen("reticula_default_${page}_$theme")
            assertNoTextIsCut()
        }
    }

    @Test
    fun defaultInReticulaDark() = captureDefaultInReticula("dark")

    @Test
    fun defaultInReticulaLight() = captureDefaultInReticula("light")

    /** The first page of the default layout, which docs/design/reticula/home draws. */
    private fun showReadingInReticula(theme: String, hours: Int = 24) {
        inReticula = true
        show(theme, hours)
        modules = DefaultLayout.pages.first { it.id == DefaultPages.READING }.modules
        compose.waitForIdle()
    }

    private fun captureReadingInReticula(name: String, theme: String) {
        compose.captureScreen("reticula_reading_${name}_$theme")
        assertNoTextIsCut()
        assertNothingOverlaps()
    }

    private fun captureTwelveHoursInReticula(theme: String) {
        showReadingInReticula(theme, hours = 12)
        assertEquals("9:41 PM", spokenTime())
        captureReadingInReticula("12h", theme)
        time = time.withHour(10)
        app.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        assertEquals("10:41 AM", spokenTime())
        captureReadingInReticula("12h_two_digits", theme)
    }

    /** Newer versions of Android put a narrow space before AM and PM. */
    private fun spokenTime() = compose.onNodeWithText(":41", substring = true).assertIsDisplayed()
        .fetchSemanticsNode().config[SemanticsProperties.Text].single().text.replace('\u202f', ' ')

    @Test
    fun twelveHoursInReticulaDark() = captureTwelveHoursInReticula("dark")

    @Test
    fun twelveHoursInReticulaLight() = captureTwelveHoursInReticula("light")

    private fun captureLargeTextInReticula(theme: String) {
        showReadingInReticula(theme)
        assertEquals("21:41", spokenTime())
        compose.onAllNodesWithText("47% lido").onFirst().assertIsDisplayed()
        // A long title may end in an ellipsis here, as in every theme.
        compose.captureScreen("reticula_reading_large_text_pt_$theme")
        assertNothingOverlaps()
    }

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 1.5f)
    fun largeTextInReticulaDark() = captureLargeTextInReticula("dark")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 1.5f)
    fun largeTextInReticulaLight() = captureLargeTextInReticula("light")

    /** Two bands of nearly one lightness and a circle of the other, so that each part must still be seen. */
    private fun plainCover(ground: Int, circle: Int): ByteArray {
        val cover = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888)
        Canvas(cover).apply {
            drawColor(ground)
            drawCircle(240f, 270f, 130f, Paint().apply { color = circle })
        }
        return ByteArrayOutputStream().also { cover.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun captureCoverInReticula(name: String, cover: ByteArray?, theme: String) {
        write("Book 0", TITLES[0], 0, cover)
        showReadingInReticula(theme)
        compose.onAllNodesWithText("47% read").onFirst().assertIsDisplayed()
        captureReadingInReticula("cover_$name", theme)
    }

    private val lightCover get() = plainCover(0xFFF5EFE0.toInt(), 0xFFB03A2E.toInt())
    private val darkCover get() = plainCover(0xFF10131C.toInt(), 0xFF3E5C8A.toInt())

    @Test
    fun aLightCoverInReticulaDark() = captureCoverInReticula("light", lightCover, "dark")

    @Test
    fun aLightCoverInReticulaLight() = captureCoverInReticula("light", lightCover, "light")

    @Test
    fun aDarkCoverInReticulaDark() = captureCoverInReticula("dark", darkCover, "dark")

    @Test
    fun aDarkCoverInReticulaLight() = captureCoverInReticula("dark", darkCover, "light")

    @Test
    fun aMissingCoverInReticulaDark() = captureCoverInReticula("missing", null, "dark")

    @Test
    fun aMissingCoverInReticulaLight() = captureCoverInReticula("missing", null, "light")

    /** Two ways to change how the cover looks: the one of the module and the one of the theme. */
    private fun captureOtherCoversInReticula(theme: String) {
        showReadingInReticula(theme)
        val inColor = modules
        modules = inColor.map {
            if (it.moduleId == "current_book") {
                it.copy(settings = it.settings.with(CurrentBookModule.coverColor, false))
            } else {
                it
            }
        }
        compose.waitForIdle()
        captureReadingInReticula("cover_in_gray", theme)
        modules = inColor
        coversInDots = false
        compose.waitForIdle()
        captureReadingInReticula("cover_not_in_dots", theme)
    }

    @Test
    fun otherCoversInReticulaDark() = captureOtherCoversInReticula("dark")

    @Test
    fun otherCoversInReticulaLight() = captureOtherCoversInReticula("light")

    /** The clock in half of the width beside another module, and one in a stack, whose marks are over its place. */
    private fun captureSmallClocksInReticula(theme: String) {
        inReticula = true
        show(theme)
        modules = listOf(
            ModuleInstance("half", "clock", size = ModuleSize(6, ModuleWidth.Half)),
            ModuleInstance("favorites", "favorites", size = ModuleSize(6, ModuleWidth.Half)),
            ModuleInstance("low", "clock", size = ModuleSize(4), heightChosen = true),
            ModuleInstance("first", "clock", size = ModuleSize(8), stack = "a", shown = true),
            ModuleInstance("second", "current_book", size = ModuleSize(8), stack = "a")
        )
        compose.waitForIdle()
        assertNoTextIsCut()
        compose.captureScreen("reticula_small_clocks_$theme")
    }

    @Test
    fun smallClocksInReticulaDark() = captureSmallClocksInReticula("dark")

    @Test
    fun smallClocksInReticulaLight() = captureSmallClocksInReticula("light")

    /** The dots take the place of the percentage only on the screen. */
    @Test
    fun screenReadersSayThePercentageOfEveryRecentBookInReticula() {
        inReticula = true
        show()
        place("recent_books" to ModuleSize(9))
        val spoken = TITLES.slice(1..3).map { title ->
            compose.onNodeWithText(title).fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        }
        assertEquals(TITLES.slice(1..3).map { listOf(it, "47% read") }, spoken)
    }

    /** What it cannot use goes to the others, and it gets more only where the page has room and nobody chose its height. */
    @Test
    fun theClockInReticulaIsAsTallAsItsDotsAllow() {
        inReticula = true
        show(hours = 24)
        fun heightOf(clock: ModuleInstance): Float {
            modules = listOf(clock, ModuleInstance("text", "gesture_tips", size = ModuleSize(3)))
            compose.waitForIdle()
            return compose.onNodeWithText("21:41").fetchSemanticsNode().size.height / compose.density.density
        }
        val whole = 312 / 26 * 11f
        assertEquals(whole, heightOf(ModuleInstance("clock", "clock", size = ModuleSize(4))), 1f)
        assertEquals(whole, heightOf(ModuleInstance("clock", "clock", size = ModuleSize(12))), 1f)
        assertTrue(heightOf(ModuleInstance("clock", "clock", size = ModuleSize(4), heightChosen = true)) < whole - 12)
    }

    /** The first page of an install from before the default of now, whose book has only 9 rows and much room below it. */
    private fun captureEarlierDefault(theme: String) {
        show(theme, hours = 24)
        modules = EarlierDefaultLayout.fitted(registry).pages.first().modules
        val inFullForm = listOf("fresta", "reticula", "persiana").filter { look ->
            inReticula = look == "reticula"
            inPersiana = look == "persiana"
            compose.waitForIdle()
            compose.captureScreen("earlier_default_reading_${look}_$theme")
            texts().any { it.text == "Continue" }
        }
        assertEquals(listOf("fresta", "reticula", "persiana"), inFullForm)
    }

    @Test
    fun earlierDefaultDark() = captureEarlierDefault("dark")

    @Test
    fun earlierDefaultLight() = captureEarlierDefault("light")

    /** Few favorites leave room too, and the size that is saved stays as it is. */
    @Test
    fun aLowBookGetsItsFullFormOnlyWhereThereIsRoomAndNobodyChoseItsHeight() {
        keepFavorites(2)
        show(hours = 24)
        fun pageOf(favorites: Int, chosen: Boolean) = listOf(
            ModuleInstance("clock", "clock", size = ModuleSize(6)),
            ModuleInstance("book", "current_book", size = ModuleSize(9), heightChosen = chosen),
            ModuleInstance("favorites", "favorites", size = ModuleSize(favorites))
        )

        fun isFull(page: List<ModuleInstance>): Boolean {
            modules = page
            compose.waitForIdle()
            assertNoTextIsCut()
            assertNothingOverlaps()
            return texts().any { it.text == "Continue" }
        }
        assertTrue("Free rows", isFull(pageOf(favorites = 6, chosen = false)))
        assertTrue("Room that the favorites leave", isFull(pageOf(favorites = 15, chosen = false)))
        assertTrue("Chosen by hand", !isFull(pageOf(favorites = 6, chosen = true)))
        val full = ModuleInstance("recent", "recent_books", size = ModuleSize(15))
        assertTrue("No room", !isFull(pageOf(favorites = 6, chosen = false).take(2) + full))
    }

    /** With a list, the closed slats touch and the list has the rest. Without one, all have the same room below. */
    @Test
    fun noBlockOfAPageInPersianaStaysEmpty() {
        inPersiana = true
        show()
        fun closed(name: String) =
            compose.onNode(hasText(name) and hasStateDescription("Closed")).fetchSemanticsNode().boundsInRoot
        place("clock" to ModuleSize(6), "recent_books" to ModuleSize(3), "favorites" to ModuleSize(8))
        val above = bounds("Agenda").top - closed("Recent books").bottom
        // The dots take 48 dp of the screen.
        val end = compose.onRoot().fetchSemanticsNode().size.height - 48 * compose.density.density
        assertEquals(above, end - bounds("Telefone").bottom, 24 * compose.density.density)

        modules = listOf("clock", "recent_books", "gesture_tips").map { ModuleInstance(it, it) }
        compose.waitForIdle()
        val recent = closed("Recent books")
        val tips = closed("Gesture tips")
        assertEquals(tips.top - recent.bottom, end - tips.bottom, 2f)
        assertTrue(end - tips.bottom > 0)
    }

    private fun captureEverydayInPersiana(theme: String) {
        showDefault(registry, "everyday", theme, Persiana)
        compose.captureScreen("persiana_default_everyday_$theme")
    }

    @Test
    fun everydayInPersianaDark() = captureEverydayInPersiana("dark")

    @Test
    fun everydayInPersianaLight() = captureEverydayInPersiana("light")

    /** Each one of a page takes its turn, and the others are one line each. */
    private fun captureEachOpenInPersiana(theme: String) {
        showDefault(registry, "reading", theme, Persiana)
        for (name in listOf("Recent books", "Clock", "Current book")) {
            compose.onNode(hasText(name) and hasStateDescription("Closed")).performClick()
            compose.waitForIdle()
            compose.onNode(hasContentDescription(name) and hasStateDescription("Open")).assertIsDisplayed()
            compose.onAllNodes(hasStateDescription("Closed")).assertCountEquals(2)
            assertNoLettersOverlap()
            if (name != "Current book") {
                compose.captureScreen("persiana_${name.lowercase().replace(' ', '_')}_open_$theme")
            }
        }
    }

    @Test
    fun eachModuleOpenInPersianaDark() = captureEachOpenInPersiana("dark")

    @Test
    fun eachModuleOpenInPersianaLight() = captureEachOpenInPersiana("light")

    /** With covers, as in the drawing, and alone, so that it takes the room for its three books. */
    private fun captureRecentCoversInPersiana(theme: String) {
        inPersiana = true
        show(theme)
        val covers = ModuleSettings().with(RecentBooksModule.style, "covers").with(RecentBooksModule.count, "3")
        modules = listOf(ModuleInstance("recent_books", "recent_books", covers, ModuleSize(6)))
        compose.waitForIdle()
        TITLES.slice(1..3).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.captureScreen("persiana_recent_books_covers_$theme")
    }

    @Test
    fun recentCoversInPersianaDark() = captureRecentCoversInPersiana("dark")

    @Test
    fun recentCoversInPersianaLight() = captureRecentCoversInPersiana("light")

    private fun captureTipsInPersiana(theme: String) {
        inPersiana = true
        show(theme)
        place("clock" to null, "gesture_tips" to null)
        compose.captureScreen("persiana_gesture_tips_closed_$theme")
        compose.onNodeWithText("Swipe up", substring = true).performClick()
        compose.waitForIdle()
        compose.captureScreen("persiana_gesture_tips_open_$theme")
        Gesture.entries.forEach(tips::done)
        compose.waitForIdle()
        // Hidden for good, without a line or a band in its place.
        compose.captureScreen("persiana_gesture_tips_hidden_$theme")
    }

    @Test
    fun gestureTipsInPersianaDark() = captureTipsInPersiana("dark")

    @Test
    fun gestureTipsInPersianaLight() = captureTipsInPersiana("light")

    /** From one edge of the screen to the other, one right below the other, and with every text inside its own. */
    @Test
    fun theSlatsAreAsWideAsTheScreenAndTouch() {
        showDefault(registry, "reading", look = Persiana)
        val clock = compose.onNode(hasText("Clock") and hasStateDescription("Closed")).fetchSemanticsNode()
        val recent = compose.onNode(hasText("Recent books") and hasStateDescription("Closed")).fetchSemanticsNode()
        val screen = compose.screenImage()
        val white = Persiana.paper.background.toArgb()
        fun bright(y: Int) = screen.getPixel(0, y) == white && screen.getPixel(screen.width - 1, y) == white
        val band = (0 until screen.height).filter(::bright)
        assertEquals("One band", band.size, band.last() - band.first() + 1)
        assertEquals("Below the clock", clock.boundsInRoot.bottom, band.first().toFloat(), 1f)
        assertEquals("Above the recent books", recent.boundsInRoot.top, band.last() + 1f, 1f)
        val margin = 24 * compose.density.density
        texts().filterNot { it.text in installedApps.map(App::label) }.forEach { (text, bounds) ->
            assertTrue("$text is between the margins", bounds.left >= margin - 1)
            assertTrue("$text is between the margins", bounds.right <= screen.width - margin + 1)
        }
    }

    private fun captureLargeTextInPersiana(theme: String) {
        showDefault(registry, "reading", theme, Persiana)
        compose.captureScreen("persiana_default_reading_large_text_pt_$theme")
        assertNoLettersOverlap()
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun readingInPersianaInLargeTextDark() = captureLargeTextInPersiana("dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun readingInPersianaInLargeTextLight() = captureLargeTextInPersiana("light")

    private fun captureTips(theme: String) {
        show(theme)
        place("gesture_tips" to null)
        for (tip in listOf("Swipe up", "Slide over the letters", "Touch and hold an app or the page")) {
            compose.onNodeWithText(tip, substring = true).assertIsDisplayed()
            assertNoTextIsCut()
            compose.captureScreen("gesture_tips_${tip.substringBefore(' ').lowercase()}_$theme")
            compose.onNodeWithText(tip, substring = true).performClick()
        }
        assertEquals(emptyList<ShownText>(), texts())
    }

    @Test
    fun gestureTipsDark() = captureTips("dark")

    @Test
    fun gestureTipsLight() = captureTips("light")

    private fun captureClosedTips(theme: String) {
        closed = true
        show(theme)
        place("gesture_tips" to null)
        compose.onNodeWithText("Swipe up to search your apps.").assertIsDisplayed()
        compose.captureScreen("gesture_tips_closed_$theme")
        Gesture.entries.forEach(tips::done)
        compose.waitForIdle()
        // Hidden for good, also while closed.
        assertEquals(emptyList<ShownText>(), texts())
    }

    @Test
    fun closedGestureTipsDark() = captureClosedTips("dark")

    @Test
    fun closedGestureTipsLight() = captureClosedTips("light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun gestureTipsFitInLargeText() {
        show()
        place("gesture_tips" to null)
        Gesture.entries.forEach {
            assertNoTextIsCut()
            tips.done(it)
            compose.waitForIdle()
        }
    }

    private fun digits() = texts().single { ':' in it.text }.layout.layoutInput.style.fontSize.value

    @Test
    fun theDigitsFollowTheModule() {
        show(hours = 24)
        val sizes = listOf(ModuleSize(6, ModuleWidth.Half), ModuleSize(6), ModuleSize(9)).map {
            place("clock" to it)
            assertNoTextIsCut()
            // Away from the status bar, as in the drawing, and never lower than that.
            val time = texts().single { ':' in it.text }
            val top = time.bounds.digitsTop(time.layout) / compose.density.density
            assertTrue("$top", top in 12f..25.5f)
            digits()
        }
        assertEquals("$sizes", sizes.sorted().distinct(), sizes)
    }

    @Test
    fun theDigitsKeepTheirSizeWhenTheHourGetsLonger() {
        time = time.withHour(9)
        show()
        place("clock" to null)
        val before = digits()
        time = time.withHour(10)
        place()
        place("clock" to null)
        assertTrue(texts().any { it.text.startsWith("10:41") })
        assertEquals(before, digits())
        assertNoTextIsCut()
    }

    /** The longest dates of both languages, in the smallest clock. */
    private fun assertTheHalfClockShowsItsWholeDate(date: String) {
        show()
        place("clock" to ModuleSize(6, ModuleWidth.Half))
        compose.onNodeWithText(date).assertIsDisplayed()
        assertNoTextIsCut()
    }

    @Test
    @Config(qualifiers = "w360dp-h692dp")
    fun theHalfClockShowsItsWholeDate() = assertTheHalfClockShowsItsWholeDate("Wednesday, September 30")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h692dp")
    fun theHalfClockShowsItsWholeDateInPortuguese() =
        assertTheHalfClockShowsItsWholeDate("quarta-feira, 30 de setembro")

    @Test
    @Config(qualifiers = "w360dp-h692dp", fontScale = 1.5f)
    fun theHalfClockShowsItsWholeDateInLargeText() = assertTheHalfClockShowsItsWholeDate("Wednesday, September 30")

    @Test
    fun theTextOfTheCurrentBookIsBesideItsCover() {
        show()
        for (rows in listOf(6, 9)) {
            place("current_book" to ModuleSize(rows))
            val texts = texts()
            assertEquals("At $rows rows", listOf(TITLES[0], "Ramalho Ortigão", "47% read"), texts.map { it.text })
            // The line of the page draws the progress, so nothing is before the percentage.
            val (title, author, progress) = texts.map { it.bounds }
            assertEquals("One edge at $rows rows", title.left, author.left)
            assertEquals("One edge at $rows rows", title.left, progress.left)
            assertTrue("At the right of the cover", texts.first().bounds.left > 80 * compose.density.density)
            assertNoTextIsCut()
        }
    }

    /** With the height for it, the texts are below the cover and take the whole width. */
    @Test
    fun aTallCurrentBookHasItsTextsBelowItsCover() {
        write("Book 0", "Dom Casmurro: memórias de Bentinho", 0)
        show()
        for (rows in listOf(11, 12, 18, 30)) {
            place("current_book" to ModuleSize(rows))
            val texts = texts()
            val expected = listOf("Continue", "Dom Casmurro", "memórias de Bentinho", "Ramalho Ortigão")
            assertEquals("At $rows rows", expected, texts.map { it.text })
            compose.onNodeWithText("47% read").assertIsDisplayed()
            val (button, title, subtitle, author) = texts.map { it.bounds }
            assertTrue(button.left > title.left && button.bottom < title.top)
            assertTrue(title.bottom <= subtitle.top && subtitle.bottom <= author.top)
            assertTrue(texts[1].layout.layoutInput.style.fontSize > texts[2].layout.layoutInput.style.fontSize)
            assertNoTextIsCut()
        }
    }

    /** As in its drawing, everything is beside the cover, and only the progress is below it. */
    @Test
    fun aTallCurrentBookInReticulaHasItsTextsBesideItsCover() {
        write("Book 0", "Dom Casmurro: memórias de Bentinho", 0)
        inReticula = true
        show()
        for (rows in listOf(12, 18, 30)) {
            place("current_book" to ModuleSize(rows))
            val texts = texts()
            val expected = listOf("Dom Casmurro", "memórias de Bentinho", "Ramalho Ortigão", "Continue")
            assertEquals("At $rows rows", expected, texts.map { it.text })
            val percentage = compose.onNodeWithText("47% read", useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val (title, subtitle, author, button) = texts.map { it.bounds }
            assertTrue("At $rows rows: $title", title.left > 100 * compose.density.density)
            assertEquals("At $rows rows", title.left, percentage.left)
            assertTrue(title.bottom <= subtitle.top && subtitle.bottom <= author.top)
            assertTrue(author.bottom <= percentage.top && percentage.bottom <= button.top)
            assertNoTextIsCut()
        }
    }

    /** Both sizes are valid, so a custom theme can have them with the parts of Reticula. */
    @Test
    fun aThemeWithSmallerTitlesOfBooksThanOfListsShowsTheCurrentBook() {
        val small = Reticula.type.copy(
            bookTitle = Reticula.type.bookTitle.copy(size = 16f, lineHeight = 20f),
            listTitle = Reticula.type.listTitle.copy(size = 20f, lineHeight = 26f)
        )
        val custom = Reticula.copy(id = "custom", type = small)
        assertEquals("It is valid", custom, custom.orDefault())
        customTheme = custom
        show()
        place("current_book" to ModuleSize(12))
        compose.onNodeWithText("Continue", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(20f, texts().single { it.text == TITLES[0] }.layout.layoutInput.style.fontSize.value)
        assertNoTextIsCut()
    }

    /** Each compact form, the smallest one and a taller one, with a long subtitle. */
    private fun captureCompactSubtitle(theme: String, name: String = theme) {
        write("Book 0", "Sapiens: uma breve história da humanidade", 0)
        show(theme)
        modules = listOf(6, 9).map {
            ModuleInstance("book_$it", "current_book", size = ModuleSize(it), heightChosen = true)
        }
        compose.waitForIdle()
        compose.captureScreen("current_book_compact_subtitle_$name")
    }

    @Test
    fun compactSubtitleDark() = captureCompactSubtitle("dark")

    @Test
    fun compactSubtitleLight() = captureCompactSubtitle("light")

    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun compactSubtitleInLargeText() = captureCompactSubtitle("dark", "large_text_pt_dark")

    /** The subtitle is only where the whole of it fits, and screen readers always have it. */
    @Test
    fun aCompactBookHasItsSubtitleOnlyWhereThereIsRoom() {
        write("Book 0", "Sapiens: uma breve história da humanidade", 0)
        show()
        for (reticula in listOf(false, true)) {
            inReticula = reticula
            place("current_book" to ModuleSize(6))
            assertEquals(listOf("Sapiens", "Ramalho Ortigão", "47% read"), texts().map { it.text })
            compose.onNodeWithText("Sapiens: uma breve história da humanidade").assertIsDisplayed()
            assertNoTextIsCut()
            place("current_book" to ModuleSize(9))
            assertEquals(
                listOf("Sapiens", "uma breve história da humanidade", "Ramalho Ortigão", "47% read"),
                texts().map { it.text }
            )
            assertNoTextIsCut()
        }
    }

    private fun bounds(text: String) = texts().single { it.text == text }.bounds

    /** What the favorites leave empty is shared by the page, so no block of it is larger than another. */
    @Test
    fun thePageSharesWhatTheFavoritesLeaveEmpty() {
        showDefault(registry, "reading")
        val before = listOf("21:41", TITLES[1]).map { bounds(it).top }
        keepFavorites(3)
        compose.waitForIdle()
        val (clock, recent) = listOf("21:41", TITLES[1]).zip(before) { text, top -> bounds(text).top - top }
        assertTrue("The clock is $clock lower", clock > 0)
        // The recent books are the third line.
        assertEquals(clock * 3, recent, 3f)
        assertNoTextIsCut()
        assertNothingOverlaps()
        installedApps.take(3).forEach { compose.onNodeWithText(it.label).assertIsDisplayed() }

        keepFavorites(0)
        compose.waitForIdle()
        assertNothingOverlaps()
        assertTrue(bounds("21:41").top > before[0] + clock)
    }

    /** Alone on its page, the module has as much room above it as below it. */
    @Test
    fun fewFavoritesAloneAreInTheMiddleOfTheirPage() {
        keepFavorites(4)
        Gesture.entries.forEach(tips::done)
        // As the page was before the tasks and the calendar.
        val alone = DefaultLayout.pages.last()
        val modules = alone.modules.filterNot { it.moduleId == "tasks" || it.moduleId == "calendar" }.map {
            if (it.moduleId == "favorites") it.copy(size = ModuleSize(27)) else it
        }
        showDefault(
            registry,
            "everyday",
            layout = DefaultLayout.copy(pages = DefaultLayout.pages.dropLast(1) + alone.copy(modules = modules))
        )
        val screen = compose.onRoot().fetchSemanticsNode().size.height
        val above = bounds("Agenda").top
        // The dots take 48 dp of the screen.
        val below = screen - 48 * compose.density.density - bounds("Câmera").bottom
        assertEquals(above, below, 20 * compose.density.density)
    }

    private fun keepFavorites(count: Int) = runBlocking {
        installedApps.drop(count).forEach { favorites.unpin(it).job.join() }
    }

    private fun captureFewFavorites(theme: String) {
        keepFavorites(3)
        captureDefault("few_favorites", registry, "reading", theme)
    }

    @Test
    fun fewFavoritesDark() = captureFewFavorites("dark")

    @Test
    fun fewFavoritesLight() = captureFewFavorites("light")

    /** The same first page with the margins and the parts of another theme. */
    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun theFirstPageInReticula() {
        inReticula = true
        show(hours = 24)
        modules = DefaultLayout.pages.first { it.id == DefaultPages.READING }.modules
        compose.waitForIdle()
        compose.captureScreen("default_reading_reticula_pt_dark")
        val shown = listOf("Continuar") + TITLES.take(3) + installedApps.take(8).map { it.label }
        shown.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertNoTextIsCut()
        assertNothingOverlaps()
    }

    /** At the smallest size the percentage is beside the drawing, so that the title has room for two lines. */
    @Test
    fun aProgressDrawnInsideTheModuleHasItsTextBelowOrBesideIt() {
        drawsProgressInside = true
        show()
        for (rows in listOf(6, 9)) {
            place("current_book" to ModuleSize(rows))
            val (title, _, progress) = texts().map { it.bounds }
            if (rows == 6) assertTrue(progress.left > title.left) else assertEquals(title.left, progress.left)
            assertNoTextIsCut()
        }
    }

    /** Its dots take more room than any other progress. */
    private fun assertTheBookFitsInReticula() {
        inReticula = true
        show()
        for (rows in listOf(6, 9)) {
            place("current_book" to ModuleSize(rows))
            assertEquals("At $rows rows", TITLES[0], texts().first().text)
            assertNoTextIsCut()
        }
    }

    @Test
    fun theCurrentBookFitsInReticula() = assertTheBookFitsInReticula()

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h716dp")
    fun theCurrentBookFitsInReticulaBelowTheBarsOfAndroid() = assertTheBookFitsInReticula()

    /** The page is cut around its modules, but not in the gap that has the divider. */
    @Test
    fun aDottedDividerIsBetweenTheModulesOfAPageOnlyWhereTheThemeHasIt() {
        show()
        place("clock" to null, "current_book" to null, "recent_books" to null)
        assertEquals(0, compose.screenImage().dottedDividers())
        inReticula = true
        compose.waitForIdle()
        assertEquals("The drawing has none", 0, compose.screenImage().dottedDividers())
        inLinedReticula = true
        compose.waitForIdle()
        assertEquals(2, compose.screenImage().dottedDividers())
        assertNoTextIsCut()
        place("clock" to null)
        assertEquals(0, compose.screenImage().dottedDividers())
    }

    /** Between the modules only, also when the first one is not at the top of the page. */
    @Test
    fun thePageThatSharesItsRoomHasNoDividerAboveItsFirstModule() {
        keepFavorites(3)
        inReticula = true
        show(hours = 24)
        modules = DefaultLayout.pages.first { it.id == DefaultPages.READING }.modules
        compose.waitForIdle()
        compose.captureScreen("default_reading_reticula_few_favorites_dark")
        inLinedReticula = true
        compose.waitForIdle()
        assertEquals(modules.size - 1, compose.screenImage().dottedDividers())
        place("favorites" to ModuleSize(27))
        assertEquals(0, compose.screenImage().dottedDividers())
    }

    /** The rows of both modules are as tall, so the middle of the gap is the middle between their names. */
    @Test
    fun theDividerIsInTheMiddleOfAGapThatGotWider() {
        keepFavorites(3)
        inLinedReticula = true
        show()
        modules = listOf("one", "two").map { ModuleInstance(it, "favorites", size = ModuleSize(9)) }
        compose.waitForIdle()
        val last = texts().filter { it.text == "Câmera" }.minOf { it.bounds.center.y }
        val first = texts().filter { it.text == "Agenda" }.maxOf { it.bounds.center.y }
        assertTrue("The gap is wider", first - last > 100 * compose.density.density)
        assertEquals((last + first) / 2, compose.screenImage().dottedDividerTops().single().toFloat(), 4f)
    }

    @Test
    fun aLongLineAboutTheProgressTakesThePlaceOfTheAuthorAtTheSmallestSize() {
        File(phone.root, "Books/Book 0.sdr/metadata.epub.lua").writeText("return")
        show()
        place("current_book" to ModuleSize(6))
        assertEquals(listOf(TITLES[0], PROGRESS_UNREADABLE), texts().map { it.text })
        assertNoTextIsCut()
        place("current_book" to ModuleSize(9))
        assertEquals(listOf(TITLES[0], "Ramalho Ortigão", PROGRESS_UNREADABLE), texts().map { it.text })
        assertNoTextIsCut()
    }

    /** The cover gives its space to the text. */
    @Test
    @Config(qualifiers = "+pt-rBR", fontScale = 2f)
    fun largeTextBreaksNoWordOfTheCurrentBook() {
        show()
        for (rows in listOf(6, 9)) {
            place("current_book" to ModuleSize(rows))
            val title = texts().first()
            val lines = (0 until title.layout.lineCount - 1).map { title.text[title.layout.getLineEnd(it) - 1] }
            assertTrue("At $rows rows: ${title.layout.lineCount} lines", lines.isNotEmpty() && lines.all { it == ' ' })
            compose.onNodeWithText("47% lido").assertIsDisplayed()
        }
    }

    /** Only icons where names would leave room for two apps. */
    @Test
    fun theSmallestFavoritesShowOnlyIcons() {
        show()
        place("favorites" to ModuleSize(6, ModuleWidth.Half))
        // Fresta gives more of the width to its line.
        for ((reticula, count) in listOf(false to 4, true to 6)) {
            inReticula = reticula
            compose.waitForIdle()
            installedApps.take(count).forEach { compose.onNodeWithContentDescription(it.label).assertIsDisplayed() }
            compose.onNodeWithContentDescription(installedApps[count].label).assertIsNotDisplayed()
            compose.onNodeWithText("Agenda").assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("Mapas").performClick()
        assertEquals("com.Mapas", shadowOf(app).nextStartedActivity.component?.packageName)

        val names = ModuleSettings().with(AppStyle.setting, AppStyle.TextOnly.id)
        modules = listOf(ModuleInstance("text", "favorites", names, ModuleSize(6, ModuleWidth.Half)))
        compose.onNodeWithText("Agenda").assertIsDisplayed()
    }

    @Test
    fun favoritesAtFullWidthLineUpWithModulesOfHalfWidth() {
        show()
        place("favorites" to ModuleSize(8))
        val lefts = installedApps.take(6).map { app -> texts().single { it.text == app.label }.bounds.left }
        assertEquals(listOf(lefts[0], lefts[1], lefts[0], lefts[1], lefts[0], lefts[1]), lefts)
        // Half of the page and half of the gap.
        assertEquals((276 + 16) / 2f * compose.density.density, lefts[1] - lefts[0], 1f)
        installedApps.take(8).forEach { compose.onNodeWithText(it.label).assertIsDisplayed() }
        compose.onNodeWithText(installedApps[8].label).assertIsNotDisplayed()
    }

    private var layout by mutableStateOf(DefaultLayout)
    private var look by mutableStateOf<Theme>(DefaultTheme)
    private var openPlace by mutableStateOf<String?>(null)

    /** The first page of [layout] in [look], which a test then changes. */
    private fun showLayout(theme: String = "dark") {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = look) {
                val open = remember(openPlace) { OpenModules().apply { openPlace?.let { open("reading/0", it) } } }
                NavigationHost(layout, registry, "reading", {}, {}, {}, {}, openModules = open)
            }
        }
        compose.waitForIdle()
    }

    private fun change(new: Layout.() -> Layout) {
        layout = layout.new()
        compose.waitForIdle()
    }

    private fun Layout.at(position: ContentPosition, vararg moduleIds: String) = copy(
        shared = moduleIds.fold(shared) { settings, id ->
            val setting = checkNotNull(registry.find(id)?.position)
            settings.with(setting, setting.options[position.ordinal].id)
        }
    )

    private fun Layout.spaced(space: SpaceChoice) = copy(moduleSpace = space, lineSpace = space)

    /** The first acceptance criterion of issue 185. */
    private fun captureCenteredClock(theme: String, size: String = "") {
        showLayout(theme)
        for (theTheme in BuiltInThemes) {
            look = theTheme
            layout = DefaultLayout
            compose.waitForIdle()
            val shown = shownTexts()
            change { at(ContentPosition.Center, "clock") }
            for (space in listOf(SpaceChoice.Tight, SpaceChoice.Loose)) {
                change { spaced(space) }
                // Tight slats leave room for one more line of favorites.
                assertTrue("${theTheme.id} $space", shownTexts().toSet().containsAll(shown))
                compose.captureScreen("space_${theTheme.id}_${space.name.lowercase()}${size}_$theme")
            }
        }
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun aCenteredClockWithTightAndLooseSpacingDark() = captureCenteredClock("dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun aCenteredClockWithTightAndLooseSpacingLight() = captureCenteredClock("light")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 1.5f)
    fun aCenteredClockWithTightAndLooseSpacingInLargeTextDark() = captureCenteredClock("dark", "_large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 1.5f)
    fun aCenteredClockWithTightAndLooseSpacingInLargeTextLight() = captureCenteredClock("light", "_large_text_pt")

    /** Every module that moves, in the center and then at the right. */
    private fun capturePositions(theme: String) {
        showLayout(theme)
        for (theTheme in BuiltInThemes) {
            look = theTheme
            for (position in listOf(ContentPosition.Center, ContentPosition.Right)) {
                change { at(position, "clock", "current_book", "favorites") }
                compose.captureScreen("position_${theTheme.id}_${position.name.lowercase()}_$theme")
            }
        }
    }

    @Test
    fun positionsDark() = capturePositions("dark")

    @Test
    fun positionsLight() = capturePositions("light")

    private fun boundsOf(text: String): Rect = texts().first { it.text == text }.bounds

    /** The content of Fresta begins at the right of its line, so its center is not the one of the screen. */
    @Test
    fun theCenterIsTheOneOfTheContent() {
        showLayout()
        for (theTheme in listOf(DefaultTheme, Reticula)) {
            look = theTheme
            change { at(ContentPosition.Left, "clock") }
            val date = texts().first { "September" in it.text }.text
            val left = boundsOf(date).left
            change { at(ContentPosition.Right, "clock") }
            val right = boundsOf(date).right
            change { at(ContentPosition.Center, "clock") }
            assertEquals(theTheme.id, (left + right) / 2, boundsOf(date).center.x, 1f)
            val screen = compose.onRoot().fetchSemanticsNode().size.width / 2f
            if (theTheme == DefaultTheme) assertTrue("Right of the line", boundsOf(date).center.x > screen + 1)
        }
    }

    /** On a page with room for all of it. */
    @Test
    fun eachChoiceOfSpaceChangesItsOwnDistances() {
        fun boundsOf(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

        fun topOf(text: String) = boundsOf(text).top
        fun bottomOf(text: String) = boundsOf(text).bottom
        layout = full(sized("clock", 6), sized("current_book", 15))
        showLayout()
        val date = shownTexts().first { "September" in it }
        val betweenModules = SpaceChoice.entries.map { space ->
            change { copy(moduleSpace = space) }
            topOf("Continue") - bottomOf(date)
        }
        assertEquals(betweenModules.sorted().distinct(), betweenModules)
        change { copy(moduleSpace = SpaceChoice.AsTheme) }
        val betweenLines = SpaceChoice.entries.map { space ->
            change { copy(lineSpace = space) }
            topOf("Ramalho Ortigão") - bottomOf("Continue")
        }
        assertEquals(betweenLines.sorted().distinct(), betweenLines)
    }

    /** What someone reads on the screen, also the closed modules, whose line is one text for screen readers. */
    private fun shownTexts(): List<String> = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 0 }
        .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
        .sorted()

    /** Every text that is not whole. */
    private fun cutTexts(): Set<String> = texts()
        .filter { (_, _, layout) ->
            layout.didOverflowHeight || (0 until layout.lineCount).any(layout::isLineEllipsized)
        }
        .onEach {
            println(
                "CUT ${it.text} ${it.bounds} ${it.layout.multiParagraph.maxIntrinsicWidth} ${it.layout.size} ${it.layout.layoutInput.constraints}"
            )
        }
        .map { it.text }
        .toSet()

    private fun lowestTouch(): Float = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 0 }
        .minOf { it.size.height / compose.density.density }

    private fun full(vararg modules: ModuleInstance) =
        Layout(pages = listOf(Page("reading", modules = modules.toList())))

    private fun sized(id: String, rows: Int, width: ModuleWidth = ModuleWidth.Full, stack: String? = null) =
        ModuleInstance("${id}_$rows", id, size = ModuleSize(rows, width), stack = stack)

    /** Pages without a row to spare, in each form of their modules. */
    private val fullPages: Map<String, Layout>
        get() {
            val covers = ModuleSettings().with(RecentBooksModule.style, "covers").with(RecentBooksModule.count, "1")
            val text = ModuleSettings().with(AppStyle.setting, AppStyle.TextOnly.id)
            return mapOf(
                "default" to DefaultLayout,
                "halves" to full(
                    sized("clock", 6, ModuleWidth.Half),
                    sized("favorites", 6, ModuleWidth.Half),
                    sized("current_book", 15),
                    sized("recent_books", 9).copy(settings = covers)
                ),
                "compact" to full(
                    sized("current_book", 6),
                    sized("clock", 6),
                    sized("recent_books", 9),
                    sized("favorites", 9).copy(settings = text)
                ),
                "stack" to full(
                    sized("clock", 12, stack = "one"),
                    sized("current_book", 12, stack = "one"),
                    sized("recent_books", 9),
                    sized("favorites", 9)
                ),
                "app_list" to full(sized("clock", 6), sized("current_book", 9), sized("app_list", 15))
            )
        }

    /**
     * The last acceptance criterion of issue 185: with every choice, each page shows the same texts as with the ones of
     * the theme, none is cut that was whole, nothing overlaps and nothing gets too low for a finger.
     */
    private fun assertEveryChoiceShowsTheSame(theTheme: Theme, opened: String? = null) {
        look = theTheme
        showLayout()
        for ((name, page) in fullPages) {
            openPlace = opened
            layout = page
            compose.waitForIdle()
            // A list that scrolls may show fewer apps, and the one in focus has a larger name than its place.
            val scrolls = name == "app_list"
            val before = shownTexts() - if (scrolls) installedApps.map { it.label }.toSet() else emptySet()
            val cut = if (scrolls) emptySet() else cutTexts()
            val touch = lowestTouch()
            for (position in ContentPosition.entries) {
                for (modules in SpaceChoice.entries) {
                    for (lines in SpaceChoice.entries) {
                        val case = "${theTheme.id} $name $position, modules $modules, lines $lines"
                        change {
                            at(position, "clock", "current_book", "favorites")
                                .copy(moduleSpace = modules, lineSpace = lines)
                        }
                        // Tight slats leave room for more.
                        val gone = before - shownTexts().toSet()
                        assertTrue("$case lacks $gone", gone.isEmpty())
                        if (!scrolls) {
                            val alsoCut = cutTexts() - cut
                            assertTrue("$case cuts $alsoCut", alsoCut.isEmpty())
                            assertNoLettersOverlap()
                        }
                        val lowest = lowestTouch()
                        assertTrue("$case: $lowest dp, $touch before", lowest >= minOf(touch, 48f) - 0.5f)
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun everyChoiceShowsTheSameInFresta() = assertEveryChoiceShowsTheSame(DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun everyChoiceShowsTheSameInReticula() = assertEveryChoiceShowsTheSame(Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun everyChoiceShowsTheSameInPersiana() = assertEveryChoiceShowsTheSame(Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun everyChoiceShowsTheSameWithTheRecentBooksOpenInPersiana() =
        assertEveryChoiceShowsTheSame(Persiana, opened = "recent_books_1")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 1.5f)
    fun everyChoiceShowsTheSameInLargeTextInFresta() = assertEveryChoiceShowsTheSame(DefaultTheme)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 1.5f)
    fun everyChoiceShowsTheSameInLargeTextInReticula() = assertEveryChoiceShowsTheSame(Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 1.5f)
    fun everyChoiceShowsTheSameInLargeTextInPersiana() = assertEveryChoiceShowsTheSame(Persiana)

    /** The default pages, one with the app list, and one with the tasks that the calendar hides. */
    private val everyPage = DefaultLayout.copy(
        pages = DefaultLayout.pages + listOf(
            Page("list", name = "Lista", modules = listOf(ModuleInstance("app_list_1", "app_list"))),
            Page("tasks", name = "Tarefas", modules = listOf(ModuleInstance("tasks_2", "tasks")))
        )
    )

    /** Goes through every screen, also the ones of a page that needs more than one. */
    private fun forEachScreen(layout: Layout, look: Theme, theme: String, onScreen: (name: String) -> Unit) {
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        addEvents()
        runWithMainThread { tasks.add(Task(TASK, date = LocalDate.of(2026, 9, 29))) }
        var pageId by mutableStateOf(layout.pages.first().id)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", theme = look, textSize = layout.textSize) {
                NavigationHost(layout, registry, pageId, { pageId = it }, {}, {}, {})
            }
        }
        val seen = mutableListOf<String>()
        do {
            compose.waitForIdle()
            if (pageId == "everyday" && pageId !in seen) {
                compose.waitForCalendar()
                // Its events can be there before its tasks.
                waitForTask(hasContentDescription("29 de setembro de 2026, 1 item", substring = true))
            }
            if (pageId == "tasks" && pageId !in seen) waitForTask(hasText(TASK))
            val part = seen.count { it == pageId } + 1
            seen += pageId
            onScreen(if (part == 1) pageId else "${pageId}_$part")
            val before = position()
            // On the dots, where no module takes the swipe.
            compose.onRoot().performTouchInput {
                val dots = bottom - 24.dp.toPx()
                swipe(Offset(right * 0.8f, dots), Offset(right * 0.2f, dots))
            }
            compose.waitForIdle()
        } while (position() != before)
        assertEquals(layout.pages.map { it.id }, seen.distinct())
    }

    /** The database answers from threads of its own, which `waitForIdle` does not wait for. */
    private fun waitForTask(shown: SemanticsMatcher) = compose.waitUntil("The tasks are read", timeoutMillis = 5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty()
    }

    private fun position() = compose
        .onNode(hasContentDescription("Página", substring = true) and hasContentDescription(" de ", substring = true))
        .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    private fun captureTextSize(size: TextSize, theme: String, phone: String = "") =
        forEachScreen(everyPage.copy(textSize = size), DefaultTheme, theme) { screen ->
            compose.captureScreen("text_size_${size.label}_${screen}${phone}_$theme")
            assertTextIsWhole(size, DefaultTheme, screen)
        }

    private val TextSize.label get() = if (this == TextSize.VeryLarge) "very_large" else name.lowercase()

    /**
     * No text is cut, shortened or over another one, and no word is broken in two. What is at the end of a scrolling list
     * can be cut, and so can a title inside a day of the calendar. A long title below a cover can be shortened.
     */
    private fun assertTextIsWhole(size: TextSize, look: Theme, screen: String) {
        val inDay = look.type.toTypography(size.factor).dayTitle.fontSize
        val shown = compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0 }
            .mapNotNull { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                val layout = layouts.single()
                val text = layout.layoutInput.text.text
                if (text.isBlank() || layout.layoutInput.style.fontSize == inDay) return@mapNotNull null
                val whole = Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))
                // The small page between the controls of the sizes is a picture of the one that is checked by itself.
                if (screen == "resize" && node.boundsInRoot.width < whole.width - 1) return@mapNotNull null
                val case = "$text in $screen"
                val scrolls = generateSequence(node) { it.parent }
                    .any { SemanticsProperties.VerticalScrollAxisRange in it.config }
                if (!scrolls) {
                    val top = maxOf(if (':' in text) whole.digitsTop(layout) else whole.top, 0f)
                    assertTrue("$case is cut above", node.boundsInRoot.top <= top + 1)
                    assertTrue("$case is cut below", node.boundsInRoot.bottom >= whole.bottom - 1)
                }
                val lines = 0 until layout.lineCount
                assertTrue("$case is cut beside", lines.all { layout.getLineRight(it) <= layout.size.width + 1 })
                if (screen != "library") {
                    assertTrue("$case is shortened", lines.none(layout::isLineEllipsized) && !layout.didOverflowHeight)
                }
                val broken = lines.drop(1).map(layout::getLineStart)
                    .any { it < text.length && text[it - 1].isLetter() && text[it].isLetter() }
                assertTrue("$case has a broken word", !broken)
                ShownText(text, whole, layout)
            }
        assertTrue("No text in $screen", shown.isNotEmpty())
        shown.forEachIndexed { index, one ->
            shown.drop(index + 1).forEach { other ->
                assertTrue(
                    "${one.text} over ${other.text} in $screen",
                    !one.letters().overlaps(other.letters())
                )
            }
        }
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun smallTextDark() = captureTextSize(TextSize.Small, "dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun smallTextLight() = captureTextSize(TextSize.Small, "light")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun veryLargeTextDark() = captureTextSize(TextSize.VeryLarge, "dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun veryLargeTextLight() = captureTextSize(TextSize.VeryLarge, "light")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun smallTextOnAPhoneWithLargeTextDark() = captureTextSize(TextSize.Small, "dark", "_large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun smallTextOnAPhoneWithLargeTextLight() = captureTextSize(TextSize.Small, "light", "_large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun veryLargeTextOnAPhoneWithLargeTextDark() = captureTextSize(TextSize.VeryLarge, "dark", "_large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun veryLargeTextOnAPhoneWithLargeTextLight() = captureTextSize(TextSize.VeryLarge, "light", "_large_text_pt")

    private fun assertVeryLargeTextIsWhole(look: Theme) =
        forEachScreen(everyPage.copy(textSize = TextSize.VeryLarge), look, "dark") { screen ->
            assertTextIsWhole(TextSize.VeryLarge, look, screen)
        }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun veryLargeTextIsWholeInPersiana() = assertVeryLargeTextIsWhole(Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun veryLargeTextIsWholeInPersianaOnAPhoneWithLargeText() = assertVeryLargeTextIsWhole(Persiana)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun veryLargeTextIsWholeInReticula() = assertVeryLargeTextIsWhole(Reticula)

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun veryLargeTextIsWholeInReticulaOnAPhoneWithLargeText() = assertVeryLargeTextIsWhole(Reticula)

    /** The page that is being edited, and then the sizes of its modules. */
    private fun captureEditModeInTextSizes(theme: String, phone: String = "") {
        var size by mutableStateOf(TextSize.Small)
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark", textSize = size) {
                key(size) {
                    EditScreen(
                        layout = everyPage,
                        registry = registry,
                        pageId = "reading",
                        saveFailures = 0,
                        layoutWasReset = false,
                        onDismissReset = {},
                        onChange = { _, _ -> },
                        onRemoveModule = { _, _ -> },
                        onRequestPermissions = {},
                        onSetUp = {},
                        back = "Voltar",
                        onEditPage = {},
                        onOpenPages = {},
                        onOpenSettings = {},
                        onClose = {}
                    )
                }
            }
        }
        for (shown in listOf(TextSize.Small, TextSize.VeryLarge)) {
            size = shown
            compose.waitForIdle()
            compose.captureScreen("text_size_${shown.label}_edit${phone}_$theme")
            assertTextIsWhole(shown, DefaultTheme, "edit")
            compose.onNodeWithText("Mudar tamanhos").performScrollTo().performClick()
            compose.waitForIdle()
            compose.captureScreen("text_size_${shown.label}_resize${phone}_$theme")
            assertTextIsWhole(shown, DefaultTheme, "resize")
        }
    }

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun editModeInTextSizesDark() = captureEditModeInTextSizes("dark")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp")
    fun editModeInTextSizesLight() = captureEditModeInTextSizes("light")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun editModeInTextSizesOnAPhoneWithLargeTextDark() = captureEditModeInTextSizes("dark", "_large_text_pt")

    @Test
    @Config(qualifiers = "+pt-rBR-w360dp-h731dp", fontScale = 2f)
    fun editModeInTextSizesOnAPhoneWithLargeTextLight() = captureEditModeInTextSizes("light", "_large_text_pt")

    private companion object {
        const val TASK = "Pagar a conta de luz"
        const val PROGRESS_UNREADABLE = "The progress could not be read."
        val TITLES = listOf(
            "Memórias de um coração à toa",
            "Dom Casmurro",
            "O capitão que atravessou os sete mares",
            "Quincas Borba",
            "O Cortiço",
            "Iracema",
            "Helena",
            "Lucíola"
        )
    }
}
