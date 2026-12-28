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
import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.ui.theme.BreuTheme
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
class NavigationHostTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeModule(
        override val id: String,
        minimum: ModuleSize = ModuleSize(3),
        fillsPage: Boolean = false,
        private val content: @Composable (Modifier) -> Unit
    ) : BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(minimum, default = ModuleSize(minimum.rows), fillsPage)
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = content(modifier)
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock", ModuleSize(6)) { Text("09:41", it, style = BreuTheme.typography.clock) },
            FakeModule("current_book", ModuleSize(9)) {
                Column(it) {
                    Text("Dom Casmurro", style = BreuTheme.typography.bookTitle)
                    Text("Machado de Assis · 47%", style = BreuTheme.typography.bodySmall)
                }
            },
            FakeModule(ModuleIds.APP_LIST, ModuleSize(9), fillsPage = true) {
                LazyColumn(it.fillMaxHeight().testTag("list")) {
                    items(100) { index -> Text("App $index", style = BreuTheme.typography.body) }
                }
            },
            FakeModule("half", minimum = ModuleSize(3, ModuleWidth.Half)) {
                Spacer(it.fillMaxHeight().testTag("half"))
            },
            FakeModule("hidden") { },
            FakeModule("field") { BasicTextField(rememberTextFieldState(), it.fillMaxHeight().testTag("field")) },
            FakeModule("last") { Text("The end", it) }
        )
    )

    /** With an app list, which fills its page and scrolls. */
    private val threePages = EarlierDefaultLayout.adding("apps", ModuleIds.APP_LIST)
    private var layout by mutableStateOf(threePages)
    private var pageId by mutableStateOf<String?>(null)
    private var edits = 0
    private var searches = 0
    private lateinit var view: View
    private val pageMenu = listOf("Edit page", "Breu settings")

    private fun show(layout: Layout = threePages, darkTheme: Boolean = true) {
        this.layout = layout
        compose.setContent {
            view = LocalView.current
            BreuTheme(darkTheme = darkTheme) {
                NavigationHost(this.layout, registry, pageId, { pageId = it }, { edits++ }, {}, { searches++ })
            }
        }
    }

    private fun showModules(vararg ids: String) =
        show(Layout(pages = listOf(Page("1", modules = ids.map { ModuleInstance(it, it) }))))

    private fun capture(name: String) = compose.captureScreen(name)

    private val tabs = threePages.copy(navigation = NavigationStyle.Tabs)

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
        (1..5).fold(threePages) { layout, _ -> layout.addingPage() }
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
                BreuTheme { NavigationHost(layout, registry, pageId, { pageId = it }, {}, {}, {}) }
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
        assertEquals(listOf("Next page", "Search apps"), actions.map { it.label })
        compose.runOnIdle { actions.first().action() }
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

    private fun assertSearches(count: Int) = compose.runOnIdle { assertEquals(count, searches) }

    private fun swipeUpFrom(tag: String) =
        compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }

    @Test
    fun swipeUpOnAnEmptyAreaOpensTheSearch() {
        show()
        compose.onRoot().performTouchInput { swipeUp() }
        assertSearches(1)
        compose.onNodeWithText("Dom Casmurro").performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertSearches(2)
        compose.runOnIdle { assertEquals(null to 0, pageId to edits) }
    }

    @Test
    fun swipeUpWorksOnAnEmptyPageAndInTabs() {
        pageId = "day"
        show(tabs)
        compose.onRoot().performTouchInput { swipeUp() }
        assertSearches(1)
        compose.onNodeWithText("Apps").performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertSearches(2)
        compose.runOnIdle { assertEquals("day", pageId) }
    }

    /** Also when it is at its end, where a swipe up has nothing more to scroll. */
    @Test
    fun swipeUpOverTheAppListOnlyScrollsIt() {
        pageId = "apps"
        show()
        swipeUpFrom("list")
        compose.onNodeWithText("App 0").assertDoesNotExist()
        compose.onNodeWithTag("list").performScrollToIndex(99)
        swipeUpFrom("list")
        assertSearches(0)

        // The dots are the way in on a page that the list fills.
        compose.onNodeWithContentDescription("Page 2 of 3")
            .performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f) }
        assertSearches(1)
    }

    /** The direction in which the finger went further decides, even when it first moved the other way. */
    @Test
    fun aPageSwipeThatAlsoGoesUpOnlyChangesThePage() {
        show()
        compose.onRoot().performTouchInput {
            swipeWithVelocity(center, center + Offset(-300f, -200f), endVelocity = 0f)
        }
        compose.runOnIdle { assertEquals("apps" to 0, pageId to searches) }
        compose.runOnIdle { pageId = null }
        compose.onRoot().performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -20f)) }
            repeat(10) { moveBy(Offset(-30f, 0f)) }
            up()
        }
        compose.runOnIdle { assertEquals("apps" to 0, pageId to searches) }
    }

    @Test
    fun otherVerticalMovesDoNotOpenTheSearch() {
        show()
        compose.onRoot().performTouchInput { swipeDown() }
        compose.onRoot().performTouchInput { swipeUp(startY = centerY, endY = centerY - 40f) }
        compose.onRoot().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -30f)) }
            cancel()
        }
        assertSearches(0)
    }

    /** Android's own gesture starts a little above the bar that it draws. */
    @Test
    fun aSwipeFromTheBottomEdgeBelongsToAndroid() {
        show()
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48))
                .setInsets(WindowInsetsCompat.Type.mandatorySystemGestures(), Insets.of(0, 0, 0, 64))
                .build()
            checkNotNull(insets.toWindowInsets()).let(view.rootView::dispatchApplyWindowInsets)
        }
        compose.waitForIdle()
        for ((start, expected) in listOf(20f to 0, 56f to 0, 72f to 1)) {
            compose.onRoot().performTouchInput { swipeUp(startY = height - start, endY = height - start - 400f) }
            assertSearches(expected)
        }
    }

    @Test
    fun screenReaderOpensTheSearchFromAPageWithoutDots() {
        showModules("clock")
        val search = SemanticsMatcher("has the search action") { node ->
            node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == "Search apps" }
        }
        val action = compose.onNode(search).fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        compose.runOnIdle { action.action() }
        assertSearches(1)
    }

    @Test
    fun longPressOpensAMenuThatStartsEditing() {
        show()
        compose.onRoot().performTouchInput { longClick() }
        assertEquals(pageMenu, compose.menuItems())
        compose.runOnIdle { assertEquals(0, edits) }
        compose.chooseInMenu("Edit page")
        compose.runOnIdle { assertEquals(1, edits) }
        assertFalse(compose.isMenuOpen())
    }

    @Test
    fun longPressOnTheDotsStartsEditing() {
        pageId = "apps"
        show()
        compose.onNodeWithContentDescription("Page 2 of 3").performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.runOnIdle { assertEquals("apps" to 1, pageId to edits) }
    }

    @Test
    fun longPressOnATabStartsEditingThatPage() {
        show(tabs)
        compose.onNodeWithText("Apps").performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("The page stays", null to 0, pageId to edits) }
        compose.chooseInMenu("Edit page")
        compose.runOnIdle { assertEquals("apps" to 1, pageId to edits) }
    }

    /** The list takes every long press on it, and a single page has no dots, so the margins are what is left. */
    @Test
    fun longPressOnTheMarginOfASinglePageStartsEditing() {
        showModules(ModuleIds.APP_LIST)
        compose.onRoot().performTouchInput { longClick(centerLeft + Offset(4f, 0f)) }
        compose.chooseInMenu("Edit page")
        compose.runOnIdle { assertEquals(1, edits) }
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    @Test
    fun listFillsTheRestOfThePageAndAHiddenModuleLeavesNoGap() {
        showModules("clock", "hidden", ModuleIds.APP_LIST)
        val list = compose.onNodeWithTag("list").getUnclippedBoundsInRoot()
        // Ten lines of rows with nine gaps of 16. The hidden module gives its row to nobody.
        val row = (780 + 16) / 10f
        assertEquals(2 * row, list.top.value, 1f)
        assertEquals(780 - row, list.bottom.value, 1f)
    }

    private val halves = Layout(
        pages = listOf(
            Page(
                "1",
                modules = listOf(
                    ModuleInstance("a", "half", size = ModuleSize(6, ModuleWidth.Half)),
                    ModuleInstance("b", "half", size = ModuleSize(9, ModuleWidth.Half)),
                    ModuleInstance("c", "current_book", size = ModuleSize(9)),
                    ModuleInstance("d", "last", size = ModuleSize(3))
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
        assertEquals((360 - 60 - 24 - 16) / 2f, (left.right - left.left).value, 1f)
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
                modules = listOf("clock", "current_book", ModuleIds.APP_LIST, "last").map {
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
