package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.QuickAction.OpenApp
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shortcut button beside the dots or the tabs. The one in the whole launcher is in ShortcutButtonTest. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ActionButtonTest {
    @get:Rule
    val compose = createComposeRule()

    private object Clock : BreuModule {
        override val id = "clock"
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6), default = ModuleSize(6))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Text("09:41", modifier.fillMaxHeight(), style = BreuTheme.typography.clock)
    }

    private val agenda = OpenApp(App("com.agenda", "com.agenda.Main", "Agenda"))
    private val maps = OpenApp(App("com.mapas", "com.mapas.Main", "Mapas"))
    private val twoApps = ShortcutButton(ButtonSide.Right, tap = agenda, swipeUp = maps)

    private val done = mutableListOf<QuickAction>()
    private var searches = 0
    private var buttonSettings = 0
    private var pageId: String? = null

    private fun show(
        button: ShortcutButton = twoApps,
        style: NavigationStyle = NavigationStyle.Pages,
        pages: Int = 3,
        darkTheme: Boolean = true
    ) {
        val clock = ModuleInstance("clock_1", "clock", size = ModuleSize(6))
        val ids = listOf("reading", "everyday", "day") + (4..pages).map { "page_$it" }
        val layout = Layout(navigation = style, pages = ids.take(pages).map { Page(it, modules = listOf(clock)) })
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                NavigationHost(
                    layout = layout,
                    registry = ModuleRegistry(listOf(Clock)),
                    pageId = pageId,
                    onPageChange = { pageId = it },
                    onEdit = {},
                    onSetUp = {},
                    onSearch = { searches++ },
                    button = button,
                    onAction = { done += it },
                    onButtonSettings = { buttonSettings++ }
                )
            }
        }
    }

    private val button
        get() = compose.onNode(hasContentDescription("Shortcut button.", substring = true))

    private fun assertDone(vararg actions: QuickAction, searches: Int = 0) = compose.runOnIdle {
        assertEquals(actions.toList() to searches, done to this.searches)
    }

    @Test
    fun aTapAndASwipeUpDoTheirOwnAction() {
        show()
        button.performClick()
        assertDone(agenda)
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(agenda, maps)
        compose.runOnIdle { assertEquals(null to 0, pageId to buttonSettings) }
    }

    @Test
    fun aSwipeUpBesideTheButtonOpensTheSearch() {
        show()
        val edge = button.fetchSemanticsNode().boundsInRoot
        for (start in listOf(Offset(edge.left - 4, edge.center.y), Offset(edge.center.x, edge.top - 4))) {
            compose.onRoot().performTouchInput {
                down(start)
                repeat(10) { moveBy(Offset(0f, -40f)) }
                up()
            }
        }
        assertDone(searches = 2)
    }

    @Test
    fun aSwipeUpWorksInTabsToo() {
        show(style = NavigationStyle.Tabs)
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(maps)
        compose.onNodeWithText("Day").performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(maps, searches = 1)
    }

    @Test
    fun aLongPressOnlyOpensTheSettingsOfTheButton() {
        show()
        button.performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, buttonSettings) }
        assertDone()
        assertFalse(compose.isMenuOpen())
    }

    @Test
    fun otherMovesOnTheButtonAreOnesOfThePage() {
        show()
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 60f) }
        button.performTouchInput { swipeLeft(startX = centerX, endX = centerX - 400f) }
        assertDone()
        compose.runOnIdle { assertEquals("everyday", pageId) }
    }

    /** What NavigationHost gets is Nothing, and the launcher does nothing with it. It never becomes a search. */
    @Test
    fun aSwipeUpWithoutAnActionDoesNotOpenTheSearch() {
        show(ShortcutButton(ButtonSide.Left))
        button.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertDone(QuickAction.Nothing)
    }

    @Test
    fun screenReadersGetBothActionsWithTheNamesOfTheApps() {
        show()
        val node = compose.onNodeWithContentDescription("Shortcut button. Tap: Agenda. Swipe up: Mapas.")
            .fetchSemanticsNode().config
        assertEquals("Open Agenda", node[SemanticsActions.OnClick].label)
        assertEquals("Set up the button", node[SemanticsActions.OnLongClick].label)
        val swipe = node[SemanticsActions.CustomActions].single()
        assertEquals("Open Mapas", swipe.label)
        compose.runOnIdle { swipe.action() }
        assertDone(maps)
    }

    @Test
    fun screenReadersHearThatAnAppIsGone() {
        show(ShortcutButton(ButtonSide.Right, tap = QuickAction.Search, swipeUp = OpenApp("Mapas", app = null)))
        val node = compose.onNodeWithContentDescription(
            "Shortcut button. Tap: Search apps. Swipe up: Mapas, not installed."
        )
            .fetchSemanticsNode().config
        assertTrue(node[SemanticsActions.CustomActions].isEmpty())
    }

    @Test
    fun itIsLargeEnoughAndStaysClearOfThePage() {
        show()
        button.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val dots = compose.onNodeWithContentDescription("Page 1 of 3").getUnclippedBoundsInRoot()
        assertTrue(button.getUnclippedBoundsInRoot().top >= dots.top)
    }

    /** A single page has no dots or tabs, so the bar is only for the button. */
    @Test
    fun aSinglePageHasTheButtonToo() {
        show(pages = 1)
        button.assertIsDisplayed().performClick()
        assertDone(agenda)
        compose.onNodeWithContentDescription("Page 1 of 1").assertDoesNotExist()
        compose.captureScreen("shortcut_button_single_page_dark")
    }

    @Test
    fun itIsOffByDefault() {
        show(ShortcutButton())
        button.assertDoesNotExist()
    }

    private fun capture(style: NavigationStyle, side: ButtonSide, theme: String) {
        show(twoApps.copy(side = side), style, darkTheme = theme == "dark")
        val (navigation, end) = style.name.lowercase() to side.name.lowercase()
        compose.captureScreen("shortcut_button_${navigation}_${end}_$theme")
    }

    @Test
    fun pagesRightDark() = capture(NavigationStyle.Pages, ButtonSide.Right, "dark")

    @Test
    fun pagesRightLight() = capture(NavigationStyle.Pages, ButtonSide.Right, "light")

    @Test
    fun pagesLeftDark() = capture(NavigationStyle.Pages, ButtonSide.Left, "dark")

    @Test
    fun pagesLeftLight() = capture(NavigationStyle.Pages, ButtonSide.Left, "light")

    @Test
    fun tabsRightDark() = capture(NavigationStyle.Tabs, ButtonSide.Right, "dark")

    @Test
    fun tabsRightLight() = capture(NavigationStyle.Tabs, ButtonSide.Right, "light")

    @Test
    fun tabsLeftDark() = capture(NavigationStyle.Tabs, ButtonSide.Left, "dark")

    @Test
    fun tabsLeftLight() = capture(NavigationStyle.Tabs, ButtonSide.Left, "light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun eightTabsInLargeTextDark() {
        show(style = NavigationStyle.Tabs, pages = 8)
        compose.captureScreen("shortcut_button_large_text_pt_dark")
    }
}
