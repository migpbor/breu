package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.OwnMenu
import dev.migpbor.breu.core.module.PressMenu
import dev.migpbor.breu.core.module.UndoOffers
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.menuGroups
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.menuPlaces
import dev.migpbor.breu.pressBackOnMenu
import dev.migpbor.breu.tapOutsideMenu
import dev.migpbor.breu.ui.theme.BreuAppMarker
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PressMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private var settings = 0
    private var edits = 0
    private var undone = 0
    private var chosen = 0
    private var taps = 0
    private var longPresses = 0
    private var row by mutableStateOf(true)

    /** The menu of an app with everything it can have, which every press then opens. */
    private var ofApp by mutableStateOf(false)

    private var shortcuts = listOf("New message", "Scan a code", "Search", "Contacts")

    private fun appMenu() = OwnMenu(
        name = "Mail",
        mark = { BreuAppMarker(Color(0xFF3DDC6A)) },
        shortcuts = shortcuts.map { MenuItem(it) { chosen++ } },
        items = listOf(MenuItem(R.string.unpin_app) { chosen++ }) +
            MenuItem(R.string.add_to_folder, more = listOf("Work", "University").map { MenuItem(it) { chosen++ } }) +
            listOf(R.string.app_info, R.string.uninstall_app).map { MenuItem(it) { chosen++ } }
    )

    /** The menu of a module, over a page with a row that goes away with its long press, as an unpinned app does. */
    private fun show(darkTheme: Boolean = true, theme: Theme = DefaultTheme) = compose.setContent {
        BreuTheme(darkTheme = darkTheme, theme = theme) {
            Surface(Modifier.fillMaxSize()) {
                HostOnScreen { menus ->
                    val menu = menus.menu {
                        listOf(MenuItem(R.string.edit_page) {}, MenuItem(R.string.settings_of_module) {})
                    }
                    shownMenu = menu
                    Column(
                        if (ofApp) {
                            Modifier.fillMaxSize().combinedClickable(
                                onLongClick = { menu.openFor { appMenu() } },
                                onClick = {}
                            )
                        } else {
                            Modifier.fillMaxSize().opensMenu { menu }
                        }
                    ) {
                        val rowMenu = LocalPressMenu.current
                        if (row) {
                            Text(
                                text = "Row",
                                modifier = Modifier.combinedClickable(
                                    onLongClick = {
                                        longPresses++
                                        row = false
                                        rowMenu.open()
                                    },
                                    onClick = { taps++ }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private lateinit var shownMenu: PressMenu
    private lateinit var shownOffers: UndoOffers

    @Composable
    private fun HostOnScreen(content: @Composable (PressMenus) -> Unit) =
        CompositionLocalProvider(LocalLifecycleOwner provides screen) {
            val offers = rememberCoroutineScope().let { scope -> remember { UndoOffers(scope) } }
            shownOffers = offers
            UndoHost(offers) {
                PressMenuHost(onEditPage = { edits++ }, onOpenSettings = { settings++ }, content = content)
            }
        }

    /** Breu on the screen, until a test leaves it. */
    private val screen = object : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private fun captureCorners(
        name: String,
        darkTheme: Boolean,
        menu: String = "press_menu",
        items: Int = 3,
        theme: Theme = DefaultTheme
    ) {
        row = false
        show(darkTheme, theme)
        for ((corner, place) in corners) {
            compose.onRoot().performTouchInput {
                longClick(Offset(place.x * (width - 1), place.y * (height - 1)))
            }
            assertEquals(items, compose.menuItems().size)
            assertWhole()
            compose.captureScreen("${menu}_${corner}${name}_${if (darkTheme) "dark" else "light"}")
            compose.pressBackOnMenu()
        }
    }

    @Test
    fun cornersDark() = captureCorners("", darkTheme = true)

    @Test
    fun cornersLight() = captureCorners("", darkTheme = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun cornersWithLargeTextDark() = captureCorners("_large_text_pt", darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun cornersWithLargeTextLight() = captureCorners("_large_text_pt", darkTheme = false)

    /** Every line is on the screen without scrolling. */
    private fun assertWhole() {
        val screen = compose.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size
        compose.menuPlaces().forEach { place ->
            assertTrue("$place", place.left >= 0 && place.top >= 0 && place.width > 0 && place.height > 0)
            assertTrue("$place in $screen", place.right <= screen.width && place.bottom <= screen.height)
        }
    }

    private fun captureAppCorners(name: String, darkTheme: Boolean, theme: Theme = DefaultTheme) {
        ofApp = true
        val menu = if (theme == DefaultTheme) "app_menu" else "app_menu_${theme.id}"
        captureCorners(name, darkTheme, menu, items = 10, theme)
    }

    @Test
    fun appCornersInReticula() = captureAppCorners("", darkTheme = true, Reticula)

    @Test
    fun appCornersInPersiana() = captureAppCorners("", darkTheme = true, Persiana)

    @Test
    fun appCornersInReticulaLight() = captureAppCorners("", darkTheme = false, Reticula)

    @Test
    fun appCornersInPersianaLight() = captureAppCorners("", darkTheme = false, Persiana)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun appCornersInReticulaWithLargeText() = captureAppCorners("_large_text_pt", darkTheme = true, Reticula)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun appCornersInPersianaWithLargeText() = captureAppCorners("_large_text_pt", darkTheme = true, Persiana)

    /** It starts at what Breu offers, without the name of the app. */
    private fun captureWithoutShortcuts(theme: Theme, darkTheme: Boolean) {
        row = false
        ofApp = true
        shortcuts = emptyList()
        show(darkTheme, theme)
        compose.onRoot().performTouchInput { longClick() }
        assertEquals(listOf("In Breu", "Page and Breu"), compose.menuGroups())
        assertEquals(6, compose.menuItems().size)
        compose.captureScreen("app_menu_no_shortcuts_${theme.id}_${if (darkTheme) "dark" else "light"}")
    }

    @Test
    fun withoutShortcutsInFresta() = captureWithoutShortcuts(DefaultTheme, darkTheme = true)

    @Test
    fun withoutShortcutsInFrestaLight() = captureWithoutShortcuts(DefaultTheme, darkTheme = false)

    @Test
    fun withoutShortcutsInReticula() = captureWithoutShortcuts(Reticula, darkTheme = true)

    @Test
    fun withoutShortcutsInReticulaLight() = captureWithoutShortcuts(Reticula, darkTheme = false)

    @Test
    fun withoutShortcutsInPersiana() = captureWithoutShortcuts(Persiana, darkTheme = true)

    @Test
    fun withoutShortcutsInPersianaLight() = captureWithoutShortcuts(Persiana, darkTheme = false)

    @Test
    fun appCornersDark() = captureAppCorners("", darkTheme = true)

    @Test
    fun appCornersLight() = captureAppCorners("", darkTheme = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun appCornersWithLargeTextDark() = captureAppCorners("_large_text_pt", darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun appCornersWithLargeTextLight() = captureAppCorners("_large_text_pt", darkTheme = false)

    /** The list of folders takes the place of the menu, and a choice there closes it. */
    private fun captureFolders(darkTheme: Boolean) {
        row = false
        ofApp = true
        show(darkTheme)
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Add to folder")
        assertEquals(0, chosen)
        compose.captureScreen("app_menu_folders_${if (darkTheme) "dark" else "light"}")
        compose.onNodeWithText("University").performClick()
        compose.onNodeWithText("Work").assertDoesNotExist()
        assertEquals(1, chosen)
    }

    @Test
    fun foldersDark() = captureFolders(darkTheme = true)

    @Test
    fun foldersLight() = captureFolders(darkTheme = false)

    @Test
    fun theMenuOfAnAppAlsoLeadsToEditModeAndTheSettings() {
        ofApp = true
        row = false
        show()
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Settings")
        assertEquals(listOf(1, 1, 0), listOf(edits, settings, chosen))
        assertFalse(compose.isMenuOpen())
    }

    private fun offerUndo(isDone: Boolean = true) = offerUndo { isDone }

    private fun offerUndo(isDone: suspend () -> Boolean) = compose.runOnIdle {
        shownOffers.offer(R.string.unpinned, isDone) { undone++ }
    }

    private fun captureUndo(name: String, darkTheme: Boolean) {
        show(darkTheme)
        offerUndo()
        compose.captureScreen("undo${name}_${if (darkTheme) "dark" else "light"}")
    }

    @Test
    fun undoDark() = captureUndo("", darkTheme = true)

    @Test
    fun undoLight() = captureUndo("", darkTheme = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun undoWithLargeTextDark() = captureUndo("_large_text_pt", darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun undoWithLargeTextLight() = captureUndo("_large_text_pt", darkTheme = false)

    @Test
    fun undoIsThereForAFewSecondsAndWorksOnce() {
        show()
        offerUndo(isDone = false)
        compose.onNodeWithText("Undo").assertDoesNotExist()

        offerUndo()
        compose.onNodeWithText("Undo").performClick()
        compose.onNodeWithText("Undo").assertDoesNotExist()
        assertEquals(1, undone)

        offerUndo()
        compose.mainClock.advanceTimeBy(4_000)
        compose.onNodeWithText("Undo").assertIsDisplayed()
        // The page below still gets its touches.
        compose.onNodeWithText("Row").performClick()
        assertEquals(1, taps)
        compose.mainClock.advanceTimeBy(3_000)
        compose.onNodeWithText("Undo").assertDoesNotExist()
        assertEquals(1, undone)
    }

    @Test
    fun undoIsNotOfferedWhenBreuIsLeftBeforeTheChangeIsSaved() {
        show()
        val saved = CompletableDeferred<Boolean>()
        offerUndo { saved.await() }
        compose.runOnIdle { screen.registry.currentState = Lifecycle.State.STARTED }
        compose.runOnIdle { saved.complete(true) }
        compose.onNodeWithText("Undo").assertDoesNotExist()

        compose.runOnIdle { screen.registry.currentState = Lifecycle.State.RESUMED }
        compose.onNodeWithText("Undo").assertDoesNotExist()
        offerUndo()
        compose.onNodeWithText("Undo").assertIsDisplayed()
    }

    /** Home pauses Breu before it brings it back, and only then. Anything else that covers Breu also stops it. */
    @Test
    fun aLineThatIsThereStaysAfterHomeAndEndsWhenBreuIsLeft() {
        show()
        offerUndo()
        for ((state, lines) in listOf(Lifecycle.State.STARTED to 1, Lifecycle.State.CREATED to 0)) {
            compose.runOnIdle { screen.registry.currentState = state }
            compose.runOnIdle { screen.registry.currentState = Lifecycle.State.RESUMED }
            assertEquals("$state", lines, compose.onAllNodesWithText("Undo").fetchSemanticsNodes().size)
        }
    }

    @Test
    fun aNewUndoTakesThePlaceOfTheOneBefore() {
        show()
        offerUndo()
        compose.onNodeWithText("Undo").assertIsDisplayed()
        val saved = CompletableDeferred<Boolean>()
        offerUndo { saved.await() }
        compose.onNodeWithText("Undo").assertDoesNotExist()
        // Longer than the line before would have stayed.
        compose.mainClock.advanceTimeBy(7_000)
        compose.runOnIdle { saved.complete(true) }
        compose.onNodeWithText("Undo").assertIsDisplayed()
    }

    @Test
    fun theMenuIsNearTheFingerAndAlwaysInside() {
        val area = IntRect(20, 40, 700, 1500)
        val menu = IntSize(400, 300)
        fun place(x: Int, y: Int, size: IntSize = menu) =
            NearFinger(IntOffset(x, y), area, gap = 50).calculatePosition(area, IntSize(720, 1560), Ltr, size)
        assertEquals("Above", IntOffset(160, 450), place(360, 800))
        assertEquals("Below", IntOffset(160, 150), place(360, 100))
        assertEquals(IntOffset(20, 50), place(0, 0))
        assertEquals(IntOffset(300, 1200), place(719, 1560))
        assertEquals("No room above or below", IntOffset(20, 40), place(360, 700, IntSize(680, 1460)))
    }

    @Test
    fun aTapOutsideAndBackCloseItAndAChoiceDoesToo() {
        show()
        for (close in listOf(compose::pressBackOnMenu, compose::tapOutsideMenu)) {
            compose.onRoot().performTouchInput { longClick() }
            assertTrue(compose.isMenuOpen())
            close()
            assertFalse(compose.isMenuOpen())
            assertEquals(0, settings)
        }
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
        assertEquals(1, settings)
        assertFalse(compose.isMenuOpen())
    }

    @Test
    fun theRowKeepsItsLongPressAndIsNotTapped() {
        show()
        compose.onNodeWithText("Row").performTouchInput { longClick() }
        assertEquals(listOf("Breu settings"), compose.menuItems())
        assertEquals(1 to 0, longPresses to taps)
    }

    @Test
    fun screenReadersOpenTheSameMenu() {
        show()
        val action = compose.onNode(
            SemanticsMatcher("opens the menu") {
                it.config.getOrElseNullable(SemanticsActions.OnLongClick) { null }?.label == "Open menu"
            }
        ).fetchSemanticsNode().config[SemanticsActions.OnLongClick]
        compose.runOnIdle { action.action?.invoke() }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
    }

    private companion object {
        val Ltr = LayoutDirection.Ltr
        val corners = mapOf(
            "top_left" to Offset(0f, 0f),
            "top_right" to Offset(1f, 0f),
            "bottom_left" to Offset(0f, 1f),
            "bottom_right" to Offset(1f, 1f)
        )
    }
}
