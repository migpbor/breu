package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PageGridTest {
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

    /** "small" takes 2 to 4 lines of rows and works at half width, "tall" 3 to 6, and "list" what is left. */
    private val registry = ModuleRegistry(
        listOf(
            FakeModule("small", ModuleSizes(ModuleSize(6, ModuleWidth.Half), ModuleSize(12))),
            FakeModule("tall", ModuleSizes(ModuleSize(9), ModuleSize(18))),
            FakeModule("list", ModuleSizes(ModuleSize(9), ModuleSize(9), fillsPage = true))
        )
    )

    private fun page(vararg modules: Pair<String, ModuleSize?>) = Page(
        "1",
        modules = modules.mapIndexed { index, (id, size) -> ModuleInstance("$id$index", id, size = size) }
    )

    private fun cells(vararg modules: Pair<String, ModuleSize?>) = registry.cells(page(*modules))

    /** In lines, as everything here is a whole number of them. */
    private fun List<GridCell>.sizes() = map { it.size.rows / LINE_ROWS }

    private fun half(rows: Int) = ModuleSize(rows * LINE_ROWS, ModuleWidth.Half)

    @Test
    fun aModuleWithoutASizeGetsTheDefaultAndAListWhatIsLeft() {
        assertEquals(listOf(4, 6), cells("small" to null, "list" to null).sizes())
        assertEquals(
            "A size that was chosen stays",
            listOf(4, 3),
            cells("small" to null, "list" to ModuleSize(9)).sizes()
        )
        assertEquals("Only the last list grows", listOf(3, 7), cells("list" to null, "list" to null).sizes())
    }

    @Test
    fun aSizeThatTheModuleDoesNotWorkAtBecomesTheClosest() {
        val cells = cells("small" to ModuleSize(-9), "tall" to half(99))
        assertEquals(listOf(ModuleSize(6), ModuleSize(30)), cells.map { it.size })
    }

    @Test
    fun onlyHalvesInARowShareALine() {
        val lines = cells(
            "small" to half(2),
            "small" to half(3),
            "small" to half(2),
            "tall" to null,
            "small" to half(2)
        )
            .lines()
        assertEquals(listOf(listOf(2, 3), listOf(2), listOf(6), listOf(2)), lines.map { it.sizes() })
        assertEquals(3, lines.first().rows / LINE_ROWS)
    }

    @Test
    fun modulesShrinkBeforeAnyMoves() {
        assertEquals(listOf(listOf(4, 6)), cells("small" to null, "tall" to null).fit(30).map { it.sizes() })
        assertEquals(
            listOf(listOf(3, 4, 3)),
            cells("small" to null, "tall" to null, "list" to null).fit(30).map {
                it.sizes()
            }
        )
        assertEquals(listOf(listOf(2, 3)), cells("small" to null, "tall" to null).fit(15).map { it.sizes() })
    }

    @Test
    fun whatDoesNotFitGoesInOrderToTheNextScreen() {
        val screens = cells("tall" to null, "small" to null, "tall" to null, "small" to null).fit(15)
        assertEquals(listOf(listOf(3, 2), listOf(3, 2)), screens.map { it.sizes() })
        assertEquals(listOf("tall0", "small1", "tall2", "small3"), screens.flatten().map { it.id })
    }

    @Test
    fun aScreenWithLessThanTheMinimumShowsOneModule() =
        assertEquals(listOf(listOf(2), listOf(2)), cells("tall" to null, "tall" to null).fit(6).map { it.sizes() })

    @Test
    fun halvesStayTogetherWhenTheyShrinkOrMove() {
        val screens = cells("tall" to null, "small" to half(4), "small" to half(3)).fit(12)
        assertEquals(listOf(listOf(4), listOf(4, 3)), screens.map { it.sizes() })
        val together = cells("tall" to ModuleSize(24), "small" to half(4), "small" to half(2)).fit(30).single()
        assertEquals(10, together.lines().sumOf { it.rows } / LINE_ROWS)
        assertEquals(2, together.last().size.rows / LINE_ROWS)
    }

    @Test
    fun anEmptyPageAndOneOfUnknownModulesStay() {
        val layout = Layout(pages = listOf(Page("1"), page("future" to null, "future" to ModuleSize(60))))
        assertEquals(layout, layout.fitted(registry))
        assertTrue(registry.cells(layout.pages[1]).fit(30).isEmpty())
    }

    @Test
    fun everyDeclaredSizeIsChecked() = listOf(
        { ModuleSizes(ModuleSize(0), ModuleSize(1)) },
        { ModuleSizes(ModuleSize(3), ModuleSize(2)) },
        { ModuleSizes(ModuleSize(9), ModuleSize(31)) },
        { ModuleSizes(ModuleSize(9), half(3)) }
    ).forEach { assertThrows(IllegalArgumentException::class.java) { it() } }

    /** The default first page has places that are not whole lines. */
    @Test
    fun placesOfOtherHeightsLeaveNoRowEmptyWhenTheyShrink() {
        val cells = cells("small" to ModuleSize(8), "tall" to ModuleSize(12), "list" to ModuleSize(10)).fit(24).single()
        assertEquals(24, cells.lines().sumOf { it.rows })
        assertTrue(cells.all { it.size.rows >= it.minimumRows })
    }
}
