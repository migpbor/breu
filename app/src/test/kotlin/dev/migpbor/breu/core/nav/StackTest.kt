package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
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
import dev.migpbor.breu.core.module.showing
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class StackTest {
    @get:Rule
    val compose = createComposeRule()

    /** The modules that are working now, as one that collects its data does. */
    private val working = mutableListOf<String>()

    private inner class FakeModule(
        override val id: String,
        override val name: Int,
        private val content: @Composable (Modifier) -> Unit
    ) : BreuModule {
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6), default = ModuleSize(9))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) {
            DisposableEffect(Unit) {
                working += id
                onDispose { working -= id }
            }
            content(modifier)
        }
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock", R.string.clock) { Text("09:41", it, style = BreuTheme.typography.clock) },
            FakeModule("list", R.string.app_list) {
                LazyColumn(it.fillMaxHeight().testTag("list")) {
                    items(100) { index -> Text("App $index", style = BreuTheme.typography.body) }
                }
            },
            FakeModule("hidden", R.string.widget) { },
            FakeModule("book", R.string.current_book) { Text("Dom Casmurro", it, style = BreuTheme.typography.body) }
        )
    )

    private fun stacked(id: String) = ModuleInstance(id, id, size = ModuleSize(12), stack = "stack_1")

    /** The second of three pages has a stack of three modules above one that is alone. */
    private var layout by mutableStateOf(
        Layout(
            pages = listOf(
                Page("before"),
                Page(
                    "stack",
                    modules = listOf(
                        stacked("clock"),
                        stacked("list"),
                        stacked("hidden"),
                        ModuleInstance("book", "book", size = ModuleSize(9))
                    )
                ),
                Page("after")
            )
        )
    )
    private var pageId by mutableStateOf<String?>("stack")
    private var edits = 0
    private var searches = 0

    /** Whether what the user shows reaches the layout, as when it is saved. */
    private var saves = true

    private fun show(
        darkTheme: Boolean = true,
        direction: LayoutDirection = LayoutDirection.Ltr,
        theme: Theme = DefaultTheme
    ) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                NavigationHost(
                    layout,
                    registry,
                    pageId,
                    { pageId = it },
                    { edits++ },
                    {},
                    { searches++ },
                    onShow = { if (saves) layout = layout.showing(it) }
                )
            }
        }
    }

    /** One finger that moves by [x] from a point at [y] of the height of the screen. The stack ends at 0.35. */
    private fun swipe(x: Float, y: Float = 0.2f) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, height * y))
            repeat(10) { moveBy(Offset(x / 10, 0f)) }
            up()
        }
        compose.waitForIdle()
    }

    private fun next(y: Float = 0.2f) = swipe(-300f, y)

    private fun previous(y: Float = 0.2f) = swipe(300f, y)

    /** What works on the page of the stack, or the page on screen when it is another one. */
    private fun visible() = compose.runOnIdle { if (pageId == "stack") (working - "book").single() else pageId }

    @Test
    fun aSwipeChangesTheModuleAndThePageOnlyAfterTheLast() {
        show()
        val visited = List(3) {
            next()
            visible()
        }
        assertEquals(listOf("list", "hidden", "after"), visited)
    }

    @Test
    fun aSwipeBackChangesThePageOnlyBeforeTheFirst() {
        layout = layout.showing("hidden")
        show()
        val visited = List(3) {
            previous()
            visible()
        }
        assertEquals(listOf("list", "clock", "before"), visited)
    }

    @Test
    fun aSwipeOutsideTheStackChangesThePage() {
        show()
        next(y = 0.5f)
        assertEquals("after", pageId)
        previous(y = 0.5f)
        // The page comes back with the same module.
        assertEquals("clock", visible())
    }

    /** What an earlier touch on the stack left behind must not count. */
    @Test
    fun onlyTheFingerOnTheStackCounts() {
        show()
        compose.onRoot().performTouchInput {
            down(0, Offset(centerX, height * 0.5f))
            down(1, Offset(centerX, height * 0.2f))
            up(1)
            up(0)
        }
        next(y = 0.5f)
        assertEquals("after", pageId)
    }

    @Test
    fun aSwipeInTabsStaysInTheStack() {
        layout = layout.copy(navigation = NavigationStyle.Tabs)
        show()
        repeat(4) { next() }
        assertEquals("hidden", visible())
        repeat(4) { previous() }
        assertEquals("clock", visible())
    }

    @Test
    fun aSwipeIsMirroredInRightToLeftLanguages() {
        show(direction = LayoutDirection.Rtl)
        previous()
        assertEquals("list", visible())
    }

    @Test
    fun aShortSwipeAndOtherGesturesKeepTheModule() {
        show()
        swipe(-40f)
        compose.onNodeWithText("09:41").performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }
        compose.runOnIdle { assertEquals(1 to 0, searches to edits) }
        compose.onNodeWithText("09:41").performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.runOnIdle { assertEquals(1 to 1, searches to edits) }
        assertEquals("clock", visible())
    }

    @Test
    fun aHiddenModuleDoesNoWork() {
        show()
        compose.runOnIdle { assertEquals(listOf("clock", "book"), working) }
        compose.onNodeWithText("App 0").assertDoesNotExist()
        next()
        compose.runOnIdle { assertEquals(listOf("book", "list"), working) }
        compose.onNodeWithText("09:41").assertDoesNotExist()
    }

    /** The stack keeps its place, or there would be no way back. */
    @Test
    fun aModuleThatHidesItselfLeavesThePlaceToTheStack() {
        show()
        val before = compose.onNodeWithText("Dom Casmurro").getUnclippedBoundsInRoot()
        repeat(2) { next() }
        assertEquals("hidden", visible())
        assertEquals(before, compose.onNodeWithText("Dom Casmurro").getUnclippedBoundsInRoot())
        previous()
        assertEquals("list", visible())
    }

    /** The page does not wait for the file, so quick swipes count one by one. */
    @Test
    fun theModuleChangesBeforeItIsSaved() {
        saves = false
        show()
        repeat(2) { next() }
        assertEquals("hidden", visible())
    }

    @Test
    fun screenReadersHaveTheSameSteps() {
        show()
        fun actions(position: String) = compose.onNodeWithContentDescription(position).assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Next module"), actions("Clock, module 1 of 3").map { it.label })
        val first = actions("Clock, module 1 of 3")
        compose.runOnIdle { first.single().action() }
        val middle = actions("App list, module 2 of 3")
        assertEquals(listOf("Next module", "Previous module"), middle.map { it.label })
        compose.runOnIdle { middle.first().action() }
        assertEquals(listOf("Previous module"), actions("Widget, module 3 of 3").map { it.label })
    }

    @Test
    fun aListInAStackStillScrolls() {
        layout = layout.showing("list")
        show()
        compose.onNodeWithTag("list").performTouchInput { swipeUp() }
        compose.onNodeWithText("App 0").assertDoesNotExist()
        assertEquals("list" to 0, visible() to searches)
    }

    private fun capture(theme: String, shown: String) {
        layout = layout.showing(shown)
        show(darkTheme = theme == "dark")
        compose.captureScreen("stack_${shown}_$theme")
    }

    /** The dots of an open stack are inside its slat, and a stack that is closed is one line. */
    private fun capturePersiana(theme: String) {
        layout = layout.showing("clock")
        show(darkTheme = theme == "dark", theme = Persiana)
        compose.captureScreen("persiana_stack_$theme")
        compose.onNode(hasText("Current book") and hasStateDescription("Closed")).performClick()
        compose.waitForIdle()
        compose.captureScreen("persiana_stack_closed_$theme")
    }

    @Test
    fun persianaDark() = capturePersiana("dark")

    @Test
    fun persianaLight() = capturePersiana("light")

    @Test
    fun firstDark() = capture("dark", "clock")

    @Test
    fun firstLight() = capture("light", "clock")

    @Test
    fun secondDark() = capture("dark", "list")

    @Test
    fun secondLight() = capture("light", "list")

    @Test
    fun hiddenDark() = capture("dark", "hidden")

    @Test
    fun hiddenLight() = capture("light", "hidden")
}
