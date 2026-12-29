package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {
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

    private val registry = ModuleRegistry(
        listOf(
            FakeModule("small", ModuleSizes(ModuleSize(6, ModuleWidth.Half), ModuleSize(9))),
            FakeModule("list", ModuleSizes(ModuleSize(9), ModuleSize(9), fillsPage = true))
        )
    )

    /** Every height here is in whole lines of rows. */
    private fun ModuleSize.lines() = rows / LINE_ROWS

    private fun small(id: String, rows: Int, width: ModuleWidth = ModuleWidth.Full) =
        ModuleInstance(id, "small", size = ModuleSize(rows * LINE_ROWS, width))

    private fun layout(vararg modules: ModuleInstance) =
        Layout(pages = listOf(Page("1", modules = modules.toList()), Page("2")))

    private fun resize(id: String, rows: Int, width: ModuleWidth = ModuleWidth.Full) =
        Placement.Resize(id, ModuleSize(rows * LINE_ROWS, width))

    /** What is saved, after the same repairs as in the store. */
    private fun Layout.sizes() = fitted(registry).pages.map { page ->
        page.modules.associate { it.id to it.size?.lines() }
    }

    private fun shrinks(layout: Layout, subject: String) =
        registry.shrinks(layout.pages[0], subject, minimumRows = { it.minimumRows })

    @Test
    fun aModuleGrowsIntoFreeRowsAndNoOtherChanges() {
        val layout = layout(small("a", 3), small("b", 4))
        assertFalse(layout.lacksRoomFor(resize("a", 6), registry))
        assertTrue(layout.lacksRoomFor(resize("a", 7), registry))
        assertEquals(listOf(mapOf("a" to 6, "b" to 4), emptyMap()), layout.placing(resize("a", 6), registry).sizes())
    }

    @Test
    fun aListThatFillsThePageGivesItsRowsUpToItsMinimum() {
        val layout = layout(small("a", 3), ModuleInstance("l", "list"))
        assertFalse(layout.lacksRoomFor(resize("a", 7), registry))
        assertTrue(layout.lacksRoomFor(resize("a", 8), registry))
    }

    @Test
    fun theFreeRowsAreTheOnesThatANewModuleCanTake() {
        fun free(vararg modules: ModuleInstance) = registry.freeRows(layout(*modules).pages[0])
        assertEquals(PAGE_ROWS, free())
        assertEquals(3 * LINE_ROWS, free(small("a", 3), small("b", 4)))
        // Two of half width share a line, and a list that fills the page gives what it does not need.
        assertEquals(6 * LINE_ROWS, free(small("a", 3, ModuleWidth.Half), small("b", 4, ModuleWidth.Half)))
        assertEquals(4 * LINE_ROWS, free(small("a", 3), ModuleInstance("l", "list")))
        assertEquals(0, free(small("a", 6), small("b", 6)))
    }

    /** The smallest module has two lines. */
    @Test
    fun aPageIsFullWhenNoModuleHasRoomAtItsSmallestSize() {
        assertFalse(layout().isFull("1", registry))
        assertFalse(layout(small("a", 8)).isFull("1", registry))
        assertTrue(layout(small("a", 9)).isFull("1", registry))
        assertTrue(layout(small("a", 5), small("b", 5)).isFull("1", registry))
        assertFalse(layout(small("a", 5), ModuleInstance("l", "list")).isFull("1", registry))
        assertTrue(layout(small("a", 6), ModuleInstance("l", "list")).isFull("1", registry))
    }

    @Test
    fun everyWayToTakeRowsIsChecked() {
        val full = layout(
            small("a", 4, ModuleWidth.Half),
            small("b", 4, ModuleWidth.Half),
            small("c", 5)
        ).adding("2", "small")
        assertTrue(full.lacksRoomFor(Placement.Add("small", "1"), registry))
        assertFalse(full.lacksRoomFor(Placement.Add("small", "2"), registry))
        assertTrue(full.lacksRoomFor(Placement.Move("small_1", "1"), registry))
        assertTrue(full.lacksRoomFor(resize("a", 4), registry))
        // The two halves no longer share a line.
        assertTrue(full.lacksRoomFor(Placement.Reorder("b", "1", listOf("a", "c", "b")), registry))
        assertFalse(full.lacksRoomFor(Placement.Reorder("c", "1", listOf("c", "a", "b")), registry))
    }

    @Test
    fun aNewModuleTakesTheFreeRowsBetweenItsMinimumAndItsDefault() {
        val add = Placement.Add("small", "1")
        for ((taken, rows) in listOf(5 to 3, 7 to 3, 8 to 2)) {
            val layout = layout(small("a", taken))
            assertFalse(layout.lacksRoomFor(add, registry))
            assertEquals(mapOf("a" to taken, "small_1" to rows), layout.placing(add, registry).sizes().first())
        }
        val full = layout(small("a", 9))
        assertTrue(full.lacksRoomFor(add, registry))
        assertEquals(LINE_ROWS, registry.rowsMissing(full.placing(add, registry).pages[0]))
    }

    @Test
    fun aPageThatAlreadyHasTooManyRowsAsksOnlyWhenItNeedsMore() {
        val crowded = layout(small("a", 9), small("b", 4))
        assertFalse(crowded.lacksRoomFor(Placement.Reorder("b", "1", listOf("b", "a")), registry))
        assertFalse(crowded.lacksRoomFor(resize("a", 8), registry))
        assertTrue(crowded.lacksRoomFor(resize("b", 5), registry))
    }

    @Test
    fun eachOtherLineOffersTheRowsThatAreMissingOrAsManyAsItCan() {
        val placement = resize("a", 5)
        val after = layout(small("a", 2), small("b", 5), small("c", 3)).placing(placement, registry)
        assertEquals(3 * LINE_ROWS, registry.rowsMissing(after.pages[0]))
        assertEquals(
            listOf("b" to 2, "c" to 2),
            shrinks(after, "a").map {
                it.cells.single().id to it.rows / LINE_ROWS
            }
        )

        val room = after.shrinking(mapOf("b" to 2), registry)
        assertEquals(0, registry.rowsMissing(room.pages[0]))
        assertEquals(listOf(mapOf("a" to 5, "b" to 2, "c" to 3), emptyMap()), room.sizes())
    }

    @Test
    fun twoHalvesShrinkTogether() {
        val after = layout(
            small("a", 6),
            small("b", 5, ModuleWidth.Half),
            small("c", 3, ModuleWidth.Half)
        )
        val shrink = shrinks(after, "a").single()
        assertEquals(listOf("b", "c") to 4, shrink.cells.map { it.id } to shrink.rows / LINE_ROWS)
        val sizes = after.shrinking(shrink.cells.associate { it.id to shrink.rows }, registry).pages[0].modules
        assertEquals(listOf(6, 4, 3), sizes.map { it.size?.lines() })
        assertEquals(ModuleWidth.Half, sizes[1].size?.width)
    }

    @Test
    fun aNewPageComesRightAfterAndTheOthersKeepTheirSizes() {
        val layout = layout(small("a", 5), small("b", 5))
        val resized = layout.placingOnNewPage(resize("a", 8), registry)
        assertEquals(listOf("1", "page_1", "2"), resized.pages.map { it.id })
        assertEquals(listOf(mapOf("b" to 5), mapOf("a" to 8), emptyMap()), resized.sizes())

        val added = layout.placingOnNewPage(Placement.Add("small", "1"), registry)
        assertEquals(listOf(mapOf("a" to 5, "b" to 5), mapOf("small_1" to 3), emptyMap()), added.sizes())

        val moved = layout.adding("2", "small").placingOnNewPage(Placement.Move("small_1", "1"), registry)
        assertEquals(listOf(mapOf("a" to 5, "b" to 5), mapOf("small_1" to 3), emptyMap()), moved.sizes())
    }

    private fun Layout.configured(id: String, rows: Int?) = configuration(id, { _, _ -> rows }) {
        ModuleSettings(mapOf("count" to JsonPrimitive("3")))
    }

    @Test
    fun newSettingsChangeTheHeightOnlyWhenNobodyChoseIt() {
        val layout = layout(small("a", 4), small("b", 3))
        fun Layout.rows() = pages.first().modules.map { it.size?.rows }
        assertEquals(listOf(5, 9), layout.placing(checkNotNull(layout.configured("a", 5)), registry).rows())
        assertEquals(listOf(12, 9), layout.placing(checkNotNull(layout.configured("a", null)), registry).rows())

        val sameHeight = layout.placing(resize("a", 4), registry)
        assertEquals(listOf(false, false), sameHeight.instances.map { it.heightChosen })
        val byHand = layout.placing(resize("a", 5), registry)
        assertEquals(listOf(true, false), byHand.instances.map { it.heightChosen })
        val configured = byHand.placing(checkNotNull(byHand.configured("a", 5)), registry)
        assertEquals(listOf(15, 9), configured.rows())
        assertEquals("3", configured.instances.first().settings[SetupAnswer("count")])
        assertEquals(
            "Another module keeps it too",
            listOf(15, 5),
            byHand.placing(checkNotNull(byHand.configured("b", 5)), registry).rows()
        )
        assertEquals(null, layout.configured("gone", 5))
    }

    @Test
    fun aModuleThatJoinsAPlaceHasTheChoiceOfThatPlace() {
        val byHand = layout(small("a", 4), small("b", 3)).placing(resize("a", 5), registry)
        val onto = byHand.placing(Placement.Stack("b", onto = "a"), registry)
        assertEquals(listOf(true, true), onto.instances.map { it.heightChosen })
        assertEquals(null, onto.configured("b", 5)?.rows)
        val away = byHand.placing(Placement.Stack("a", onto = "b"), registry)
        assertEquals(listOf(false, false), away.instances.map { it.heightChosen })
        val alone = byHand.placingOnNewPage(Placement.Stack("a", onto = "b"), registry)
        assertTrue(alone.instances.first { it.id == "a" }.heightChosen)
    }
}
