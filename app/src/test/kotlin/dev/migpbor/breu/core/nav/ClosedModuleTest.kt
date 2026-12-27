package dev.migpbor.breu.core.nav

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.screenImage
import dev.migpbor.breu.ui.theme.AllClosed
import dev.migpbor.breu.ui.theme.ArrangedModule
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.PageArrangementVariant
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
class ClosedModuleTest {
    @get:Rule
    val compose = createComposeRule()

    /** How many times each full content ran, and which ones are on the page now. */
    private val runs = mutableListOf<String>()
    private val working = mutableListOf<String>()

    private inner class FakeModule(
        override val id: String,
        override val name: Int,
        private val summary: ModuleSummary,
        override val neverCloses: Boolean = false,
        override val asksToStartOpen: Boolean = false
    ) : BreuModule {
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(2), default = ModuleSize(2))
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = summary

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) {
            runs += id
            DisposableEffect(Unit) {
                working += id
                onDispose { working -= id }
            }
            if (summary != ModuleSummary.Hidden) {
                Text("Content of $id", modifier.fillMaxHeight(), style = BreuTheme.typography.body)
            }
        }
    }

    private fun registry(asks: Boolean = false) = ModuleRegistry(
        listOf(
            FakeModule("clock", R.string.clock, ModuleSummary.Line("09:41")),
            FakeModule("hidden", R.string.gesture_tips, ModuleSummary.Hidden),
            FakeModule("book", R.string.current_book, ModuleSummary.Line(LONG), asksToStartOpen = asks),
            FakeModule("widget", R.string.widget, ModuleSummary.NameOnly),
            FakeModule("list", R.string.app_list, ModuleSummary.NameOnly, neverCloses = true)
        )
    )

    private var theme by mutableStateOf(AllClosed.theme)
    private var registry by mutableStateOf(registry())

    private fun show(
        vararg modules: ModuleInstance = arrayOf("clock", "hidden", "book", "widget", "list")
            .map { ModuleInstance(it, it) }.toTypedArray(),
        variants: PageArrangementVariant = AllClosed
    ) {
        val layout = Layout(pages = listOf(Page("1", modules = modules.toList()), Page("2")))
        val slots = AllClosed.registry.copy(
            pageArrangement = (AllClosed.registry.pageArrangement + variants).distinct()
        )
        compose.setContent {
            BreuTheme(theme = theme, registry = slots) {
                NavigationHost(layout, registry, null, {}, {}, {}, {})
            }
        }
        compose.waitForIdle()
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    @Test
    fun aClosedModuleDoesNotRunItsFullContent() {
        show()
        // Not even once before it closes.
        assertEquals(setOf("list"), runs.toSet())
        assertEquals(listOf("list"), working)
        compose.onNodeWithText("09:41").assertIsDisplayed()

        compose.runOnIdle { theme = DefaultTheme }
        compose.runOnIdle { assertEquals(setOf("clock", "hidden", "book", "widget", "list"), working.toSet()) }
        compose.onNodeWithText("09:41").assertDoesNotExist()

        compose.runOnIdle { theme = AllClosed.theme }
        compose.runOnIdle { assertEquals(listOf("list"), working) }
    }

    @Test
    fun aModuleThatNeverClosesIsAlwaysOpen() {
        show()
        compose.onNodeWithText("Content of list").assertIsDisplayed()
        compose.onNodeWithText("App list").assertDoesNotExist()
    }

    /** Each closed line is as tall as a touch, with the gap of the page and nothing in the place of the hidden one. */
    @Test
    fun closedModulesTakeOneLineAndAHiddenOneNothing() {
        show()
        compose.onNodeWithText("Gesture tips").assertDoesNotExist()
        val tops = listOf("Clock", "Current book", "Widget").map(::top)
        assertEquals(LINE, tops[1] - tops[0], 1f)
        assertEquals(LINE, tops[2] - tops[1], 1f)
        assertEquals(3 * LINE, top("Content of list"), 1f)
    }

    /** The name and the summary together, and the summary whole although it is cut on screen. */
    @Test
    fun aClosedLineIsReadOnce() {
        show()
        fun read(name: String) = compose.onNodeWithText(name).fetchSemanticsNode()
            .config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("Clock", "09:41"), read("Clock"))
        assertEquals(listOf("Current book", LONG), read("Current book"))
        assertEquals(listOf("Widget"), read("Widget"))
    }

    @Test
    fun aLongPressOnAClosedModuleOpensTheMenu() {
        show()
        compose.onNodeWithText("Clock").performTouchInput { longClick() }
        assertTrue(compose.isMenuOpen())
    }

    /** The place stays when the visible module hides itself, so that the next one can be reached. */
    @Test
    fun aClosedStackStillChangesItsModule() {
        val stacked = listOf("clock", "hidden", "book").map { ModuleInstance(it, it, stack = "stack_1") }
        show(*(stacked + ModuleInstance("widget", "widget")).toTypedArray())
        fun next() {
            compose.onRoot().performTouchInput {
                down(Offset(centerX, 24.dp.toPx()))
                repeat(10) { moveBy(Offset(-30f, 0f)) }
                up()
            }
            compose.waitForIdle()
        }
        val below = top("Widget")
        compose.onNodeWithText("Clock").assertIsDisplayed()
        next()
        compose.onNodeWithText("Clock").assertDoesNotExist()
        assertEquals(below, top("Widget"), 0f)
        next()
        compose.onNodeWithText("Current book").assertIsDisplayed()
        assertEquals(below, top("Widget"), 0f)
        assertEquals(emptyList<String>(), runs)
    }

    /** The request reaches the arrangement, and "all open" draws the same page with and without it. */
    @Test
    fun allOpenIgnoresTheRequestToStartOpen() {
        theme = DefaultTheme
        show()
        val without = compose.screenImage()
        compose.runOnIdle { registry = registry(asks = true) }
        val with = compose.screenImage()
        assertTrue("The page changed", without.sameAs(with))
        listOf("clock", "book", "widget", "list").forEach {
            compose.onAllNodesWithText("Content of $it").assertCountEquals(1)
        }
    }

    @Test
    fun anyModuleCanAskToStartOpen() {
        val onlyAsking = object : PageArrangementVariant {
            override val id = "only_asking"

            override fun open(modules: List<ArrangedModule>, opened: String?) =
                modules.filter { it.asksToStartOpen }.map { it.id }.toSet()
        }
        theme = DefaultTheme.copy(id = "asking", slots = DefaultTheme.slots.copy(pageArrangement = onlyAsking.id))
        registry = registry(asks = true)
        show(variants = onlyAsking)
        compose.runOnIdle { assertEquals(setOf("book", "list"), working.toSet()) }
    }

    private companion object {
        const val LONG = "Memórias Póstumas de Brás Cubas, a title that is far too long for a single line, 47% read"

        /** The height of a closed line and of the gap below it, in dp. */
        const val LINE = 48f + 16f
    }
}
