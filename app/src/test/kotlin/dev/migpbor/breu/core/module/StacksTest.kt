package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StacksTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeModule(override val id: String, override val sizes: ModuleSizes) : BreuModule {
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val permissions = emptySet<String>()

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
    }

    /** "small" also works at half width, heights are in lines of rows, "tall" needs 5 and "list" takes what is left. */
    private val registry = ModuleRegistry(
        listOf(
            FakeModule("small", ModuleSizes(ModuleSize(6, ModuleWidth.Half), ModuleSize(9))),
            FakeModule("tall", ModuleSizes(ModuleSize(15), ModuleSize(18))),
            FakeModule("list", ModuleSizes(ModuleSize(9), ModuleSize(9), fillsPage = true))
        )
    )

    private fun module(id: String, moduleId: String, rows: Int?, width: ModuleWidth = ModuleWidth.Full) =
        ModuleInstance(
            id,
            moduleId,
            settings = ModuleSettings(mapOf("of" to JsonPrimitive(id))),
            size = rows?.let { ModuleSize(it * LINE_ROWS, width) }
        )

    private fun small(id: String, rows: Int, width: ModuleWidth = ModuleWidth.Full) = module(id, "small", rows, width)

    private fun layout(vararg modules: ModuleInstance) =
        Layout(pages = listOf(Page("1", modules = modules.toList()), Page("2")))

    /** As the store does with every change. */
    private fun Layout.saved() = repaired().fitted(registry)

    private fun Layout.after(vararg placements: Placement) =
        placements.fold(saved()) { layout, placement -> layout.placing(placement, registry).saved() }

    private fun Layout.cells(page: Int = 0) = registry.cells(pages[page])

    /** The ids of each place. */
    private fun Layout.places(page: Int = 0) = cells(page).map { cell -> cell.modules.map { it.instance.id } }

    private val three = layout(small("a", 3), small("b", 2), small("c", 4))
    private val stacked = three.after(Placement.Stack("c", onto = "a"))

    @Test
    fun aModuleTakesThePlaceOfAnotherAndItsSize() {
        assertEquals(listOf(listOf("a", "c"), listOf("b")), stacked.places())
        assertEquals(listOf(3, 2), stacked.cells().map { it.size.rows / LINE_ROWS })
        assertEquals("The one that came is visible", "c", stacked.cells()[0].shown.instance.id)
        assertEquals(setOf(ModuleSize(9)), stacked.cells()[0].modules.map { it.instance.size }.toSet())
    }

    @Test
    fun aNewModuleCanStartInAStack() {
        val add = Placement.Add("small", "1", onto = "b")
        assertFalse(three.lacksRoomFor(add, registry))
        assertEquals(listOf(listOf("a"), listOf("b", "small_1"), listOf("c")), three.after(add).places())
    }

    @Test
    fun aStackHoldsThreeModules() {
        val full = stacked.after(Placement.Stack("b", onto = "c"))
        assertEquals(listOf(listOf("a", "c", "b")), full.places())
        assertEquals(full, full.adding("2", "small").after(Placement.Stack("small_1", onto = "a")).removing("small_1"))
        assertEquals(full, full.after(Placement.Stack("a", onto = "b")))
    }

    @Test
    fun theMinimumIsTheLargestOfItsModules() {
        val layout = layout(small("a", 2, ModuleWidth.Half), small("b", 3), module("t", "tall", 5))
        val cell = layout.after(Placement.Stack("t", onto = "a")).cells().first()
        assertEquals(ModuleSize(15) to 15, cell.size to cell.minimumRows)
        assertEquals("Only full width works for both", ModuleWidth.Full, cell.sizes.minimum.width)

        val halves = layout.after(Placement.Stack("b", onto = "a")).cells().first()
        assertEquals(ModuleSize(6, ModuleWidth.Half), halves.size)
        assertEquals(ModuleSize(15), layout.after(Placement.Stack("t", "a"), resize("a", 1)).cells().first().size)
    }

    private fun resize(id: String, rows: Int) = Placement.Resize(id, ModuleSize(rows * LINE_ROWS))

    @Test
    fun aModuleThatMakesTheStackTallerNeedsRoom() {
        val full = layout(small("a", 2), small("b", 8)).copy(
            pages = listOf(Page("1", modules = listOf(small("a", 2), small("b", 8))), Page("2"))
        )
        val add = Placement.Add("tall", "1", onto = "a")
        assertTrue(full.lacksRoomFor(add, registry))
        assertEquals(3 * LINE_ROWS, registry.rowsMissing(full.placing(add, registry).pages[0]))
        val shrink = registry.shrinks(full.placing(add, registry).pages[0], "tall_1") { it.minimumRows }.single()
        assertEquals("b" to 5, shrink.cells.single().id to shrink.rows / LINE_ROWS)

        val apart = full.placingOnNewPage(add, registry).saved()
        assertEquals(listOf(listOf("a"), listOf("b")), apart.places())
        assertEquals(listOf(listOf("tall_1")) to 6, apart.places(1) to apart.cells(1).single().size.rows / LINE_ROWS)
    }

    @Test
    fun nothingIsLostWhenAStackIsUndone() {
        val undone = stacked.after(Placement.Unstack("a"))
        assertEquals(listOf(listOf("c"), listOf("a"), listOf("b")), undone.places())
        assertEquals(
            three.instances.associate { it.id to it.settings },
            undone.instances.associate { it.id to it.settings }
        )
        assertTrue(undone.instances.all { it.stack == null && !it.shown })
    }

    @Test
    fun aModuleThatLeavesTakesTheFreeRowsOrAsks() {
        fun leaving(others: Int) = layout(small("a", 4), small("c", 2), small("b", others))
            .after(Placement.Stack("c", onto = "a"))
        val lower = leaving(others = 3).after(Placement.Unstack("c"))
        assertEquals(listOf(4, 3, 3), lower.cells().map { it.size.rows / LINE_ROWS })

        val full = leaving(others = 4).after(resize("b", 5))
        assertTrue(full.lacksRoomFor(Placement.Unstack("c"), registry))
        val apart = full.placingOnNewPage(Placement.Unstack("c"), registry).saved()
        assertEquals(listOf(listOf("a"), listOf("b")), apart.places())
        assertEquals(listOf("c") to 4, apart.places(1).single() to apart.cells(1).single().size.rows / LINE_ROWS)
    }

    @Test
    fun aRemovedModuleLeavesTheOthersInThePlace() {
        val left = stacked.removing("c").saved()
        assertEquals(listOf(listOf("a"), listOf("b")), left.places())
        assertEquals(null, left.instances.first().stack)
    }

    @Test
    fun aStackMovesAsOneAndKeepsItsVisibleModule() {
        val below = stacked.after(Placement.Reorder("a", "1", listOf("b", "a")))
        assertEquals(listOf(listOf("b"), listOf("a", "c")), below.places())
        val moved = below.after(Placement.Move("a", "2"))
        assertEquals(listOf(listOf("b")) to listOf(listOf("a", "c")), moved.places(0) to moved.places(1))
        assertEquals("c" to 3, moved.cells(1).single().let { it.shown.instance.id to it.size.rows / LINE_ROWS })
        assertEquals(moved.places(1), stacked.placingOnNewPage(resize("c", 10), registry).saved().places(1))
    }

    @Test
    fun aStackHasOneSizeAndKeepsItsVisibleModule() {
        val resized = stacked.after(resize("a", 6))
        assertEquals(listOf(6, 6), resized.cells()[0].modules.map { it.instance.size?.rows?.div(LINE_ROWS) })
        assertEquals("c", resized.cells()[0].shown.instance.id)
        assertEquals(resized, stacked.after(resize("c", 6)))
    }

    @Test
    fun theOrderInsideAStackChangesNothingElse() {
        val reordered = stacked.reorderingStack(listOf("c", "a")).saved()
        assertEquals(listOf(listOf("c", "a"), listOf("b")), reordered.places())
        assertEquals("c", reordered.cells()[0].shown.instance.id)
    }

    @Test
    fun onlyTheModulesOfAStackCanBeShown() {
        assertEquals("a", stacked.showing("a").saved().cells()[0].shown.instance.id)
        assertEquals(stacked, stacked.showing("b").saved())
    }

    @Test
    fun aListGetsTheSizeOfItsPlaceInsideAStack() {
        val layout = layout(small("a", 3), module("l", "list", null))
        assertEquals(listOf(7), layout.after(Placement.Stack("a", onto = "l")).cells().map { it.size.rows / LINE_ROWS })
        assertEquals(listOf(3), layout.after(Placement.Stack("l", onto = "a")).cells().map { it.size.rows / LINE_ROWS })
    }

    @Test
    fun aStackThatDoesNotFitGoesWholeToTheNextPage() {
        fun inStack(id: String, moduleId: String) = module(id, moduleId, 5).copy(stack = "stack_1")
        val fitted = layout(
            module("t", "tall", 5),
            module("u", "tall", 5),
            inStack("future", "unknown"),
            inStack("x", "small"),
            inStack("y", "tall")
        ).saved()
        assertEquals(listOf("future", "x", "y"), fitted.pages[1].modules.map { it.id })
        assertEquals(fitted, fitted.saved())
    }

    /** From a damaged file, or one that another version changed. */
    @Test
    fun aBrokenStackIsRepaired() {
        fun inStack(id: String, stack: String) = small(id, 2).copy(stack = stack, shown = true)
        val broken = layout(
            inStack("a", "s"),
            small("b", 2),
            inStack("c", "s"),
            inStack("d", "s"),
            inStack("e", "s"),
            inStack("f", "alone")
        ).repaired()
        assertEquals(listOf("a", "c", "d", "e", "b", "f"), broken.pages[0].modules.map { it.id })
        assertEquals(listOf("s", "s", "s", null, null, null), broken.pages[0].modules.map { it.stack })
        assertEquals(listOf("a"), broken.instances.filter { it.shown }.map { it.id })
        assertEquals(broken, broken.repaired())
    }

    private fun <T> withStore(block: suspend (LayoutStore) -> T): T = runBlocking {
        val job = Job()
        try {
            val file = File(folder.root, "layout.json")
            block(LayoutStore(file, { registry }, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun aStackAndItsVisibleModuleSurviveARestart() {
        withStore { store -> store.update { stacked } }
        assertEquals(stacked, withStore { it.layout.first() })
        withStore { store -> store.update { it.showing("a") } }
        val reopened = withStore { it.layout.first() }
        assertEquals(stacked.places(), reopened.places())
        assertEquals("a", reopened.cells()[0].shown.instance.id)
    }
}
