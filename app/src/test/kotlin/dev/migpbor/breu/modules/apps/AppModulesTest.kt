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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.edit.ModuleSettingsForm
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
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
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.brightParts
import dev.migpbor.breu.ui.theme.thatCanClose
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
            app.librarySource,
            app.ownOrderSource,
            KoreaderApp(context),
            app.gestureTipsSource,
            app.tasksSource,
            ReminderPermissions(context, app.permissionSource),
            CalendarSource(context, UiTestSources.dispatcher),
            app.permissionSource
        )
    }

    private fun show(
        vararg moduleIds: String = arrayOf(ModuleIds.APP_LIST),
        style: AppStyle = AppStyle.ColorIcons,
        darkTheme: Boolean = true,
        context: Context = this.context,
        pages: Int = 1,
        closed: Boolean = false,
        theme: Theme = if (closed) AllClosed.theme else DefaultTheme
    ) {
        val settings = ModuleSettings().with(AppStyle.setting, style.id)
        val first = Page("1", modules = moduleIds.map { ModuleInstance(it, it, settings) })
        val layout = Layout(pages = listOf(first) + (2..pages).map { Page("$it") })
        val registry = modules(context).let { all ->
            // Only the app list stays as it is.
            if (closed) {
                ModuleRegistry(
                    all.modules.map {
                        if (it.id ==
                            ModuleIds.APP_LIST
                        ) {
                            it
                        } else {
                            it.thatCanClose()
                        }
                    }
                )
            } else {
                all
            }
        }
        compose.setContent {
            BreuTheme(
                darkTheme = darkTheme,
                theme = theme,
                registry = AllClosed.registry
            ) { NavigationHost(layout, registry, null, {}, {}, {}, {}) }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun capture(name: String) = compose.captureScreen(name)

    private fun captureStyle(style: AppStyle, darkTheme: Boolean) {
        val theme = if (darkTheme) "dark" else "light"
        installApps()
        show(style = style, darkTheme = darkTheme)
        waitFor("Notas")
        if (style == AppStyle.GrayDots) assertFalse(showsColor())
        capture("app_list_${style.id}_$theme")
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
                    ModuleSettingsForm(PlacedModule(instance, module), onSetUp = {
                    }, onResize = {}, onMove = null) { change ->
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
        assertBothDotsOffered(ModuleIds.APP_LIST, "Text with a colored marker", "Text with a gray marker")

    @Test
    fun favoritesOfferBothDots() =
        assertBothDotsOffered("favorites", "Text with a colored marker", "Text with a gray marker")

    @Test
    @Config(qualifiers = "+pt")
    fun appListOffersBothDotsInPortuguese() =
        assertBothDotsOffered(ModuleIds.APP_LIST, "Texto com marca colorida", "Texto com marca cinza")

    @Test
    @Config(qualifiers = "+pt")
    fun favoritesOfferBothDotsInPortuguese() =
        assertBothDotsOffered("favorites", "Texto com marca colorida", "Texto com marca cinza")

    /** Both modules lead to the same value, which is not in the settings of either. */
    private fun assertEveryMarkerOffered(moduleId: String, name: String, labels: List<String>) {
        val marked = ModuleSettings().with(AppStyle.setting, AppStyle.Dots.id)
        val pages = listOf(Page("1", modules = listOf(ModuleInstance(moduleId, moduleId, marked))))
        var layout by mutableStateOf(Layout(pages = pages))
        compose.setContent {
            BreuTheme(appMarker = AppMarkerChoice.chosenIn(layout)) {
                EditScreen(
                    layout = layout,
                    registry = modules(),
                    pageId = "1",
                    saveFailures = 0,
                    layoutWasReset = false,
                    onDismissReset = {},
                    onChange = { change, _ -> layout = change(layout) },
                    onRemoveModule = { _, _ -> },
                    onRequestPermissions = {},
                    onSetUp = {},
                    onOpenSettings = {},
                    onClose = {},
                    openModuleId = moduleId
                )
            }
        }
        compose.onNodeWithText(name).performScrollTo().performClick()
        compose.onNodeWithText(labels.first()).assertIsSelected()
        val chosen = (labels.drop(1) + labels.first()).map { label ->
            compose.onNodeWithText(label).performScrollTo().performClick()
            compose.onNodeWithText(label).assertIsSelected()
            compose.runOnIdle { AppMarkerChoice.chosenIn(layout) }
        }
        assertEquals(listOf("slit", "beam", "diamond", "square", "dot", null), chosen)
        assertEquals("The marker is not in the settings of one module", pages, layout.pages)
    }

    private val markers = listOf("The one of the theme", "Slit", "Beam", "Diamond", "Square", "Dot")

    @Test
    fun appListOffersEveryMarker() = assertEveryMarkerOffered(ModuleIds.APP_LIST, "Marker", markers)

    @Test
    fun favoritesOfferEveryMarker() = assertEveryMarkerOffered(ModuleIds.FAVORITES, "Marker", markers)

    @Test
    @Config(qualifiers = "+pt")
    fun appListOffersEveryMarkerInPortuguese() = assertEveryMarkerOffered(
        ModuleIds.APP_LIST,
        "Marca",
        listOf("A do tema", "Fresta", "Facho", "Losango", "Quadrado", "Ponto")
    )

    /** At the top, in the middle and at the end of a list that scrolls. */
    private fun captureFocus(theme: String) {
        installApps()
        val more = List(24) { app("Livro ${it + 10}") }
        more.forEach { installApp(it, icon(0xFF3949AB.toInt(), Color.WHITE)) }
        runBlocking { more.forEach { icons.icon(it) } }
        show(darkTheme = theme == "dark")
        waitFor("Agenda")
        val list = compose.onNode(hasScrollToIndexAction())
        val places = listOf("top" to 0, "middle" to 8, "end" to 29).map { (name, item) ->
            list.performScrollToIndex(item)
            capture("app_list_focus_${name}_$theme")
            if (theme == "dark") compose.screenImage().brightParts(density = 2).single().first else 0
        }
        if (theme == "dark") assertTrue("$places", places[0] == 0 && places[1] in 400..900 && places[2] > 1200)
    }

    @Test
    fun focusDark() = captureFocus("dark")

    @Test
    fun focusLight() = captureFocus("light")

    /** The module is cut at its left edge, where the marker is. */
    private fun captureFocusInReticula(theme: String) {
        installApps()
        show(style = AppStyle.Dots, darkTheme = theme == "dark", theme = Reticula)
        waitFor("Notas")
        val row = compose.onNodeWithText("Agenda").fetchSemanticsNode().boundsInRoot
        val image = compose.screenImage()
        val background = image.getPixel(0, row.center.y.toInt())
        // 28 dp, which is less than from there to the name.
        val drawn = (0 until row.left.toInt() + 56).flatMap { x ->
            (row.top.toInt() until row.bottom.toInt()).filter { image.getPixel(x, it) != background }.map { x to it }
        }
        image.recycle()
        fun length(of: List<Int>) = of.max() - of.min() + 1
        assertEquals("Round", length(drawn.map { it.second }), length(drawn.map { it.first }))
        capture("reticula_app_list_focus_$theme")
    }

    @Test
    fun theMarkerInFocusIsWholeInReticulaDark() = captureFocusInReticula("dark")

    @Test
    fun theMarkerInFocusIsWholeInReticulaLight() = captureFocusInReticula("light")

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

    /** The favorites are above the list, and both have the two apps. */
    private fun captureSameName(name: String, theme: String) {
        installApps()
        val twins = listOf("com.azure.authenticator", "com.google.android.apps.authenticator2")
            .map { App(it, "$it.Main", "Authenticator") }
        twins.forEach { installApp(it, icon(0xFF3949AB.toInt(), Color.WHITE)) }
        val pins = twins.joinToString {
            """{"type":"app","pin":{"packageName":"${it.packageName}","activityName":"${it.activityName}"}}"""
        }
        File(folder.root, "favorites.json").writeText("""{"version":2,"entries":[$pins]}""")
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitForCount("Azure", 2)
        waitForCount("Google", 2)
        capture("same_name_${name}_$theme")

        compose.onAllNodesWithText("Google").onFirst().performClick()
        assertEquals(twins[1].packageName, shadowOf(context).nextStartedActivity.component?.packageName)
    }

    @Test
    fun sameNameDark() = captureSameName("normal", "dark")

    @Test
    fun sameNameLight() = captureSameName("normal", "light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun sameNameWithLargeTextDark() = captureSameName("large_text_pt", "dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun sameNameWithLargeTextLight() = captureSameName("large_text_pt", "light")

    private val pageWithFavorites = arrayOf("favorites", ModuleIds.APP_LIST)

    /** Holds [label] in the app list, which is always the last place it shows, and chooses [item]. */
    private fun choose(item: String, label: String) {
        compose.onAllNodesWithText(label).onLast().performTouchInput { longClick() }
        compose.chooseInMenu(item)
        assertFalse(compose.isMenuOpen())
    }

    private fun add(label: String) = choose("Add to favorites", label)

    private fun removeFavorite(label: String) {
        compose.onAllNodesWithText(label).onFirst().performTouchInput { longClick() }
        compose.chooseInMenu("Remove from favorites")
    }

    private fun waitForCount(label: String, count: Int) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(label).fetchSemanticsNodes().size == count
    }

    private fun pin(label: String) {
        add(label)
        waitForCount(label, 2)
    }

    private fun top(label: String) = compose.onAllNodesWithText(label).onFirst().fetchSemanticsNode().positionInRoot.y

    /** From left to right and then down, as the favorites are read. */
    private fun assertBefore(first: String, second: String) {
        val (a, b) = listOf(first, second)
            .map { compose.onAllNodesWithText(it).onFirst().fetchSemanticsNode().positionInRoot }
        assertTrue("$first at $a, $second at $b", a.y < b.y || (a.y == b.y && a.x < b.x))
    }

    private fun captureFavorites(theme: String) {
        installApps()
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitFor("Touch and hold an app and choose “Add to favorites”.")
        waitFor("Notas")
        capture("favorites_empty_$theme")

        pin("Notas")
        pin("Banco")
        assertBefore("Notas", "Banco")
        assertTrue(top("Banco") < top("Agenda"))
        compose.onNodeWithText("Touch and hold an app and choose “Add to favorites”.").assertDoesNotExist()
        capture("favorites_$theme")
    }

    @Test
    fun theMenuAddsInOrderDark() = captureFavorites("dark")

    @Test
    fun theMenuAddsInOrderLight() = captureFavorites("light")

    /** Two pages, so that the dots are in the picture. */
    private fun captureLargeText(theme: String) {
        installApps()
        installApp(app("Configurações do sistema"), icon(Color.WHITE, Color.BLACK))
        show(*pageWithFavorites, darkTheme = theme == "dark", pages = 2)
        waitFor("Toque e segure um app e escolha “Adicionar aos favoritos”.")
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

    /** The clock at full width, the favorites and the app list side by side. */
    private fun captureWidths(name: String, theme: String) {
        installApps()
        val half = ModuleWidth.Half
        val sizes = listOf(
            "clock" to ModuleSize(6),
            "favorites" to ModuleSize(15, half),
            ModuleIds.APP_LIST to ModuleSize(15, half)
        )
        val page = Page("1", modules = sizes.map { (id, size) -> ModuleInstance(id, id, size = size) })
        val registry = modules()
        compose.setContent {
            BreuTheme(darkTheme = theme == "dark") {
                NavigationHost(Layout(pages = listOf(page, Page("2"))), registry, null, {}, {}, {}, {})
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

    /** Only whole rows, and nothing scrolls. */
    @Test
    fun favoritesShowAsManyAsFit() {
        installApps()
        show("favorites", ModuleIds.APP_LIST)
        waitFor("Notas")
        listOf("Notas", "Mapas", "Banco").forEach(::pin)
        add("Agenda")
        compose.waitForIdle()
        // The fourth one is only in the list, with its star.
        compose.onAllNodesWithText("Agenda").onLast().assertIsDisplayed()
        compose.onAllNodes(hasScrollToIndexAction()).assertCountEquals(1)
        assertBefore("Mapas", "Banco")
    }

    private fun captureUnreadableFavorites(theme: String) {
        installApps()
        // A folder in place of the file cannot be read.
        folder.newFolder("favorites.json")
        show(*pageWithFavorites, darkTheme = theme == "dark")
        waitFor("The favorites could not be read. Tap to choose them again.")
        waitFor("Notas")
        capture("favorites_error_$theme")
    }

    @Test
    fun unreadableFavoritesDoNotBlockTheListDark() = captureUnreadableFavorites("dark")

    @Test
    fun unreadableFavoritesDoNotBlockTheListLight() = captureUnreadableFavorites("light")

    /** An app that is pinned and also in a folder counts once, and one that is not installed does not count. */
    private fun saveFavorites() {
        fun pin(label: String) = """{"packageName":"com.$label","activityName":"com.$label.Main"}"""
        File(folder.root, "favorites.json").writeText(
            """{"version":2,"entries":[{"type":"app","pin":${pin("Notas")}},""" +
                """{"type":"folder","id":"day","name":"Dia","apps":[${pin("Notas")},${pin("Banco")},""" +
                """${pin("Gone")}]},{"type":"app","pin":${pin("Mapas")}}]}"""
        )
    }

    private fun captureClosedFavorites(name: String, line: String, theme: String) {
        installApps()
        show(*pageWithFavorites, darkTheme = theme == "dark", closed = true)
        waitFor(line)
        waitFor("Agenda")
        capture("favorites_closed${name}_$theme")
    }

    private fun captureClosedWithApps(theme: String) {
        saveFavorites()
        captureClosedFavorites("", "3 apps", theme)
    }

    @Test
    fun closedFavoritesDark() = captureClosedWithApps("dark")

    @Test
    fun closedFavoritesLight() = captureClosedWithApps("light")

    @Test
    fun closedEmptyFavoritesDark() =
        captureClosedFavorites("_empty", "Touch and hold an app and choose “Add to favorites”.", "dark")

    @Test
    fun closedEmptyFavoritesLight() =
        captureClosedFavorites("_empty", "Touch and hold an app and choose “Add to favorites”.", "light")

    private fun captureClosedUnreadableFavorites(theme: String) {
        folder.newFolder("favorites.json")
        captureClosedFavorites("_error", "The favorites could not be read. Tap to choose them again.", theme)
    }

    @Test
    fun closedUnreadableFavoritesDark() = captureClosedUnreadableFavorites("dark")

    @Test
    fun closedUnreadableFavoritesLight() = captureClosedUnreadableFavorites("light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun closedFavoritesWithLargeTextDark() =
        captureClosedFavorites("_large_text_pt", "Toque e segure um app e escolha “Adicionar aos favoritos”.", "dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun closedFavoritesWithLargeTextLight() =
        captureClosedFavorites("_large_text_pt", "Toque e segure um app e escolha “Adicionar aos favoritos”.", "light")

    @Test
    fun theListsNeverCloseAndOnlyTheCurrentBookAsksToStartOpen() {
        val modules = modules().modules
        assertEquals(
            setOf(ModuleIds.APP_LIST, ModuleIds.FAVORITES, "library"),
            modules.filter { it.neverCloses }.map { it.id }.toSet()
        )
        assertEquals(listOf("current_book"), modules.filter { it.asksToStartOpen }.map { it.id })
    }

    @Test
    fun damagedFavoritesAreReportedUntilTheNextPin() {
        installApps()
        File(folder.root, "favorites.json").writeText("""{"pins":[{"packa""")
        show(*pageWithFavorites)
        waitFor("The favorites could not be read. Tap to choose them again.")
        waitFor("Notas")

        pin("Notas")
        compose.onNodeWithText("The favorites could not be read. Tap to choose them again.").assertDoesNotExist()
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

        add("Banco")
        waitForCount(SAVE_FAILED, 1)
        assertTrue(top("Notas") < top(SAVE_FAILED))
        assertTrue(top(SAVE_FAILED) < top("Agenda"))
        waitForCount("Banco", 1)
        capture("favorites_save_failed_$theme")

        // The line moves to the list that was changed last. There is nothing to undo.
        removeFavorite("Notas")
        compose.waitUntil(timeoutMillis = 5_000) { top(SAVE_FAILED) < top("Notas") }
        compose.onNodeWithText("Undo").assertDoesNotExist()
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
    fun aPinnedAppWithANewEntryStaysOnceAndIsRemovedAtOnce() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Notas")
        pin("Notas")
        pin("Banco")

        val renamed = App("com.Notas", "com.Notas.Alternative", "Notas 2")
        updateApp(renamed)
        waitForCount("Notas 2", 2)
        assertBefore("Notas 2", "Banco")

        choose("Remove from favorites", "Notas 2")
        waitForCount("Notas 2", 1)
        waitForCount("Banco", 2)
    }

    @Test
    fun theMenuRemovesFromTheListAndFromTheFavorites() {
        installApps()
        show(*pageWithFavorites)
        waitFor("Agenda")
        pin("Agenda")
        pin("Banco")

        choose("Remove from favorites", "Agenda")
        waitForCount("Agenda", 1)

        removeFavorite("Banco")
        waitForCount("Banco", 1)
        compose.onNodeWithText("Touch and hold an app and choose “Add to favorites”.").assertIsDisplayed()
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
    fun styleShowsTheBatteryNoteAndStartsInColor() {
        assertTrue(AppStyle.setting.batteryImpact)
        assertEquals(AppStyle.ColorIcons, AppStyle.of(ModuleSettings()[AppStyle.setting]))
    }

    private companion object {
        const val SAVE_FAILED = "The change could not be saved. Try again."
    }
}
