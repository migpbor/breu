package dev.migpbor.breu.core.nav

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class NavigationHostTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeModule(
        override val id: String,
        minimum: ModuleSize = ModuleSize(1),
        fillsPage: Boolean = false,
        private val content: @Composable (Modifier) -> Unit
    ) : BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(minimum, default = ModuleSize(minimum.rows), fillsPage)
        override val permissions = emptySet<String>()

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = content(modifier)
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock", ModuleSize(2)) { Text("09:41", it, style = BreuTheme.typography.clock) },
            FakeModule("current_book", ModuleSize(3)) {
                Column(it) {
                    Text("Dom Casmurro", style = BreuTheme.typography.bookTitle)
                    Text("Machado de Assis · 47%", style = BreuTheme.typography.bodySmall)
                }
            },
            FakeModule(AppAccess.APP_LIST, ModuleSize(3), fillsPage = true) {
                LazyColumn(it.fillMaxHeight().testTag("list")) {
                    items(100) { index -> Text("App $index", style = BreuTheme.typography.body) }
                }
            },
            FakeModule("half", minimum = ModuleSize(1, ModuleWidth.Half)) {
                Spacer(it.fillMaxHeight().testTag("half"))
            },
            FakeModule("hidden") { },
            FakeModule("field") { BasicTextField(rememberTextFieldState(), it.fillMaxHeight().testTag("field")) },
            FakeModule("last") { Text("The end", it) }
        )
    )

    private var layout by mutableStateOf(DefaultLayout)
    private var pageId by mutableStateOf<String?>(null)
    private var edits = 0
    private lateinit var view: View

    private fun show(layout: Layout = DefaultLayout, darkTheme: Boolean = true) {
        this.layout = layout
        compose.setContent {
            view = LocalView.current
            BreuTheme(darkTheme = darkTheme) {
                NavigationHost(this.layout, registry, pageId, { pageId = it }, { edits++ }, {})
            }
        }
    }

    private fun showModules(vararg ids: String) =
        show(Layout(pages = listOf(Page("1", modules = ids.map { ModuleInstance(it, it) }))))

    private fun capture(name: String) = compose.captureScreen(name)

    private val tabs = DefaultLayout.copy(navigation = NavigationStyle.Tabs)

    @Test
    fun pagesDark() {
        show()
        capture("navigation_pages_dark")
    }

    @Test
    fun pagesLight() {
        show(darkTheme = false)
        capture("navigation_pages_light")
    }

    @Test
    fun tabsDark() {
        show(tabs)
        capture("navigation_tabs_dark")
    }

    @Test
    fun tabsLight() {
        show(tabs, darkTheme = false)
        capture("navigation_tabs_light")
    }

    @Test
    fun emptyPageDark() {
        pageId = "day"
        show()
        capture("navigation_empty_page_dark")
    }

    @Test
    fun emptyPageLight() {
        pageId = "day"
        show(darkTheme = false)
        capture("navigation_empty_page_light")
    }

    /** One of the pages has a name that does not fit in a tab. */
    private val eightPages =
        (1..5).fold(DefaultLayout) { layout, _ -> layout.addingPage() }
            .renaming("page_1", "Things to read on the train to work every morning")

    private fun captureEightPages(style: NavigationStyle, theme: String) {
        pageId = "page_1"
        show(eightPages.copy(navigation = style), darkTheme = theme == "dark")
        capture("navigation_eight_${style.name.lowercase()}_$theme")
    }

    @Test
    fun eightPagesDark() = captureEightPages(NavigationStyle.Pages, "dark")

    @Test
    fun eightPagesLight() = captureEightPages(NavigationStyle.Pages, "light")

    @Test
    fun eightTabsDark() = captureEightPages(NavigationStyle.Tabs, "dark")

    @Test
    fun eightTabsLight() = captureEightPages(NavigationStyle.Tabs, "light")

    @Test
    fun currentTabIsInSightWhenTheBarScrolls() {
        pageId = "page_5"
        show(eightPages.copy(navigation = NavigationStyle.Tabs))
        compose.onNodeWithText("Page 8").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Reading").assertIsNotDisplayed()

        compose.runOnIdle { pageId = null }
        compose.onNodeWithText("Reading").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("Page 8").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("page_5", pageId) }
    }

    @Test
    @Config(qualifiers = "+pt")
    fun tabsAreTranslated() {
        show(tabs)
        listOf("Leitura", "Apps", "Dia").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun swipeChangesThePageAndStopsAtBothEnds() {
        show()
        val visited = listOf(1, 1, 1, -1, -1, -1).map { step ->
            compose.onRoot().performTouchInput { if (step > 0) swipeLeft() else swipeRight() }
            compose.waitForIdle()
            pageId
        }
        assertEquals(listOf("apps", "day", "day", "apps", "reading", "reading"), visited)
    }

    @Test
    fun swipeIsMirroredInRightToLeftLanguages() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                BreuTheme { NavigationHost(layout, registry, pageId, { pageId = it }, {}, {}) }
            }
        }
        compose.onRoot().performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals("apps", pageId) }
    }

    @Test
    fun screenReaderChangesThePageFromTheDots() {
        show()
        val actions = compose.onNodeWithContentDescription("Page 1 of 3").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Next page"), actions.map { it.label })
        compose.runOnIdle { actions.single().action() }
        compose.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
    }

    @Test
    fun theDotsAreTallEnoughToTouch() {
        show()
        compose.onNodeWithContentDescription("Page 1 of 3").assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun tabsWithLargeTextDark() {
        show(tabs)
        capture("navigation_tabs_large_text_pt_dark")
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun tabsWithLargeTextLight() {
        show(tabs, darkTheme = false)
        capture("navigation_tabs_large_text_pt_light")
    }

    @Test
    fun tapOnATabOpensItAndSwipesDoNothing() {
        show(tabs)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("Reading").assertIsSelected()

        compose.onNodeWithText("Apps").performClick()
        compose.onNodeWithText("Apps").assertIsSelected()
        compose.onNodeWithText("App 0").assertIsDisplayed()
    }

    @Test
    fun switchingTheStyleStaysOnThePage() {
        pageId = "apps"
        show()
        layout = tabs
        compose.onNodeWithText("Apps").assertIsSelected()
        compose.onNodeWithText("App 0").assertIsDisplayed()
    }

    @Test
    fun pageThatNoLongerExistsOpensTheFirst() {
        pageId = "removed"
        show()
        compose.onNodeWithText("Dom Casmurro").assertIsDisplayed()
    }

    @Test
    fun tabsUseTheNameTheUserGaveOrANumber() {
        show(Layout(navigation = NavigationStyle.Tabs, pages = listOf(Page("day", name = "Work"), Page("x"))))
        compose.onNodeWithText("Work").assertIsDisplayed()
        compose.onNodeWithText("Page 2").assertIsDisplayed()
    }

    @Test
    fun longPressStartsEditing() {
        show()
        compose.onRoot().performTouchInput { longClick() }
        compose.runOnIdle { assertEquals(1, edits) }
    }

    @Test
    fun longPressOnTheDotsStartsEditing() {
        pageId = "apps"
        show()
        compose.onNodeWithContentDescription("Page 2 of 3").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("apps" to 1, pageId to edits) }
    }

    @Test
    fun longPressOnATabStartsEditingThatPage() {
        show(tabs)
        compose.onNodeWithText("Apps").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("apps" to 1, pageId to edits) }
    }

    /** The list takes every long press on it, and a single page has no dots, so the margins are what is left. */
    @Test
    fun longPressOnTheMarginOfASinglePageStartsEditing() {
        showModules(AppAccess.APP_LIST)
        compose.onRoot().performTouchInput { longClick(centerLeft + Offset(4f, 0f)) }
        compose.runOnIdle { assertEquals(1, edits) }
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    @Test
    fun listFillsTheRestOfThePageAndAHiddenModuleLeavesNoGap() {
        showModules("clock", "hidden", AppAccess.APP_LIST)
        val list = compose.onNodeWithTag("list").getUnclippedBoundsInRoot()
        // Ten rows with nine gaps of 16. The hidden module gives its row to nobody.
        val row = (780 + 16) / 10f
        assertEquals(2 * row, list.top.value, 1f)
        assertEquals(780 - row, list.bottom.value, 1f)
    }

    private val halves = Layout(
        pages = listOf(
            Page(
                "1",
                modules = listOf(
                    ModuleInstance("a", "half", size = ModuleSize(2, ModuleWidth.Half)),
                    ModuleInstance("b", "half", size = ModuleSize(3, ModuleWidth.Half)),
                    ModuleInstance("c", "current_book", size = ModuleSize(3)),
                    ModuleInstance("d", "last", size = ModuleSize(1))
                )
            )
        )
    )

    @Test
    fun twoHalvesShareALineAsTallAsTheTallest() {
        show(halves)
        val (left, right) = compose.onAllNodesWithTag("half").let { nodes ->
            List(2) { nodes[it].getUnclippedBoundsInRoot() }.sortedBy { it.left }
        }
        assertEquals(left.top, right.top)
        assertEquals((360 - 3 * 16) / 2f, (left.right - left.left).value, 1f)
        assertEquals(16f, (right.left - left.right).value, 1f)
        val row = (780 + 16) / 10f
        assertEquals(2 * row - 16, (left.bottom - left.top).value, 1f)
        assertEquals(3 * row - 16, (right.bottom - right.top).value, 1f)
        assertEquals(3 * row, top("Dom Casmurro"), 1f)
    }

    private val full = Layout(
        pages = listOf(
            Page(
                "1",
                modules = listOf("clock", "current_book", AppAccess.APP_LIST, "last").map {
                    ModuleInstance(it, it)
                }
            ),
            Page("2")
        )
    )

    private fun assertNoPageScrolls(style: NavigationStyle) {
        show(full.copy(navigation = style))
        val vertical = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        // The app list, and nothing around it.
        compose.onAllNodes(vertical).assertCountEquals(1)
        val before = top("The end")
        compose.onNodeWithText("The end").assertIsDisplayed().performTouchInput { swipeUp(endY = top - 500f) }
        compose.onNodeWithText("Dom Casmurro").performTouchInput { swipeUp(endY = top - 500f) }
        assertEquals(before, top("The end"), 0f)
        assertEquals(0f, top("09:41"), 0f)
        compose.onNodeWithText("App 0").assertIsDisplayed()
    }

    private fun openKeyboard(height: Int) = compose.runOnUiThread {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
            .build()
        checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
    }

    /** The keyboard covers the page without changing the grid, except to keep the field in sight. */
    @Test
    fun theKeyboardMovesThePageOnlyWhenItCoversTheField() {
        val modules = listOf("clock", "field", "current_book", "last", "field")
            .mapIndexed { index, id -> ModuleInstance("$id$index", id) }
        show(Layout(pages = listOf(Page("1", modules = modules), Page("2"))))
        val clock = top("09:41")
        val book = top("Dom Casmurro")
        val fields = compose.onAllNodesWithTag("field")

        fields[0].performClick()
        openKeyboard(height = 800)
        assertEquals(clock to book, top("09:41") to top("Dom Casmurro"))
        compose.onNodeWithContentDescription("Page 1 of 2").assertExists()

        fields[1].performClick()
        compose.waitForIdle()
        assertTrue(top("09:41") < clock)
        // 800 pixels are 400 dp here.
        assertEquals(380f, fields[1].getUnclippedBoundsInRoot().bottom.value, 1f)

        openKeyboard(height = 0)
        assertEquals(clock to book, top("09:41") to top("Dom Casmurro"))
    }

    @Test
    fun noPageScrolls() = assertNoPageScrolls(NavigationStyle.Pages)

    @Test
    fun noTabScrolls() = assertNoPageScrolls(NavigationStyle.Tabs)

    /** The same page needs a second screen, which is in the dots but never in the layout. */
    @Test
    @Config(qualifiers = "w360dp-h400dp")
    fun aPageThatDoesNotFitASmallScreenGoesOnInTheNext() {
        show(full)
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
        compose.onNodeWithText("09:41").assertIsDisplayed()
        compose.onNodeWithText("The end").assertDoesNotExist()

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Page 2 of 3").assertIsDisplayed()
        compose.onNodeWithText("The end").assertIsDisplayed()
        compose.runOnIdle { assertEquals("1", pageId) }

        // Home opens the first screen, also from another one of the same page.
        compose.runOnIdle { pageId = null }
        compose.onNodeWithContentDescription("Page 1 of 3").assertIsDisplayed()
        repeat(2) { compose.onRoot().performTouchInput { swipeLeft() } }
        compose.runOnIdle { assertEquals("2", pageId) }
        compose.onRoot().performTouchInput { swipeRight() }
        compose.onNodeWithText("The end").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h400dp")
    fun theTabOfASecondScreenHasItsNumber() {
        show(full.copy(navigation = NavigationStyle.Tabs, pages = full.pages.map { it.copy(name = "Tab ${it.id}") }))
        compose.onNodeWithText("Tab 1 (2)").performClick().assertIsSelected()
        compose.onNodeWithText("The end").assertIsDisplayed()
        compose.onNodeWithText("Tab 1").performClick().assertIsSelected()
        compose.onNodeWithText("09:41").assertIsDisplayed()
    }
}
