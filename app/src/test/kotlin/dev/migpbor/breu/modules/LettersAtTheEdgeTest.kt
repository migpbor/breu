package dev.migpbor.breu.modules

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.PAGE_ROWS
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.FolderUse
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.folders.STORAGE
import dev.migpbor.breu.data.folders.save
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.koreader.installKoreader
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.MadeUpBook
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.library.add
import dev.migpbor.breu.data.library.opened
import dev.migpbor.breu.data.widgets.Widget
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.modules.apps.AlphabetIndex
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.FavoritesModule
import dev.migpbor.breu.modules.reading.LibraryModule
import dev.migpbor.breu.modules.widget.FakeWidgetHost
import dev.migpbor.breu.modules.widget.WidgetModule
import dev.migpbor.breu.modules.widget.WidgetSetup
import dev.migpbor.breu.modules.widget.installWidget
import dev.migpbor.breu.ui.theme.BreuTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A finger at the very edge, over the modules that keep touches for themselves, on top of the real sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi", shadows = [FakeWidgetHost::class])
class LettersAtTheEdgeTest {
    @get:Rule(order = 0)
    val temporary = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val installed = ('A'..'Z').map { App("com.app$it", "com.app$it.Main", "$it app") }
    private lateinit var index: AlphabetIndex
    private lateinit var registry: ModuleRegistry
    private lateinit var widget: ModuleInstance
    private var pageId by mutableStateOf<String?>(null)
    private var open by mutableStateOf(false)
    private var searches = 0
    private val shown = mutableListOf<String>()

    @Before
    fun setUp() {
        FakeWidgetHost.reset()
        installed.forEach { installApp(it, ColorDrawable(Color.GRAY)) }
        app.installKoreader()
        val apps = AppsSource(app, UiTestSources.scope())
        val icons = AppIconSource(app, UiTestSources.dispatcher)
        val favorites = FavoritesSource(apps, File(temporary.root, "favorites.json"), UiTestSources.scope())
        val widgets = WidgetSource(app, UiTestSources.dispatcher)
        val widgetModule = WidgetModule(widgets)
        index = AlphabetIndex(apps, icons, favorites)
        registry = ModuleRegistry(
            listOf(
                widgetModule,
                FavoritesModule(apps, icons, favorites),
                AppListModule(apps, icons, favorites),
                library()
            )
        )
        shadowOf(AppWidgetManager.getInstance(app)).setAllowedToBindAppWidgets(true)
        installWidget("com.example", "App", "Inbox", Color.GRAY)
        val id = (widgets.reserve() as DataResult.Ok).value
        assertEquals(DataResult.Ok(true), widgets.bind(id, Widget("com.example/com.example.Widget", "Inbox", "App")))
        widget = ModuleInstance(
            "widget",
            widgetModule.id,
            ModuleSettings().with(WidgetSetup.widgetId, id.toString()),
            ModuleSize(12)
        )
    }

    /** With more books than the screen has room for. */
    private fun library(): LibraryModule {
        val phone = FakePhone.setUp(temporary.newFolder("storage"))
        phone.createKoreader()
        val books = (1..30).map { MadeUpBook("Book $it", color = null) }
        books.forEach(phone::add)
        phone.opened(books.first())
        val folders = FoldersSource(app, File(temporary.root, "folders.json"), File(STORAGE), UiTestSources.scope())
        val epubs = EpubSource(app, File(temporary.root, "cache"), UiTestSources.dispatcher)
        val koreader = KoreaderBooksSource(app, folders, epubs, UiTestSources.dispatcher)
        val cache = File(temporary.root, "library")
        runBlocking {
            val chosen = Folders(phone.pick("koreader"), listOf(phone.pick("Books")))
            folders.keep(chosen.koreader, FolderUse.Koreader)
            folders.keep(chosen.books.single(), FolderUse.Books)
            assertEquals(DataResult.Ok(Unit), folders.save(chosen))
        }
        val source = LibrarySource(app, folders, koreader, epubs, cache, UiTestSources.dispatcher)
        val order = OwnOrderSource(File(cache, "library_order.json"), UiTestSources.scope())
        return LibraryModule(folders, source, order, KoreaderApp(app))
    }

    /** The first page has a widget above a stack that begins with the app list, and the second one the library. */
    private fun show(edge: IndexEdge) {
        val rest = ModuleSize(PAGE_ROWS - 12)
        val first = listOf(
            widget,
            ModuleInstance("list", "app_list", size = rest, stack = "s"),
            ModuleInstance("favorites", "favorites", size = rest, stack = "s")
        )
        val second = listOf(ModuleInstance("library", "library", size = ModuleSize(PAGE_ROWS)))
        val layout = Layout(pages = listOf(Page("first", modules = first), Page("second", modules = second)))
        compose.setContent {
            BreuTheme(darkTheme = true) {
                index.Around(
                    edge,
                    NavigationStyle.Pages,
                    AppStyle.ColorIcons,
                    open,
                    onOpen = { open = true }
                ) { strip ->
                    NavigationHost(
                        layout = layout,
                        registry = registry,
                        pageId = pageId,
                        onPageChange = { pageId = it },
                        onEdit = {},
                        onSetUp = {},
                        onSearch = { searches++ },
                        strip = strip,
                        onShow = { shown += it }
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** 0 is navigation by buttons. */
    private fun backGesture(pixels: Int) {
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(pixels, 0, pixels, 0))
                .build()
            compose.activity.window.decorView.dispatchApplyWindowInsets(checkNotNull(insets.toWindowInsets()))
        }
        compose.waitForIdle()
    }

    private fun everySlideOpensTheLetters(edge: IndexEdge, page: String, content: String) {
        pageId = page
        show(edge)
        for (gesture in listOf(0, 60)) {
            backGesture(gesture)
            for (dp in listOf(0, 1, 4, 12)) {
                for (start in listOf(0.2f, 0.5f, 0.85f)) {
                    for (way in listOf(-1, 1)) {
                        val case = "$edge, $dp dp, from $start, $way, back gesture of $gesture"
                        assertTrue("$case: the page is there", compose.onNodeWithText(content).isDisplayed())
                        compose.onRoot().performTouchInput {
                            val x = if (edge ==
                                IndexEdge.Right
                            ) {
                                width - 1f - dp.toFloat() * density
                            } else {
                                dp.toFloat() * density
                            }
                            down(Offset(x, height * start))
                            repeat(12) { moveBy(Offset(0f, way * 15f)) }
                        }
                        compose.waitForIdle()
                        assertTrue(case, open)
                        val letter = compose.onNodeWithTag("letter beside the finger")
                        assertTrue("$case: the letters have the finger", letter.isDisplayed())
                        compose.onRoot().performTouchInput { up() }
                        compose.waitForIdle()
                        assertEquals(case, Triple(0, page, emptyList<String>()), Triple(searches, pageId, shown))
                        compose.runOnIdle { open = false }
                        compose.waitForIdle()
                    }
                }
            }
        }
    }

    @Test
    fun rightOverAWidgetAndAStack() = everySlideOpensTheLetters(IndexEdge.Right, "first", "A app")

    @Test
    fun leftOverAWidgetAndAStack() = everySlideOpensTheLetters(IndexEdge.Left, "first", "A app")

    @Test
    fun rightOverTheLibrary() = everySlideOpensTheLetters(IndexEdge.Right, "second", "Book 1")

    @Test
    fun leftOverTheLibrary() = everySlideOpensTheLetters(IndexEdge.Left, "second", "Book 1")

    /** Its views are not in the tree of Compose. */
    private fun widgetPlace(): Rect {
        val view = FakeWidgetHost.views.values.single()
        val place = IntArray(2).also(view::getLocationInWindow)
        return Rect(Offset(place[0].toFloat(), place[1].toFloat()), Size(view.width.toFloat(), view.height.toFloat()))
    }

    /** The widget goes under the letters, up to the margin of the page. */
    @Test
    fun aTapOnTheEdgeReachesTheWidget() {
        show(IndexEdge.Right)
        backGesture(60)
        val row = widgetPlace()
        compose.onRoot().performTouchInput {
            down(Offset(row.right - 4, row.center.y))
            up()
        }
        compose.waitForIdle()
        assertFalse(open)
        assertEquals("Inbox", shadowOf(app).nextStartedActivity.action)
    }

    /** Neither the widget nor the page takes a finger that stays there for a long press. */
    @Test
    fun aHoldOnTheEdgeOpensTheLettersAndNothingElse() {
        show(IndexEdge.Right)
        backGesture(60)
        val row = widgetPlace()
        for (place in listOf(Offset(row.right - 4, row.center.y), Offset(719f, 600f))) {
            compose.onRoot().performTouchInput {
                down(place)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
                move()
            }
            compose.waitForIdle()
            assertTrue(open)
            compose.onRoot().performTouchInput { up() }
            compose.waitForIdle()
            assertEquals(null, shadowOf(app).nextStartedActivity)
            compose.onNodeWithText("Edit page").assertDoesNotExist()
            compose.runOnIdle { open = false }
            compose.waitForIdle()
        }
    }
}
