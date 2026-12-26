package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.AppAccess
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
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

    private class FakeModule(override val id: String, private val content: @Composable (Modifier) -> Unit) :
        BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val permissions = emptySet<String>()

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = content(modifier)
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock") { Text("09:41", it, style = BreuTheme.typography.clock) },
            FakeModule("current_book") {
                Column(it) {
                    Text("Dom Casmurro", style = BreuTheme.typography.bookTitle)
                    Text("Machado de Assis · 47%", style = BreuTheme.typography.bodySmall)
                }
            },
            FakeModule(AppAccess.APP_LIST) {
                LazyColumn(it.fillMaxHeight().testTag("list")) {
                    items(100) { index -> Text("App $index", style = BreuTheme.typography.body) }
                }
            },
            FakeModule("tall") { Spacer(it.height(500.dp).testTag("tall")) },
            FakeModule("hidden") { },
            FakeModule("last") { Text("The end", it) }
        )
    )

    private var layout by mutableStateOf(DefaultLayout)
    private var pageId by mutableStateOf<String?>(null)
    private var edits = 0

    private fun show(layout: Layout = DefaultLayout, darkTheme: Boolean = true) {
        this.layout = layout
        compose.setContent {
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

    @Test
    fun listFillsTheRestOfThePage() {
        showModules("clock", "hidden", AppAccess.APP_LIST)
        val clock = compose.onNodeWithText("09:41").getUnclippedBoundsInRoot()
        val list = compose.onNodeWithTag("list").getUnclippedBoundsInRoot()
        // One gap only: the hidden module leaves none.
        assertEquals((clock.bottom + 16.dp).value, list.top.value, 1f)
        assertEquals(compose.onRoot().getUnclippedBoundsInRoot().bottom.value, list.bottom.value, 1f)
    }

    @Test
    fun modulesBelowAListOrPastTheScreenCanBeReached() {
        showModules("tall", AppAccess.APP_LIST, "last")
        assertTrue(compose.onNodeWithTag("list").getUnclippedBoundsInRoot().let { it.bottom - it.top } > 700.dp)
        compose.onNodeWithText("The end").performScrollTo().assertIsDisplayed()
    }
}
