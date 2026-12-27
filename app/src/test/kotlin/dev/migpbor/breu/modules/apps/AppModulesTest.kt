package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.ModuleSettingsForm
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.appModules
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.disableApp
import dev.migpbor.breu.data.apps.enableApp
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.updateApp
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuTheme
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The two modules on a real page, on top of the real data sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class AppModulesTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** Always 21:41 where the test runs, so that no screenshot changes with the time. */
    private val now = LocalDateTime.of(2026, 12, 26, 21, 41).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val icons = AppIconSource(context, UiTestSources.dispatcher)

    /** A colored mark on a background. The first is black and white, the last almost as dark as the theme. */
    private val installed = listOf(
        app("Agenda") to icon(Color.WHITE, Color.BLACK),
        app("Água") to icon(Color.WHITE, 0xFF1E88E5.toInt()),
        app("Banco") to icon(0xFFFFB300.toInt(), Color.WHITE),
        app("Câmera") to icon(0xFF43A047.toInt(), Color.WHITE),
        app("Mapas") to icon(0xFFE53935.toInt(), Color.WHITE),
        app("Notas") to icon(0xFF000040.toInt(), Color.WHITE)
    )

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    private fun icon(background: Int, mark: Int) = LayerDrawable(
        arrayOf(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(background)
            },
            ColorDrawable(mark)
        )
    ).apply { setLayerInset(1, 32, 32, 32, 32) }

    /** Reads the icons first, so that no screenshot depends on how long that takes. */
    private fun installApps() {
        installed.forEach { (app, icon) -> installApp(app, icon) }
        runBlocking {
            installed.forEach { (app, _) ->
                icons.icon(app)
                icons.mainColor(app)
            }
        }
    }

    private fun modules(context: Context = this.context): ModuleRegistry {
        val scope = UiTestSources.scope()
        val apps = AppsSource(context, scope)
        val favorites = FavoritesSource(apps, File(folder.root, "favorites.json"), scope)
        val app = ApplicationProvider.getApplicationContext<BreuApplication>()
        return appModules(
            apps,
            icons,
            favorites,
            ClockSource(context) { now },
            WidgetSource(context, UiTestSources.dispatcher),
            app.foldersSource,
            app.koreaderBooksSource,
            KoreaderApp(context)
        )
    }

    private fun show(
        vararg moduleIds: String = arrayOf(AppAccess.APP_SEARCH, AppAccess.APP_LIST),
        style: AppStyle = AppStyle.ColorIcons,
        darkTheme: Boolean = true,
        context: Context = this.context,
        pages: Int = 1
    ) {
        val settings = ModuleSettings().with(AppStyle.setting, style.id)
        val first = Page("1", modules = moduleIds.map { ModuleInstance(it, it, settings) })
        val layout = Layout(pages = listOf(first) + (2..pages).map { Page("$it") })
        val registry = modules(context)
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) { NavigationHost(layout, registry, null, {}, {}, {}) }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private val searchField
        get() = compose.onNodeWithContentDescription("Search apps")

    private fun assertShown(vararg labels: String) = installed.forEach { (app, _) ->
        compose.onNodeWithText(app.label).run { if (app.label in labels) assertIsDisplayed() else assertDoesNotExist() }
    }

    private fun capture(name: String) = compose.captureScreen(name)

    private fun captureStyle(style: AppStyle, darkTheme: Boolean) {
        val theme = if (darkTheme) "dark" else "light"
        installApps()
        show(style = style, darkTheme = darkTheme)
        waitFor("Notas")
        if (style == AppStyle.GrayDots) assertFalse(showsColor())
        capture("app_list_${style.id}_$theme")

        // Enter takes the focus away, so the cursor is not in the picture.
        searchField.performTextInput("AG")
        searchField.performImeAction()
        assertShown("Agenda", "Água")
        if (style == AppStyle.GrayDots) assertFalse(showsColor())
        capture("app_list_${style.id}_search_$theme")
    }

    @Test
    fun colorIconsDark() = captureStyle(AppStyle.ColorIcons, darkTheme = true)

    @Test
    fun colorIconsLight() = captureStyle(AppStyle.ColorIcons, darkTheme = false)

    @Test
    fun grayIconsDark() = captureStyle(AppStyle.GrayIcons, darkTheme = true)

    @Test
    fun grayIconsLight() = captureStyle(AppStyle.GrayIcons, darkTheme = false)

    @Test
    fun textOnlyDark() = captureStyle(AppStyle.TextOnly, darkTheme = true)

    @Test
    fun textOnlyLight() = captureStyle(AppStyle.TextOnly, darkTheme = false)

    @Test
    fun dotsDark() = captureStyle(AppStyle.Dots, darkTheme = true)

    @Test
    fun dotsLight() = captureStyle(AppStyle.Dots, darkTheme = false)

    @Test
    fun grayDotsDark() = captureStyle(AppStyle.GrayDots, darkTheme = true)

    @Test
    fun grayDotsLight() = captureStyle(AppStyle.GrayDots, darkTheme = false)

    private fun showsColor(): Boolean = pixels().any { pixel ->
        Color.red(pixel) != Color.green(pixel) || Color.green(pixel) != Color.blue(pixel)
    }

    private fun captureDotFavorites(style: AppStyle, darkTheme: Boolean) {
        installApps()
        show(*pageWithFavorites, style = style, darkTheme = darkTheme)
        waitFor("Notas")
        pin("Mapas")
        pin("Banco")
        // The colored dots prove that the check can see color.
        assertEquals(style == AppStyle.Dots, showsColor())
        if (style == AppStyle.GrayDots) capture("favorites_gray_dots_${if (darkTheme) "dark" else "light"}")
    }

    @Test
    fun grayDotsHaveNoColorDark() = captureDotFavorites(AppStyle.GrayDots, darkTheme = true)

    @Test
    fun grayDotsHaveNoColorLight() = captureDotFavorites(AppStyle.GrayDots, darkTheme = false)

    @Test
    fun coloredDotsKeepTheirColor() = captureDotFavorites(AppStyle.Dots, darkTheme = true)

    private fun assertBothDotsOffered(moduleId: String, colored: String, gray: String) {
        val module = checkNotNull(modules().modules.find { it.id == moduleId })
        var instance by mutableStateOf(ModuleInstance(moduleId, moduleId))
        compose.setContent {
            BreuTheme {
                Column {
                    ModuleSettingsForm(PlacedModule(instance, module), onSetUp = {}, onMove = null) { change ->
                        instance = instance.copy(settings = change(instance.settings))
                    }
                }
            }
        }
        listOf(colored to AppStyle.Dots, gray to AppStyle.GrayDots).forEach { (label, style) ->
            compose.onNodeWithText(label).performClick()
            compose.onNodeWithText(label).assertIsSelected()
            assertEquals(style, compose.runOnIdle { AppStyle.of(instance.settings[AppStyle.setting]) })
        }
    }

    @Test
    fun appListOffersBothDots() =
        assertBothDotsOffered(AppAccess.APP_LIST, "Text with a colored dot", "Text with a gray dot")

    @Test
    fun favoritesOfferBothDots() = assertBothDotsOffered("favorites", "Text with a colored dot", "Text with a gray dot")

    @Test
    @Config(qualifiers = "+pt")
    fun appListOffersBothDotsInPortuguese() =
        assertBothDotsOffered(AppAccess.APP_LIST, "Texto com ponto colorido", "Texto com ponto cinza")

    @Test
    @Config(qualifiers = "+pt")
    fun favoritesOfferBothDotsInPortuguese() =
        assertBothDotsOffered("favorites", "Texto com ponto colorido", "Texto com ponto cinza")

    private fun captureNoApps(theme: String) {
        show(darkTheme = theme == "dark")
        waitFor("No apps to show.")
        capture("app_list_empty_$theme")
    }

    @Test
    fun noAppsDark() = captureNoApps("dark")

    @Test
    fun noAppsLight() = captureNoApps("light")

    private fun captureUnreadable(theme: String) {
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed") else null
        }
        show(darkTheme = theme == "dark", context = failing)
        waitFor("The apps could not be read.")
        capture("app_list_error_$theme")
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    private fun captureNoMatch(theme: String) {
        installApps()
        show(darkTheme = theme == "dark")
        waitFor("Agenda")
        searchField.performTextInput("xyz")
        searchField.performImeAction()
        compose.onNodeWithText("No app with this name.").assertIsDisplayed()
        capture("app_list_no_match_$theme")
    }

    @Test
    fun noMatchDark() = captureNoMatch("dark")

    @Test
    fun noMatchLight() = captureNoMatch("light")

    private fun captureSearchAlone(theme: String) {
        installApps()
        show(AppAccess.APP_SEARCH, darkTheme = theme == "dark")
        assertShown()
        searchField.performTextInput("ag")
        searchField.performImeAction()
        waitFor("Agenda")
        assertShown("Agenda", "Água")
        capture("app_search_alone_$theme")
    }

    @Test
    fun searchWithoutAListShowsItsOwnResultsDark() = captureSearchAlone("dark")

    @Test
    fun searchWithoutAListShowsItsOwnResultsLight() = captureSearchAlone("light")

    @Test
    fun typingFiltersIgnoringCaseAndAccents() {
        installApps()
        show()
        waitFor("Agenda")
        listOf("agua" to "Água", "CAMERA" to "Câmera", "bánco" to "Banco").forEach { (query, label) ->
            searchField.performTextReplacement(query)
            assertShown(label)
        }
        searchField.performTextReplacement("")
        assertShown(*installed.map { it.first.label }.toTypedArray())
    }

    @Test
    fun aSearchStartsFromTheTopOfTheList() {
        installApps()
        (1..40).forEach { installApp(app("Zoom $it")) }
        show(style = AppStyle.TextOnly)
        waitFor("Agenda")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(45)
        compose.onNodeWithText("Agenda").assertDoesNotExist()

        searchField.performTextInput("o")
        compose.onNodeWithText("Banco").assertIsDisplayed()
    }

    @Test
    fun tapOpensTheApp() {
        installApps()
        show()
        waitFor("Agenda")
        compose.onNodeWithText("Câmera").performClick()

        val expected = ComponentName("com.Câmera", "com.Câmera.Main")
        assertEquals(expected, shadowOf(context).nextStartedActivity.component)
    }

    @Test
    fun appThatIsGoneDoesNotCrash() {
        installApps()
        shadowOf(context).checkActivities(true)
        show()
        waitFor("Agenda")
        compose.onNodeWithText("Agenda").performClick()
        compose.onNodeWithText("Agenda").assertIsDisplayed()
    }

    private fun pixels(): IntArray {
        val image = compose.screenImage()
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        image.recycle()
        return pixels
    }

    private fun waitForColor(color: Int) = compose.waitUntil(timeoutMillis = 5_000) { color in pixels() }

    @Test
    fun anUpdatedAppShowsItsNewIcon() {
        val clock = app("Clock")
        installApp(clock, ColorDrawable(Color.RED))
        show()
        waitForColor(Color.RED)

        updateApp(clock.copy(apkPath = "/data/app/second/base.apk"), ColorDrawable(Color.BLUE))
        waitForColor(Color.BLUE)
    }

    @Test
    fun aDisabledAppGoesAwayAndComesBackWhenEnabled() {
        installApps()
        show()
        waitFor("Banco")

        disableApp(app("Banco"))
        waitForCount("Banco", 0)
        compose.onNodeWithText("Agenda").assertIsDisplayed()

        enableApp(app("Banco"))
        waitFor("Banco")
    }

    private val pageWithFavorites = arrayOf(AppAccess.APP_SEARCH, "favorites", AppAccess.APP_LIST)

    /** Long-presses [label] in the app list, which is always the last place it shows. */
    private fun longPress(label: String) = compose.onAllNodesWithText(label).onLast().performTouchInput { longClick() }

    private fun waitForCount(label: String, count: Int) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(label).fetchSemanticsNodes().size == count
    }

    private fun pin(label: String) {
        longPress(label)
        waitForCount(label, 2)
    }

    private fun top(label: String) = compose.onAllNodesWithText(label).onFirst().fetchSemanticsNode().positionInRoot.y

    private fun captureFavorites(theme: String) {
        installApps()
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitFor("Touch and hold an app to pin it here.")
        waitFor("Notas")
        capture("favorites_empty_$theme")

        pin("Notas")
        pin("Banco")
        assertTrue(top("Notas") < top("Banco"))
        assertTrue(top("Banco") < top("Agenda"))
        compose.onNodeWithText("Touch and hold an app to pin it here.").assertDoesNotExist()
        capture("favorites_$theme")
    }

    @Test
    fun longPressPinsInOrderDark() = captureFavorites("dark")

    @Test
    fun longPressPinsInOrderLight() = captureFavorites("light")

    /** Two pages, so that the dots are in the picture. */
    private fun captureLargeText(theme: String) {
        installApps()
        installApp(app("Configurações do sistema"), icon(Color.WHITE, Color.BLACK))
        show(*pageWithFavorites, darkTheme = theme == "dark", pages = 2)
        waitFor("Toque e segure um app para fixá-lo aqui.")
        // The list is short with this text, so the last apps are not drawn.
        waitFor("Agenda")
        capture("page_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = captureLargeText("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = captureLargeText("light")

    /** The clock at full width, the favorites and the app list side by side, and the search below. */
    private fun captureWidths(name: String, theme: String) {
        installApps()
        val half = ModuleWidth.Half
        val sizes = listOf(
            "clock" to ModuleSize(2),
            "favorites" to ModuleSize(5, half),
            AppAccess.APP_LIST to ModuleSize(5, half),
            AppAccess.APP_SEARCH to ModuleSize(1)
        )
        val page = Page("1", modules = sizes.map { (id, size) -> ModuleInstance(id, id, size = size) })
        val registry = modules()
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark") {
                NavigationHost(Layout(pages = listOf(page, Page("2"))), registry, null, {}, {}, {})
            }
        }
        waitFor("Notas")
        pin("Mapas")
        pin("Banco")
        capture("page_full_and_half_${name}_$theme")
    }

    @Test
    fun fullAndHalfWidthDark() = captureWidths("normal", "dark")

    @Test
    fun fullAndHalfWidthLight() = captureWidths("normal", "light")

    @Test
    @Config(fontScale = 1.3f)
    fun fullAndHalfWidthWithLargeTextDark() = captureWidths("large_text", "dark")

    @Test
    @Config(fontScale = 1.3f)
    fun fullAndHalfWidthWithLargeTextLight() = captureWidths("large_text", "light")

    /** Halves would be too narrow, so each one takes its own line. */
    @Test
    @Config(fontScale = 2f)
    fun fullAndHalfWidthWithTheLargestTextDark() = captureWidths("largest_text", "dark")

    @Test
    @Config(fontScale = 2f)
    fun fullAndHalfWidthWithTheLargestTextLight() = captureWidths("largest_text", "light")

    /** The results need more room than the field has, wherever it is on the page. */
    @Test
    fun aSearchAtTheEndOfAPageHidesTheRestUntilItEnds() {
        installApps()
        show("clock", "favorites", AppAccess.APP_SEARCH)
        waitFor("Touch and hold an app to pin it here.")
        searchField.performTextInput("a")
        waitFor("Agenda")
        assertShown("Agenda", "Água", "Banco", "Câmera", "Mapas", "Notas")
        compose.onNodeWithText("Touch and hold an app to pin it here.").assertDoesNotExist()

        searchField.performTextReplacement("")
        waitFor("Touch and hold an app to pin it here.")
        assertShown()
    }

    /** Only whole rows, and nothing scrolls. */
    @Test
    fun favoritesShowAsManyAsFit() {
        installApps()
        show(AppAccess.APP_SEARCH, "favorites", AppAccess.APP_LIST)
        waitFor("Notas")
        listOf("Notas", "Mapas", "Banco").forEach(::pin)
        longPress("Agenda")
        compose.waitForIdle()
        // The fourth one is only in the list, with its star.
        compose.onAllNodesWithText("Agenda").onLast().assertIsDisplayed()
        compose.onAllNodes(hasScrollToIndexAction()).assertCountEquals(1)
        assertTrue(top("Banco") > top("Mapas"))
    }

    private fun captureUnreadableFavorites(theme: String) {
        installApps()
        // A folder in place of the file cannot be read.
        folder.newFolder("favorites.json")
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitFor("The favorites could not be read.")
        waitFor("Notas")
        capture("favorites_error_$theme")
    }

    @Test
    fun unreadableFavoritesDoNotBlockTheListDark() = captureUnreadableFavorites("dark")

    @Test
    fun unreadableFavoritesDoNotBlockTheListLight() = captureUnreadableFavorites("light")

    @Test
    fun damagedFavoritesAreReportedUntilTheNextPin() {
        installApps()
        File(folder.root, "favorites.json").writeText("""{"pins":[{"packa""")
        show(*pageWithFavorites)
        waitFor("The favorites could not be read.")
        waitFor("Notas")

        pin("Notas")
        compose.onNodeWithText("The favorites could not be read.").assertDoesNotExist()
    }

    /** A folder in place of the file that is written first. It has something in it, so it cannot be deleted. */
    private fun blockSaving() =
        File(folder.root, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }.writeText("")

    private fun captureFailedPin(theme: String) {
        installApps()
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitFor("Notas")
        pin("Notas")
        blockSaving()

        longPress("Banco")
        waitForCount(SAVE_FAILED, 1)
        assertTrue(top("Notas") < top(SAVE_FAILED))
        assertTrue(top(SAVE_FAILED) < top("Agenda"))
        waitForCount("Banco", 1)
        capture("favorites_save_failed_$theme")

        // The line moves to the list that was pressed last.
        compose.onAllNodesWithText("Notas").onFirst().performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { top(SAVE_FAILED) < top("Notas") }
        waitForCount(SAVE_FAILED, 1)
        waitForCount("Notas", 2)

        File(folder.root, "favorites.json.tmp").deleteRecursively()
        pin("Banco")
        waitForCount(SAVE_FAILED, 0)
    }

    @Test
    fun aPinThatCannotBeSavedShowsOneLineDark() = captureFailedPin("dark")

    @Test
    fun aPinThatCannotBeSavedShowsOneLineLight() = captureFailedPin("light")

    @Test
    fun aPinnedAppWithANewEntryStaysOnceAndOneLongPressUnpinsIt() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Notas")
        pin("Notas")
        pin("Banco")

        val renamed = App("com.Notas", "com.Notas.Alternative", "Notas 2")
        updateApp(renamed)
        waitForCount("Notas 2", 2)
        assertTrue(top("Notas 2") < top("Banco"))

        longPress("Notas 2")
        waitForCount("Notas 2", 1)
        waitForCount("Banco", 2)
    }

    @Test
    fun longPressUnpinsFromTheListAndFromTheFavorites() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Agenda")
        pin("Agenda")
        pin("Banco")

        longPress("Agenda")
        waitForCount("Agenda", 1)

        compose.onAllNodesWithText("Banco").onFirst().performTouchInput { longClick() }
        waitForCount("Banco", 1)
        compose.onNodeWithText("Touch and hold an app to pin it here.").assertIsDisplayed()
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun tapOnAFavoriteOpensTheApp() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Notas")
        pin("Notas")
        compose.onAllNodesWithText("Notas").onFirst().performClick()

        val expected = ComponentName("com.Notas", "com.Notas.Main")
        assertEquals(expected, shadowOf(context).nextStartedActivity.component)
    }

    @Test
    fun favoritesLeaveTheRoomToASearch() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Notas")
        pin("Notas")

        searchField.performTextInput("notas")
        waitForCount("Notas", 1)
        compose.onNodeWithContentDescription("Pinned", useUnmergedTree = true).assertIsDisplayed()

        searchField.performTextReplacement("")
        waitForCount("Notas", 2)
    }

    @Test
    fun styleShowsTheBatteryNoteAndStartsInColor() {
        assertTrue(AppStyle.setting.batteryImpact)
        assertEquals(AppStyle.ColorIcons, AppStyle.of(ModuleSettings()[AppStyle.setting]))
    }

    private companion object {
        const val SAVE_FAILED = "The change could not be saved."
    }
}
