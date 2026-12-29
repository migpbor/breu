package dev.migpbor.breu.modules.apps

import android.app.Application
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.nav.PressMenuHost
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.SuggestedAppsSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.search.WebSearchSource
import dev.migpbor.breu.data.search.installWebSearch
import dev.migpbor.breu.data.search.uninstallWebSearch
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.brightParts
import java.io.File
import kotlin.math.roundToInt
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

/** The search screen on top of the real data sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class AppSearchTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val icons = AppIconSource(context, UiTestSources.dispatcher)
    private lateinit var suggested: SuggestedAppsSource
    private lateinit var focus: FocusManager
    private var closes = 0
    private var settings = 0

    private val installed = listOf(
        app("Agenda") to 0xFF6D4C41.toInt(),
        app("Água") to 0xFF1E88E5.toInt(),
        app("Banco") to 0xFFFFB300.toInt(),
        app("Câmera") to 0xFF43A047.toInt(),
        app("Google Agenda") to 0xFFE53935.toInt(),
        app("Mapas") to 0xFF8E24AA.toInt(),
        app("Viagens") to 0xFF00ACC1.toInt()
    )

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    private fun icon(color: Int) = LayerDrawable(
        arrayOf(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            },
            ColorDrawable(Color.WHITE)
        )
    ).apply { setLayerInset(1, 32, 32, 32, 32) }

    /** Reads the icons first, so that no screenshot depends on how long that takes. */
    private fun installApps() {
        installed.forEach { (app, color) -> installApp(app, icon(color)) }
        runBlocking { installed.forEach { (app, _) -> icons.icon(app) } }
    }

    private fun show(
        style: AppStyle = AppStyle.ColorIcons,
        darkTheme: Boolean = true,
        context: Context = this.context,
        searchesWeb: Boolean = false,
        theme: Theme = DefaultTheme,
        prepare: suspend (SuggestedAppsSource) -> Unit = {}
    ): AppSearch {
        val scope = UiTestSources.scope()
        val apps = AppsSource(context, scope)
        val favorites = FavoritesSource(apps, File(folder.root, "favorites.json"), scope)
        suggested = SuggestedAppsSource(apps, favorites, File(folder.root, "suggested.json"), scope) { NOW }
        val web = WebSearchSource(this.context, File(folder.root, "web.json"), scope)
        runBlocking {
            prepare(suggested)
            if (searchesWeb) web.setEnabled(true)
        }
        val search = AppSearch(apps, icons, favorites, suggested, web)
        compose.setContent {
            focus = LocalFocusManager.current
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                PressMenuHost(onEditPage = {}, onOpenSettings = { settings++ }) {
                    search.Screen(style, onClose = { closes++ }, onOpenSettings = { settings++ })
                }
            }
        }
        return search
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private val field
        get() = compose.onNodeWithContentDescription("Search apps")

    /** The apps on screen, from top to bottom. */
    private fun shown(): List<String> = installed.map { it.first.label }
        .filter { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        .sortedBy { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }

    private fun opened(): ComponentName? = shadowOf(context).nextStartedActivity?.component

    private fun component(label: String) = app(label).run { ComponentName(packageName, activityName) }

    /** Without focus, so that the blinking cursor is not in the picture. */
    private fun capture(name: String, darkTheme: Boolean) {
        compose.runOnIdle { focus.clearFocus() }
        compose.captureScreen("search_${name}_${if (darkTheme) "dark" else "light"}")
    }

    private suspend fun SuggestedAppsSource.open(vararg labels: String) = labels.forEach { onOpened(app(it)).join() }

    private fun captureStates(darkTheme: Boolean) {
        installApps()
        show(darkTheme = darkTheme) { it.open("Agenda", "Banco", "Mapas", "Mapas") }
        waitFor("Mapas")
        assertEquals("Mapas", shown().first())
        assertEquals(setOf("Mapas", "Agenda", "Banco"), shown().toSet())
        capture("empty", darkTheme)

        field.performTextInput("ag")
        assertEquals(listOf("Agenda", "Água", "Google Agenda", "Viagens"), shown())
        capture("suggestions", darkTheme)

        field.performTextReplacement("xyz")
        compose.onNodeWithText("No app with this name.").assertIsDisplayed()
        capture("no_match", darkTheme)
    }

    /** "Água" and "Agenda" match as well, and "Google Agenda" worse, however much it is used. */
    @Test
    fun theAppThatIsUsedMoreComesFirstAndEnterOpensIt() {
        installApps()
        show { it.open("Google Agenda", "Google Agenda", "Google Agenda", "Agenda", "Água", "Água") }
        waitFor("Google Agenda")
        field.performTextInput("ag")
        waitFor("Viagens")
        assertEquals(listOf("Água", "Agenda", "Google Agenda", "Viagens"), shown())
        field.performImeAction()
        assertEquals(component("Água"), opened())
    }

    @Test
    fun withSuggestionsOffTheSearchKeepsTheOrderOfTheList() {
        installApps()
        show {
            it.open("Água", "Água")
            it.setEnabled(false)
        }
        field.performTextInput("ag")
        waitFor("Viagens")
        assertEquals(listOf("Agenda", "Água", "Google Agenda", "Viagens"), shown())
    }

    /** The search is no module and no list of slats, so it stays in the colors of the page. */
    private fun capturePersiana(darkTheme: Boolean) {
        installApps()
        show(darkTheme = darkTheme, theme = Persiana)
        field.performTextInput("ag")
        waitFor("Google Agenda")
        capture("persiana", darkTheme)
    }

    @Test
    fun persianaDark() = capturePersiana(darkTheme = true)

    @Test
    fun persianaLight() = capturePersiana(darkTheme = false)

    @Test
    fun statesDark() = captureStates(darkTheme = true)

    @Test
    fun statesLight() = captureStates(darkTheme = false)

    /** The page line is bright beside the field, and only while it has the focus. */
    private fun captureTyping(darkTheme: Boolean) {
        installApps()
        show(darkTheme = darkTheme)
        field.performTextInput("ag")
        waitFor("Google Agenda")
        field.assertIsFocused()
        // The cursor is on just after typing, and does not blink while the time stands still.
        compose.mainClock.autoAdvance = false
        compose.captureScreen("search_typing_${if (darkTheme) "dark" else "light"}")
        if (!darkTheme) return
        val place = field.fetchSemanticsNode().boundsInRoot
        val beside = place.top.roundToInt() until place.bottom.roundToInt()
        assertEquals(listOf(beside), compose.screenImage().brightParts(density = 2))
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { focus.clearFocus() }
        assertEquals(emptyList<IntRange>(), compose.screenImage().brightParts(density = 2))
    }

    @Test
    fun typingDark() = captureTyping(darkTheme = true)

    @Test
    fun typingLight() = captureTyping(darkTheme = false)

    private fun captureWithoutSuggestions(darkTheme: Boolean) {
        installApps()
        show(darkTheme = darkTheme) { it.setEnabled(false) }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), shown())
        capture("suggestions_off", darkTheme)
        field.performTextInput("ma")
        waitFor("Mapas")
    }

    @Test
    fun suggestionsOffDark() = captureWithoutSuggestions(darkTheme = true)

    @Test
    fun suggestionsOffLight() = captureWithoutSuggestions(darkTheme = false)

    private fun captureUnreadable(darkTheme: Boolean) {
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed") else null
        }
        show(darkTheme = darkTheme, context = failing)
        waitFor("The apps could not be read.")
        capture("error", darkTheme)
    }

    @Test
    fun unreadableDark() = captureUnreadable(darkTheme = true)

    @Test
    fun unreadableLight() = captureUnreadable(darkTheme = false)

    private fun captureLargeText(darkTheme: Boolean) {
        installApps()
        show(style = AppStyle.GrayDots, darkTheme = darkTheme)
        compose.onNodeWithContentDescription("Buscar apps").performTextInput("ag")
        waitFor("Google Agenda")
        capture("large_text_pt", darkTheme)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = captureLargeText(darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = captureLargeText(darkTheme = false)

    @Test
    fun phoneWithoutAppsSaysSo() {
        show()
        field.performTextInput("a")
        waitFor("No apps to show.")
    }

    @Test
    fun theFieldIsReadyForTyping() {
        show()
        field.assertIsFocused()
    }

    @Test
    fun suggestionsChangeWithEachLetterIgnoringCaseAndAccents() {
        installApps()
        show()
        listOf(
            "c" to listOf("Câmera", "Banco"),
            "CA" to listOf("Câmera"),
            "cam" to listOf("Câmera"),
            "câm" to listOf("Câmera"),
            "agua" to listOf("Água"),
            "bánco" to listOf("Banco")
        ).forEach { (query, expected) ->
            field.performTextReplacement(query)
            compose.waitForIdle()
            assertEquals(query, expected, shown())
        }
    }

    @Test
    fun tapOpensTheAppAndItIsSuggestedFirstTheNextTime() {
        installApps()
        val search = show()
        field.performTextInput("via")
        waitFor("Viagens")
        compose.onNodeWithText("Viagens").performClick()
        assertEquals(component("Viagens"), opened())

        compose.runOnIdle(search::clear)
        compose.waitUntil(timeoutMillis = 5_000) { shown() == listOf("Viagens") }
    }

    private fun captureNothingToSuggest(darkTheme: Boolean) {
        installApps()
        show(darkTheme = darkTheme)
        compose.waitForIdle()
        assertEquals(emptyList<String>(), shown())
        capture("nothing_to_suggest", darkTheme)
    }

    @Test
    fun beforeAnyAppWasOpenedNothingIsSuggestedDark() = captureNothingToSuggest(darkTheme = true)

    @Test
    fun beforeAnyAppWasOpenedNothingIsSuggestedLight() = captureNothingToSuggest(darkTheme = false)

    @Test
    fun anAppThatIsPinnedLeavesTheSuggestions() {
        installApps()
        show { it.open("Mapas", "Banco") }
        waitFor("Mapas")
        compose.onNodeWithText("Mapas").performTouchInput { longClick() }
        assertEquals(setOf("Mapas", "Banco"), shown().toSet())
        compose.chooseInMenu("Add to favorites")
        compose.waitUntil(timeoutMillis = 5_000) { shown() == listOf("Banco") }
    }

    /** Both are suggested, and both match. */
    private fun captureSameName(name: String, hint: String, darkTheme: Boolean) {
        installApps()
        val twins = listOf("com.azure.authenticator", "com.google.android.apps.authenticator2")
            .map { App(it, "$it.Main", "Authenticator") }
        twins.forEach { installApp(it, icon(0xFF3949AB.toInt())) }
        show(darkTheme = darkTheme) { source -> twins.forEach { source.onOpened(it).join() } }
        waitFor("Google")
        waitFor("Azure")
        compose.onNodeWithContentDescription(hint).performTextInput("aut")
        waitFor("Google")
        waitFor("Azure")
        capture(name, darkTheme)

        compose.onNodeWithText("Google").performClick()
        assertEquals("com.google.android.apps.authenticator2", opened()?.packageName)
    }

    @Test
    fun sameNameDark() = captureSameName("same_name", "Search apps", darkTheme = true)

    @Test
    fun sameNameLight() = captureSameName("same_name", "Search apps", darkTheme = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun sameNameLargeTextDark() = captureSameName("same_name_large_text_pt", "Buscar apps", darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun sameNameLargeTextLight() = captureSameName("same_name_large_text_pt", "Buscar apps", darkTheme = false)

    @Test
    fun enterOpensTheFirstOne() {
        installApps()
        show()
        field.performTextInput("agenda")
        waitFor("Google Agenda")
        field.performImeAction()
        assertEquals(component("Agenda"), opened())

        field.performTextReplacement("xyz")
        field.performImeAction()
        assertNull(opened())
    }

    /** The text that was handed to another app to search the web. */
    private fun searchedWeb(): String? = shadowOf(context).nextStartedActivity?.let {
        assertEquals(Intent.ACTION_WEB_SEARCH, it.action)
        it.getStringExtra(SearchManager.QUERY)
    }

    private fun captureWebSearch(darkTheme: Boolean) {
        installApps()
        installWebSearch()
        show(darkTheme = darkTheme, searchesWeb = true) { it.open("Agenda") }
        waitFor("Agenda")
        compose.onNodeWithText("Search the web", substring = true).assertDoesNotExist()

        field.performTextInput("ag")
        waitFor("Search the web for “ag”")
        capture("web_suggestions", darkTheme)

        field.performTextReplacement("previsão do tempo")
        waitFor("Search the web for “previsão do tempo”")
        compose.onNodeWithText("No app with this name.").assertIsDisplayed()
        capture("web_no_match", darkTheme)
    }

    @Test
    fun webSearchDark() = captureWebSearch(darkTheme = true)

    @Test
    fun webSearchLight() = captureWebSearch(darkTheme = false)

    private fun captureWebSearchLargeText(darkTheme: Boolean) {
        installApps()
        installWebSearch()
        show(darkTheme = darkTheme, searchesWeb = true)
        compose.onNodeWithContentDescription("Buscar apps").performTextInput("ag")
        waitFor("Buscar “ag” na web")
        capture("web_large_text_pt", darkTheme)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun webSearchLargeTextDark() = captureWebSearchLargeText(darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun webSearchLargeTextLight() = captureWebSearchLargeText(darkTheme = false)

    @Test
    fun enterOpensTheAppWhenOneMatchesAndSearchesTheWebWhenNoneDoes() {
        installApps()
        installWebSearch()
        show(searchesWeb = true)
        field.performTextInput("agenda")
        waitFor("Search the web for “agenda”")
        field.performImeAction()
        assertEquals(component("Agenda"), opened())
        assertNull(opened())

        field.performTextReplacement(" pão & café? 100% #1 + “ß” 日本 ")
        field.performImeAction()
        assertEquals("pão & café? 100% #1 + “ß” 日本", searchedWeb())

        field.performTextReplacement("   ")
        compose.onNodeWithText("Search the web", substring = true).assertDoesNotExist()
        assertNull(opened())
    }

    @Test
    fun withWebSearchOffEnterWithoutAMatchDoesNothing() {
        installApps()
        installWebSearch()
        show()
        field.performTextInput("xyz")
        waitFor("No app with this name.")
        compose.onNodeWithText("Search the web", substring = true).assertDoesNotExist()
        field.performImeAction()
        assertNull(opened())
    }

    @Test
    fun withoutAnAppForItTheWebIsNotOffered() {
        installApps()
        show(searchesWeb = true)
        field.performTextInput("xyz")
        waitFor("No app with this name.")
        compose.onNodeWithText("Search the web", substring = true).assertDoesNotExist()
        field.performImeAction()
        assertNull(opened())
    }

    @Test
    fun theWebRowStaysOnScreenBelowALongListAndSavesNothing() {
        (1..40).forEach { installApp(app("Zoom $it")) }
        installWebSearch()
        show(style = AppStyle.TextOnly, searchesWeb = true)
        field.performTextInput("zoom")
        waitFor("Zoom 1")
        compose.onNodeWithText("Search the web for “zoom”").assertIsDisplayed().performClick()
        assertEquals("zoom", searchedWeb())
        folder.root.walk().filter { it.isFile }.forEach { assertFalse("zoom" in it.readText()) }
    }

    @Test
    fun saysSoWhenTheAppForTheWebIsGone() {
        installApps()
        installWebSearch()
        show(searchesWeb = true)
        field.performTextInput("xyz")
        waitFor("Search the web for “xyz”")
        uninstallWebSearch()
        field.performImeAction()
        waitFor("The web search could not be opened.")
        assertNull(opened())
    }

    @Test
    fun whatIsTypedIsNeverSaved() {
        installApps()
        show()
        field.performTextInput("viag")
        field.performImeAction()
        val file = File(folder.root, "suggested.json")
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.waitForIdle()
            file.exists() && "com.Viagens" in file.readText()
        }
        val expected =
            """{"enabled":true,"used":[{"app":{"packageName":"com.Viagens","activityName":"com.Viagens.Main"},""" +
                """"score":1.0,"lastOpened":$NOW}]}"""
        assertEquals(expected, file.readText())
    }

    @Test
    fun swipeDownClosesAndOtherSwipesDoNot() {
        installApps()
        show { it.open("Agenda") }
        waitFor("Agenda")
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onRoot().performTouchInput { swipeDown(startY = 300f, endY = 350f) }
        compose.runOnIdle { assertEquals(0, closes) }

        // On an app, and then where there is nothing.
        compose.onNodeWithText("Agenda").performTouchInput { swipeDown(startY = centerY, endY = centerY + 400f) }
        compose.runOnIdle { assertEquals(1, closes) }
        compose.onRoot().performTouchInput { swipeDown(startY = height * 0.7f, endY = height * 0.95f) }
        compose.runOnIdle { assertEquals(2, closes) }
        assertNull(opened())
    }

    @Test
    fun swipeDownScrollsALongListBackFirst() {
        (1..40).forEach { installApp(app("Zoom $it")) }
        show(style = AppStyle.TextOnly)
        field.performTextInput("zoom")
        waitFor("Zoom 1")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(30)
        compose.onRoot().performTouchInput { swipeDown(startY = centerY, endY = centerY + 300f) }
        compose.runOnIdle { assertEquals(0, closes) }

        // Another letter starts from the top again.
        field.performTextInput(" ")
        compose.onNodeWithText("Zoom 1").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeDown(startY = centerY, endY = centerY + 300f) }
        compose.runOnIdle { assertEquals(1, closes) }
    }

    private fun settingsRow(label: String = "Breu settings") = compose.onAllNodesWithText(label).fetchSemanticsNodes()

    @Test
    fun theNameOfTheAppAndTheWordForSettingsFindTheSettings() {
        installApps()
        installWebSearch()
        show(searchesWeb = true)
        for (query in listOf("Breu", "br", "settings", "SET", "breu settings")) {
            field.performTextReplacement(query)
            waitFor("Breu settings")
            compose.onNodeWithText("No app with this name.").assertDoesNotExist()
        }
        for (query in listOf("", " ", "agenda", "configurações")) {
            field.performTextReplacement(query)
            compose.waitForIdle()
            assertEquals(query, 0, settingsRow().size)
        }

        field.performTextReplacement("breu")
        compose.onNodeWithText("Breu settings").performClick()
        compose.runOnIdle { assertEquals(1, settings) }
        // No app matches, so Enter opens them too, and not the web.
        field.performImeAction()
        compose.runOnIdle { assertEquals(2, settings) }
        assertNull(opened())
    }

    @Test
    fun enterPrefersAnAppToTheSettings() {
        installApps()
        installApp(app("Settings"))
        show()
        field.performTextInput("settings")
        waitFor("Breu settings")
        waitFor("Settings")
        field.performImeAction()
        assertEquals(component("Settings"), opened())
        compose.runOnIdle { assertEquals(0, settings) }
    }

    @Test
    @Config(qualifiers = "+pt")
    fun theSettingsAreFoundInPortugueseWithoutAccents() {
        installApps()
        show()
        for (query in listOf("breu", "configuracoes", "Configurações", "config")) {
            compose.onNodeWithContentDescription("Buscar apps").performTextReplacement(query)
            waitFor("Configurações do Breu")
        }
    }

    private fun captureSettings(darkTheme: Boolean) {
        installApps()
        installApp(app("Settings"), icon(0xFF546E7A.toInt()))
        show(darkTheme = darkTheme)
        field.performTextInput("sett")
        waitFor("Settings")
        waitFor("Breu settings")
        capture("settings", darkTheme)
    }

    @Test
    fun settingsDark() = captureSettings(darkTheme = true)

    @Test
    fun settingsLight() = captureSettings(darkTheme = false)

    @Test
    fun theMenuPinsAnApp() {
        installApps()
        show()
        field.performTextInput("mapas")
        waitFor("Mapas")
        compose.onNodeWithText("Mapas").performTouchInput { longClick(center + Offset(1f, 0f)) }
        compose.chooseInMenu("Add to favorites")
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Mapas").fetchSemanticsNodes().isNotEmpty() &&
                "com.Mapas" in File(folder.root, "favorites.json").takeIf { it.exists() }?.readText().orEmpty()
        }
        compose.onNodeWithContentDescription("Favorite", useUnmergedTree = true).assertIsDisplayed()
        assertNull(opened())
    }

    @Test
    fun theStyleIsTheOneOfTheAppListOrElseOfTheFavorites() {
        fun layout(vararg modules: Pair<String, AppStyle>) = Layout(
            pages = listOf(
                Page(
                    "1",
                    modules = modules.map { (id, style) ->
                        ModuleInstance(id, id, ModuleSettings().with(AppStyle.setting, style.id))
                    }
                )
            )
        )
        val favorites = ModuleIds.FAVORITES to AppStyle.Dots
        assertEquals(AppStyle.TextOnly, AppStyle.chosenIn(layout(favorites, ModuleIds.APP_LIST to AppStyle.TextOnly)))
        assertEquals(AppStyle.Dots, AppStyle.chosenIn(layout(favorites)))
        assertEquals(AppStyle.ColorIcons, AppStyle.chosenIn(layout()))
        assertTrue(AppStyle.setting.batteryImpact)
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
