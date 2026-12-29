package dev.migpbor.breu.core.edit

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LINE_ROWS
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.cells
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.core.module.placing
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class StackEditorTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeModule(
        override val id: String,
        override val name: Int,
        override val description: Int,
        minimum: Int = 2,
        override val permissions: Set<String> = emptySet()
    ) : BreuModule {
        override val sizes =
            ModuleSizes(ModuleSize(minimum * LINE_ROWS), default = ModuleSize(maxOf(minimum, 3) * LINE_ROWS))
        override val settings = emptyList<Setting<*>>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Text(List(20) { "$id ${it + 1}" }.joinToString("\n"), modifier, style = BreuTheme.typography.body)
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock", R.string.clock, R.string.clock_description),
            FakeModule("favorites", R.string.favorites, R.string.favorites_description, minimum = 4),
            FakeModule(
                "widget",
                R.string.widget,
                R.string.widget_description,
                permissions = setOf("a.permission")
            )
        )
    )

    private fun module(id: String, rows: Int) = ModuleInstance(id, id, size = ModuleSize(rows * LINE_ROWS))

    private val apart = Layout(
        pages = listOf(
            Page("1", "One", listOf(module("clock", 3), module("favorites", 4), module("widget", 3))),
            Page("2", "Two")
        )
    )

    /** The favorites are visible. */
    private val stacked = apart.placing(Placement.Stack("favorites", onto = "clock"), registry).saved()
    private var layout by mutableStateOf(apart)
    private var asked = emptySet<String>()

    private fun Layout.saved() = repaired().fitted(registry)

    private fun places(page: Int = 0) = compose.runOnIdle {
        registry.cells(layout.pages[page]).map { cell ->
            cell.modules.map { it.instance.id } to
                cell.size.rows / LINE_ROWS
        }
    }

    private fun shown() = compose.runOnIdle { registry.cells(layout.pages[0]).first().shown.instance.id }

    @Composable
    private fun Screen(darkTheme: Boolean) = BreuTheme(darkTheme = darkTheme) {
        EditScreen(
            layout = layout,
            registry = registry,
            pageId = "1",
            saveFailures = 0,
            layoutWasReset = false,
            onDismissReset = {},
            // As the store does.
            onChange = { change, _ -> layout = change(layout).saved() },
            onRemoveModule = { id, _ -> layout = layout.removing(id).saved() },
            onDeletePage = {},
            onRequestPermissions = { asked = it },
            onSetUp = {},
            onOpenSettings = {},
            onClose = {}
        )
    }

    private fun show(layout: Layout, darkTheme: Boolean = true) {
        this.layout = layout
        compose.setContent { Screen(darkTheme) }
    }

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private val stackRow = "Clock and Favorites"

    @Test
    fun aModuleOfThePageJoinsAnother() {
        show(apart)
        click("Clock")
        click("Stack another module here")
        compose.onNodeWithText("Stack with Clock").assertIsDisplayed()
        compose.onNodeWithText("On this page").assertIsDisplayed()
        // The first one is the module on the page, and the second a new one.
        compose.onAllNodes(hasText("Favorites"))[0].performClick()
        assertEquals(listOf(listOf("clock", "favorites") to 4, listOf("widget") to 3), places())
        compose.onNodeWithText(stackRow).assertIsDisplayed()
    }

    @Test
    fun aNewModuleJoinsAStackUntilItIsFull() {
        show(stacked)
        click(stackRow)
        click("Stack another module here")
        compose.onAllNodes(hasText("Widget"))[1].performScrollTo().performClick()
        assertEquals(listOf(listOf("clock", "favorites", "widget_1") to 4, listOf("widget") to 3), places())
        compose.runOnIdle { assertEquals(setOf("a.permission"), asked) }
        compose.onNodeWithContentDescription("Move Widget up").assertIsEnabled()
        compose.onNodeWithText("Stack another module here").assertDoesNotExist()
    }

    @Test
    fun aStackIsReorderedInside() {
        show(stacked)
        click(stackRow)
        compose.onNodeWithContentDescription("Move Favorites up").performClick()
        assertEquals(listOf("favorites", "clock"), places().first().first)
        assertEquals("favorites", shown())
    }

    @Test
    fun aStackIsReorderedOnThePageAndHasNoRemoveButton() {
        show(stacked)
        compose.onNodeWithContentDescription("Remove $stackRow").assertDoesNotExist()
        compose.onNodeWithContentDescription("Move $stackRow down").performClick()
        assertEquals(listOf(listOf("widget") to 3, listOf("clock", "favorites") to 4), places())
    }

    @Test
    fun buttonsChangeTheVisibleModule() {
        show(stacked)
        click(stackRow)
        compose.onNodeWithText("Next module").assertIsNotEnabled()
        click("Previous module")
        assertEquals("clock", shown())
        compose.onNodeWithText("Showing: Clock, module 1 of 2").assertIsDisplayed()
        compose.onNodeWithText("Previous module").assertIsNotEnabled()
        click("Next module")
        assertEquals("favorites", shown())
    }

    @Test
    fun aModuleLeavesTheStack() {
        show(stacked)
        click(stackRow)
        click("Clock")
        // They belong to the whole stack.
        compose.onNodeWithText("Change size").assertDoesNotExist()
        compose.onNodeWithText("Move to another page").assertDoesNotExist()
        click("Take out of the stack")
        assertEquals(listOf(listOf("favorites") to 4, listOf("clock") to 3, listOf("widget") to 3), places())
        compose.onNodeWithText("Edit: One").assertIsDisplayed()
    }

    @Test
    fun aModuleWithoutRoomOutsideTheStackAsks() {
        val full = stacked.placing(Placement.Resize("widget", ModuleSize(18)), registry).saved()
        show(full)
        click(stackRow)
        click("Clock")
        click("Take out of the stack")
        compose.onNodeWithText("Clock needs 6 more rows.").assertIsDisplayed()
        click("Cancel")
        compose.runOnIdle { assertEquals(full, layout) }
        click("Clock")
        click("Take out of the stack")
        click("Put Clock on a new page")
        assertEquals(listOf(listOf("favorites") to 4, listOf("widget") to 6), places())
        assertEquals(listOf(listOf("clock") to 4), places(page = 1))
    }

    @Test
    fun aStackIsResizedAsOneDownToTheLargestMinimum() {
        show(stacked)
        click(stackRow)
        click("Change size")
        compose.onNodeWithContentDescription("$stackRow, 12 of 30 rows, full width").assertIsSelected()
        compose.onNodeWithText("Smaller").assertIsNotEnabled()
        compose.onNodeWithText("Larger").performClick()
        assertEquals(listOf(listOf("clock", "favorites") to 5, listOf("widget") to 3), places())
        assertEquals("favorites", shown())
    }

    @Test
    fun aStackMovesToAnotherPageAsOne() {
        show(stacked)
        click(stackRow)
        click("Move to another page")
        compose.onNodeWithText("Move $stackRow").assertIsDisplayed()
        click("Two")
        assertEquals(listOf(listOf("widget") to 3), places())
        assertEquals(listOf(listOf("clock", "favorites") to 4), places(page = 1))
        compose.onNodeWithText("Edit: One").assertIsDisplayed()
    }

    @Test
    fun theStackStaysOpenAfterRecreation() {
        layout = stacked
        val tester = StateRestorationTester(compose)
        tester.setContent { Screen(darkTheme = true) }
        click(stackRow)
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Showing: Favorites, module 2 of 2").assertIsDisplayed()
    }

    private fun capture(name: String, theme: String, vararg clicks: String) {
        show(stacked, darkTheme = theme == "dark")
        clicks.forEach(::click)
        compose.captureScreen("edit_${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
    }

    @Test
    fun pageDark() = capture("page_with_stack", "dark")

    @Test
    fun pageLight() = capture("page_with_stack", "light")

    @Test
    fun stackDark() = capture("stack", "dark", stackRow)

    @Test
    fun stackLight() = capture("stack", "light", stackRow)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextStackDark() = capture("stack_large_text_pt", "dark", "Relógio e Favoritos")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextStackLight() = capture("stack_large_text_pt", "light", "Relógio e Favoritos")

    @Test
    fun choiceDark() = capture("stack_choice", "dark", stackRow, "Stack another module here")

    @Test
    fun choiceLight() = capture("stack_choice", "light", stackRow, "Stack another module here")

    @Test
    fun resizeDark() = capture("resize_stack", "dark", stackRow, "Change size")

    @Test
    fun resizeLight() = capture("resize_stack", "light", stackRow, "Change size")
}
