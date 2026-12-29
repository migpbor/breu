package dev.migpbor.breu.core.edit

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.fitted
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
class ResizeTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeModule(
        override val id: String,
        override val name: Int,
        override val description: Int,
        minimum: ModuleSize,
        private val smallest: DpSize = DpSize.Zero,
        override val permissions: Set<String> = emptySet()
    ) : BreuModule {
        override val sizes = ModuleSizes(minimum, default = ModuleSize(9))
        override val settings = emptyList<Setting<*>>()

        override fun smallestContent(settings: ModuleSettings) = smallest

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) =
            Text(List(20) { "Line ${it + 1}" }.joinToString("\n"), modifier, style = BreuTheme.typography.body)
    }

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("clock", R.string.clock, R.string.clock_description, ModuleSize(6)),
            FakeModule(
                "favorites",
                R.string.favorites,
                R.string.favorites_description,
                ModuleSize(6, ModuleWidth.Half),
                permissions = setOf("a.permission")
            ),
            // Needs 10 rows of about 24 dp.
            FakeModule(
                "widget",
                R.string.widget,
                R.string.widget_description,
                ModuleSize(6, ModuleWidth.Half),
                DpSize(200.dp, 220.dp)
            )
        )
    )

    private fun module(id: String, rows: Int) = ModuleInstance(id, id, size = ModuleSize(rows * LINE_ROWS))

    /** The first page has two free rows and the second one none. */
    private var layout by mutableStateOf(
        Layout(
            pages = listOf(
                Page("1", "One", listOf(module("clock", 2), module("favorites", 3), module("widget", 3))),
                Page("2", "Two", listOf(module("clock", 5).copy(id = "clock_2"), module("widget", 5).copy(id = "w2")))
            )
        )
    )
    private var canSave = true
    private var asked = emptySet<String>()

    private fun sizes(page: Int = 0) =
        compose.runOnIdle { layout.pages[page].modules.associate { it.id to it.size?.rows } }

    @Composable
    private fun Screen(pageId: String, darkTheme: Boolean) = BreuTheme(darkTheme = darkTheme) {
        EditScreen(
            layout = layout,
            registry = registry,
            pageId = pageId,
            saveFailures = 0,
            layoutWasReset = false,
            onDismissReset = {},
            // As the store does.
            onChange = { change, onFailed -> if (canSave) layout = change(layout).fitted(registry) else onFailed() },
            onRemoveModule = { _, _ -> },
            onRequestPermissions = { asked = it },
            onSetUp = {},
            onOpenSettings = {},
            onClose = {}
        )
    }

    private fun show(pageId: String = "1", darkTheme: Boolean = true) = compose.setContent { Screen(pageId, darkTheme) }

    private fun openResize(pageId: String = "1", select: String? = null) {
        show(pageId)
        click("Resize modules")
        if (select != null) compose.onNodeWithContentDescription(select, substring = true).performClick()
    }

    private fun click(text: String) = compose.onNodeWithText(text).performScrollToIfNeeded().performClick()

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollToIfNeeded() = apply {
        try {
            performScrollTo()
        } catch (_: AssertionError) {
            // It is on a screen that does not scroll.
        }
    }

    /** The height of a row on screen, with its gap. */
    private fun rowHeight(): Float {
        val clock = compose.onNodeWithContentDescription("Clock", substring = true).getUnclippedBoundsInRoot()
        val next = compose.onNodeWithContentDescription("Favorites", substring = true).getUnclippedBoundsInRoot()
        return (next.top - clock.top).value * compose.density.density / 6
    }

    private fun drag(distance: Float, drop: Boolean = true) = compose.onNodeWithTag("resize handle").performTouchInput {
        down(center)
        // The start of a drag, which counts from where the finger went down only after the touch slop.
        val slop = viewConfiguration.touchSlop * if (distance > 0) 1 else -1
        moveBy(Offset(0f, slop))
        repeat(10) { moveBy(Offset(0f, distance / 10)) }
        if (drop) up()
    }

    @Test
    fun draggingTheEdgeSnapsToRowsAndSavesOnlyAfterTheDrop() {
        openResize()
        val row = rowHeight()
        drag(row * 4.7f, drop = false)
        compose.onNodeWithText("11 of 30 rows, full width").assertIsDisplayed()
        assertEquals(6, sizes()["clock"])
        compose.onNodeWithTag("resize handle").performTouchInput { up() }
        assertEquals(mapOf("clock" to 11, "favorites" to 9, "widget" to 9), sizes())

        drag(-row * 15)
        assertEquals("Not below the minimum", mapOf("clock" to 6, "favorites" to 9, "widget" to 9), sizes())
    }

    @Test
    fun neighborsMoveAndNothingOverlapsDuringADragThatGoesTooFar() {
        openResize()
        drag(rowHeight() * 15, drop = false)
        val places = listOf("Clock", "Favorites", "Widget").map {
            compose.onNodeWithContentDescription(it, substring = true).getUnclippedBoundsInRoot()
        }
        places.zipWithNext { above, below -> assertTrue("$above over $below", above.bottom <= below.top + 1.dp) }
        compose.onNodeWithContentDescription("Clock, 12 of 30 rows, full width").assertIsSelected()
    }

    @Test
    fun buttonsAndScreenReaderActionsDoTheSame() {
        openResize(select = "Favorites")
        click("Larger")
        assertEquals(12, sizes()["favorites"])
        click("Smaller")
        click("Smaller")
        assertEquals(6, sizes()["favorites"])
        compose.onNodeWithText("Smaller").assertIsNotEnabled()

        val actions = compose.onNodeWithContentDescription("Favorites", substring = true)
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Larger"), actions.map { it.label })
        compose.runOnIdle { actions.single().action() }
        assertEquals(9, sizes()["favorites"])
    }

    @Test
    fun halfWidthOnlyWhereTheModuleAndItsContentWork() {
        openResize()
        compose.onNodeWithText("Use half width").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Widget", substring = true).performClick()
        // It needs 200 dp.
        compose.onNodeWithText("Use half width").assertIsNotEnabled()

        compose.onNodeWithContentDescription("Favorites", substring = true).performClick()
        click("Use half width")
        compose.onNodeWithText("9 of 30 rows, half width").assertIsDisplayed()
        click("Use full width")
        compose.onNodeWithText("Use half width").assertIsEnabled()
        compose.runOnIdle { assertEquals(ModuleSize(9), layout.pages[0].modules[1].size) }
    }

    @Test
    fun aModuleStopsAtTheSmallestSizeOfItsContent() {
        openResize(select = "Widget")
        // Already lower than its content needs, so it can only grow.
        compose.onNodeWithText("Smaller").assertIsNotEnabled()
        click("Larger")
        click("Larger")
        drag(-rowHeight() * 15)
        assertEquals(10, sizes()["widget"])
    }

    @Test
    fun aSizeThatCouldNotBeSavedGoesBack() {
        canSave = false
        openResize()
        drag(rowHeight() * 3.6f)
        compose.onNodeWithText("6 of 30 rows, full width").assertIsDisplayed()
    }

    @Test
    fun theSettingsOfAModuleOpenItsSize() {
        show()
        click("Favorites")
        click("Change size")
        compose.onNodeWithContentDescription("Favorites, 9 of 30 rows, full width").assertIsSelected()
        click("Done")
        compose.onNodeWithText("Change size").assertIsDisplayed()
    }

    @Test
    fun aFullPageOffersTwoChoicesAndCancelChangesNothing() {
        val before = layout
        openResize("2")
        click("Larger")
        compose.onNodeWithText("No room on this page").assertIsDisplayed()
        compose.onNodeWithText("Clock needs 3 more rows.").assertIsDisplayed()
        compose.onNodeWithText("Make another module smaller").assertIsDisplayed()
        compose.onNodeWithText("Put Clock on a new page").assertIsDisplayed()
        compose.runOnIdle { assertEquals(before, layout) }
        click("Cancel")
        compose.runOnIdle { assertEquals(before, layout) }

        click("Larger")
        compose.onNodeWithText("From 15 to 12 rows").performClick()
        assertEquals(mapOf("clock_2" to 18, "w2" to 12), sizes(page = 1))
        compose.onNodeWithText("18 of 30 rows, full width").assertIsDisplayed()

        // The widget cannot go below what it shows.
        click("Larger")
        compose.onNodeWithText("From 12 to 10 rows").performClick()
        compose.onNodeWithText("The other modules are already as small as they can be.").assertIsDisplayed()
        click("Put Clock on a new page")
        compose.onNodeWithContentDescription("Edit: Two").assertIsDisplayed()
        assertEquals(mapOf("w2" to 12), sizes(page = 1))
        assertEquals(mapOf("clock_2" to 21), sizes(page = 2))
    }

    @Test
    fun addingToAFullPageAsksAndOnlyThenRequestsPermissions() {
        val before = layout
        show("2")
        click("Add module")
        click("Add here anyway")
        click("Favorites")
        compose.onNodeWithText("Favorites needs 6 more rows.").assertIsDisplayed()
        click("Cancel")
        compose.runOnIdle { assertEquals(before to emptySet<String>(), layout to asked) }

        click("Add module")
        click("Add here anyway")
        click("Favorites")
        // One module is not enough, so the question stays for the rest and nothing is saved yet.
        compose.onNodeWithText("From 15 to 10 rows").performClick()
        compose.onNodeWithText("Favorites needs 1 more row.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(before, layout) }
        compose.onNodeWithText("From 15 to 14 rows").performClick()
        compose.runOnIdle { assertEquals(setOf("a.permission"), asked) }
        assertEquals(mapOf("clock_2" to 14, "w2" to 10, "favorites_1" to 6), sizes(page = 1))
        assertEquals(2, compose.runOnIdle { layout.pages.size })
    }

    @Test
    fun movingToAFullPageAsks() {
        val before = layout
        show()
        click("Clock")
        click("Move to another page")
        click("Two")
        compose.onNodeWithText("Clock needs 6 more rows.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(before, layout) }
    }

    @Test
    fun theQuestionSurvivesRecreation() {
        val tester = StateRestorationTester(compose)
        tester.setContent { Screen("2", darkTheme = true) }
        click("Add module")
        click("Add here anyway")
        click("Favorites")
        compose.onNodeWithText("From 15 to 10 rows").performClick()
        tester.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Favorites needs 1 more row.").assertIsDisplayed()
    }

    /** The first module is being dragged one row down. */
    private fun captureResize(name: String, theme: String, button: String = "Resize modules") {
        show(darkTheme = theme == "dark")
        click(button)
        compose.onNodeWithTag("resize handle").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, height / 10f)) }
        }
        compose.captureScreen("edit_${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
    }

    @Test
    fun resizeDark() = captureResize("resize", "dark")

    @Test
    fun resizeLight() = captureResize("resize", "light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextResizeDark() = captureResize("resize_large_text_pt", "dark", "Mudar tamanhos")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextResizeLight() = captureResize("resize_large_text_pt", "light", "Mudar tamanhos")

    @Test
    @Config(qualifiers = "+w780dp-h360dp-land")
    fun landscapeResizeDark() = captureResize("resize_landscape", "dark")

    private fun captureNoRoom(name: String, theme: String, add: String, module: String) {
        show("2", darkTheme = theme == "dark")
        click(add)
        click(if (add == "Add module") "Add here anyway" else "Adicionar aqui mesmo assim")
        click(module)
        compose.captureScreen("edit_${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
    }

    @Test
    fun noRoomDark() = captureNoRoom("no_room", "dark", "Add module", "Favorites")

    @Test
    fun noRoomLight() = captureNoRoom("no_room", "light", "Add module", "Favorites")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextNoRoomDark() = captureNoRoom("no_room_large_text_pt", "dark", "Adicionar módulo", "Favoritos")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextNoRoomLight() = captureNoRoom("no_room_large_text_pt", "light", "Adicionar módulo", "Favoritos")
}
