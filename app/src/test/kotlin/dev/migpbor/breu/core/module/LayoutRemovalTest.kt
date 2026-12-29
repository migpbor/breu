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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Removing a module or a page and undoing it, saved as the app does. */
class LayoutRemovalTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Holds something of the system, as a widget does. */
    private class SlotModule : BreuModule {
        val freed = mutableListOf<String?>()

        override val id = "slot"
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6, ModuleWidth.Half), default = ModuleSize(9))
        override val permissions = emptySet<String>()

        override suspend fun onRemoved(settings: ModuleSettings) {
            freed += settings[held]
        }

        @Composable
        override fun summary(settings: ModuleSettings): ModuleSummary = ModuleSummary.NameOnly

        @Composable
        override fun Content(settings: ModuleSettings, modifier: Modifier) = Unit
    }

    private val slot = SlotModule()
    private val registry = ModuleRegistry(listOf(slot))
    private val job = Job()
    private lateinit var store: LayoutStore
    private lateinit var editor: LayoutEditor

    private fun slot(id: String, rows: Int, stack: String? = null, shown: Boolean = false) = ModuleInstance(
        id,
        "slot",
        ModuleSettings().with(held, id),
        ModuleSize(rows, if (rows == 6) ModuleWidth.Half else ModuleWidth.Full),
        stack,
        shown,
        heightChosen = rows == 12
    )

    /** Every place that a module can have: at each end, beside another, and in stacks of two and of three. */
    private val mine = Layout(
        pages = listOf(
            Page("one", name = "Um", modules = listOf(slot("a", 6), slot("b", 6), slot("c", 12), slot("d", 9))),
            Page(
                "two",
                modules = listOf(
                    slot("e", 9, "stack_1"),
                    slot("f", 9, "stack_1", shown = true),
                    slot("g", 12, "stack_2"),
                    slot("h", 12, "stack_2", shown = true),
                    slot("i", 12, "stack_2"),
                    slot("j", 9)
                )
            ),
            Page("three", modules = listOf(slot("k", 9, "stack_3", shown = true), slot("l", 9, "stack_3")))
        ),
        start = "two"
    )

    private val ids = mine.instances.map { it.id }

    @Before
    fun setUp() {
        store = LayoutStore(File(folder.root, "layout.json"), { registry }, CoroutineScope(Dispatchers.IO + job))
        editor = LayoutEditor(store, registry)
        change { mine }
        assertEquals("Nothing had to be repaired", mine, saved())
    }

    @After
    fun tearDown() = runBlocking { job.cancelAndJoin() }

    private fun change(change: (Layout) -> Layout) =
        runBlocking { assertTrue("Not saved", editor.update(change) != null) }

    /** As the next start of the app reads it. */
    private fun saved(): Layout {
        val layout = runBlocking { store.layout.first() }
        assertEquals(layout, Layout.fromJson(File(folder.root, "layout.json").readText()))
        return layout
    }

    private fun undo(key: String = "key") = change { it.undoingRemoval(key, registry) }

    @Test
    fun everyModuleReturnsToItsPlaceWithItsSizeAndSettings() = ids.forEach { id ->
        change { it.removingModule(id, "key") }
        assertEquals(ids - id, saved().instances.map { it.id })
        undo()
        assertEquals(id, mine, saved())
        assertEquals("Nothing was freed", emptyList<String>(), slot.freed)
    }

    @Test
    fun everyPageReturnsToItsPlaceAndIsTheStartPageAgain() = mine.pages.forEach { page ->
        change { it.removingPage(page.id, "key") }
        assertEquals(mine.pages - page, saved().pages)
        undo()
        assertEquals(page.id, mine, saved())
        assertEquals(emptyList<String>(), slot.freed)
    }

    @Test
    fun whatChangedMeanwhileStays() {
        change { it.removingModule("b", "key") }
        change { it.reordering("one", listOf("d", "a", "c")).configuring("c") { new -> new.with(held, "new") } }
        undo()
        val page = saved().pages[0].modules
        assertEquals(listOf("d", "a", "b", "c"), page.map { it.id })
        assertEquals("new", page.last().settings[held])

        change { it.removingPage("two", "page") }
        change { it.startingAt("three").addingPage().reorderingPages(listOf("three", "one")) }
        undo("page")
        assertEquals(listOf("three", "one", "two", "page_1"), saved().pages.map { it.id })
        assertEquals("three", saved().start)
    }

    /** The other module of the stack is not there any more. */
    @Test
    fun aModuleWhoseStackIsGoneGetsAPlaceOfItsOwn() {
        change { it.removingModule("k", "key") }
        change { it.moving("l", "one") }
        undo()
        val back = saved().pages[2].modules.single()
        assertEquals(slot("k", 9), back)
    }

    /** Nothing is made smaller without asking. */
    @Test
    fun aModuleWithoutRoomReturnsOnAPageOfItsOwnRightAfter() {
        change { it.removingModule("c", "key") }
        change { it.placing(Placement.Resize("d", ModuleSize(24)), registry) }
        val before = saved()
        undo()
        val after = saved()
        assertEquals(before.pages[0], after.pages[0])
        assertEquals(listOf(slot("c", 12)), after.pages[1].modules)
        assertEquals(before.pages.drop(1), after.pages.drop(2))
    }

    /** What is new must not have an id of something that can come back. */
    @Test
    fun nothingNewTakesTheIdOfWhatWasRemoved() {
        change { Layout(pages = listOf(Page("page_1"), Page("page_2"))).adding("page_1", "slot") }
        change { it.removingModule("slot_1", "key") }
        change { it.adding("page_2", "slot") }
        assertEquals("slot_2", saved().instances.single().id)
        undo()
        assertEquals(listOf("slot_1", "slot_2"), saved().instances.map { it.id })
        change { it.removingPage("page_1", "page") }
        change { it.addingPage() }
        assertEquals(listOf("page_2", "page_3"), saved().pages.map { it.id })
    }

    @Test
    fun theCleanupRunsOnceWhenTheTimePasses() {
        change { it.removingModule("a", "key") }
        change { it.renaming("one", "Dois") }
        assertEquals(emptyList<String>(), slot.freed)
        change { it.endingRemoval("key") }
        assertEquals(listOf("a"), slot.freed)
        undo()
        assertEquals("It is too late", ids - "a", saved().instances.map { it.id })

        change { it.removingPage("three", "page") }
        change { it.endingRemoval("page") }
        assertEquals(listOf("a", "k", "l"), slot.freed)
        assertNull(saved().removed)
    }

    @Test
    fun onlyTheLastRemovalCanBeUndone() {
        change { it.removingModule("a", "first") }
        change { it.removingModule("b", "second") }
        assertEquals(listOf("a"), slot.freed)
        undo("first")
        // The time of the first one passes.
        change { it.endingRemoval("first") }
        assertNotNull(saved().removed)
        undo("second")
        assertEquals(ids - "a", saved().instances.map { it.id })
        assertEquals(listOf("a"), slot.freed)
    }

    /** The same module, removed again right after an undo, has all its time. */
    @Test
    fun theTimeOfAnUndoneRemovalDoesNotEndTheNextOne() {
        change { it.removingModule("a", "first") }
        undo("first")
        change { it.removingModule("a", "second") }
        change { it.endingRemoval("first") }
        assertEquals(emptyList<String>(), slot.freed)
        undo("second")
        assertEquals(mine, saved())
    }

    @Test
    fun aNewStartEndsTheRemovalOfTheOneBefore() {
        change { it.removingModule("a", "key") }
        runBlocking { editor.endOldRemoval() }
        assertEquals(listOf("a"), slot.freed)
        assertNull(saved().removed)
        runBlocking { editor.endOldRemoval() }
        assertEquals(listOf("a"), slot.freed)
    }

    @Test
    fun restoringTheDefaultLayoutAndGoingBackEndsTheRemoval() {
        change { it.removingModule("a", "key") }
        val left = saved().copy(removed = null)
        change(Layout::restoringDefault)
        assertEquals(listOf("a"), slot.freed)
        undo()
        assertEquals(left, saved().previous)
        change(Layout::undoingRestore)
        assertEquals(left, saved())
    }

    @Test
    fun whatIsGoneAndTheOnlyPageAreNotRemoved() {
        assertEquals(mine, mine.removingModule("gone", "key").removingPage("gone", "key"))
        val one = Layout(pages = mine.pages.take(1))
        assertEquals(one, one.removingPage("one", "key"))
    }

    private companion object {
        val held = SetupAnswer("held")
    }
}
