package dev.migpbor.breu.core.module

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Going back to the default layout, importing another one, and undoing both, saved as the app does. */
class LayoutRestoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Holds something of the system, as a widget does. */
    private class SlotModule : BreuModule {
        val freed = mutableListOf<String?>()
        var inUse = emptyList<String?>()

        override val id = "slot"
        override val name = 0
        override val description = 0
        override val settings = emptyList<Setting<*>>()
        override val sizes = ModuleSizes(ModuleSize(6, ModuleWidth.Half), default = ModuleSize(9))
        override val permissions = emptySet<String>()
        override val setup = object : ModuleSetup {
            override val name = 0
            override val answers = listOf(held)

            @Composable
            override fun Content(session: SetupSession, modifier: Modifier) = Unit
        }

        override suspend fun onRemoved(settings: ModuleSettings) {
            freed += settings[held]
        }

        override suspend fun onReconfigured(before: ModuleSettings, after: ModuleSettings) = onRemoved(before)

        override suspend fun freeLeftovers(inUse: List<ModuleSettings>) {
            this.inUse = inUse.map { it[held] }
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

    private fun slot(id: String, holds: String) = ModuleInstance(id, "slot", ModuleSettings().with(held, holds))

    /** Every kind of thing that a layout keeps, also modules that this version does not know. */
    private val mine = Layout(
        navigation = NavigationStyle.Tabs,
        theme = ThemeStyle.Light,
        themeId = "persiana",
        index = IndexEdge.Left,
        pages = listOf(
            Page("page_1", name = "Viagem"),
            Page(
                "apps",
                modules = listOf(
                    slot("slot_1", "one").copy(size = ModuleSize(6, ModuleWidth.Half)),
                    slot("slot_2", "two").copy(size = ModuleSize(12), stack = "stack_1"),
                    slot("slot_3", "three").copy(size = ModuleSize(12), stack = "stack_1", shown = true),
                    ModuleInstance("clock_1", "clock", ModuleSettings().with(held, "kept"), ModuleSize(6)),
                    ModuleInstance("later_1", "from_the_future")
                )
            )
        ),
        shared = ModuleSettings().with(held, "shared")
    )

    @Before
    fun setUp() {
        store = LayoutStore(File(folder.root, "layout.json"), { registry }, CoroutineScope(Dispatchers.IO + job))
        editor = LayoutEditor(store, registry)
        change { mine }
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

    @Test
    fun undoingBringsBackEveryPageModuleSizeAndSetting() {
        change(Layout::restoringDefault)
        val restored = saved()
        assertTrue(restored.isDefault())
        assertEquals(mine, restored.previous)
        assertEquals("The shared settings go back too", ModuleSettings(), restored.shared)
        assertEquals("The theme is not part of the layout", ThemeStyle.Light, restored.theme)
        assertEquals("persiana", restored.themeId)
        val ids = restored.keptInstances.map { it.id }
        assertEquals("Every module has an id of its own", ids.distinct(), ids)

        change(Layout::undoingRestore)
        assertEquals(mine, saved())
        assertEquals("Nothing of the user was freed", emptyList<String>(), slot.freed)
    }

    @Test
    fun undoingLosesOnlyWhatWasChangedSinceTheRestore() {
        change(Layout::restoringDefault)
        change {
            it.adding("everyday", "slot").copy(theme = ThemeStyle.Dark, themeId = "reticula", coversInDots = false)
        }
        val added = saved().instances.single { it.moduleId == "slot" }
        assertFalse(added.id in mine.instances.map { it.id })
        change { it.configuring(added.id) { settings -> settings.with(held, "new") } }
        slot.freed.clear()

        change(Layout::undoingRestore)
        assertEquals(mine.copy(theme = ThemeStyle.Dark, themeId = "reticula", coversInDots = false), saved())
        assertEquals(listOf("new"), slot.freed)
    }

    @Test
    fun restoringAgainKeepsTheLayoutUntilTheDefaultWasChanged() {
        change(Layout::restoringDefault)
        change(Layout::restoringDefault)
        assertEquals(mine, saved().previous)

        change { it.renaming("everyday", "Casa") }
        val changed = saved().copy(previous = null)
        change(Layout::restoringDefault)
        assertEquals(changed, saved().previous)
        assertEquals("Nobody can bring these back", listOf("one", "two", "three"), slot.freed)
    }

    @Test
    fun whatThePreviousLayoutHoldsIsStillInUse() {
        change(Layout::restoringDefault)
        runBlocking { editor.freeLeftovers() }
        assertEquals(listOf("one", "two", "three"), slot.inUse)
    }

    @Test
    fun theDefaultLayoutHasNothingToRestoreNorToUndo() {
        assertTrue(DefaultLayout.isDefault())
        assertEquals(DefaultLayout, DefaultLayout.restoringDefault())
        assertEquals(DefaultLayout, DefaultLayout.undoingRestore())
        assertNull(DefaultLayout.previous)
        assertFalse(DefaultLayout.copy(index = IndexEdge.Off).isDefault())
        assertFalse(EarlierDefaultLayout.isDefault())
    }

    /** Swiping to the tasks changes nothing of what the user would lose. */
    @Test
    fun theOtherModuleOfAStackMayBeVisibleInTheDefaultLayout() {
        change(Layout::restoringDefault)
        val tasks = saved().instances.single { it.moduleId == "tasks" }
        change { it.showing(tasks.id) }
        assertTrue(saved().instances.single { it.id == tasks.id }.shown)
        assertTrue(saved().isDefault())
        change(Layout::restoringDefault)
        assertEquals("The one of the user is still kept", mine, saved().previous)

        val apart = saved().run {
            copy(pages = pages.map { page -> page.copy(modules = page.modules.map { it.copy(stack = null) }) })
        }
        assertFalse("Out of their stack", apart.isDefault())
    }

    private val imports by lazy { LayoutImport(store) { registry } }

    /** As an export has it, with a module that has the id of one of [mine]. */
    private val file = Layout(
        themeId = "reticula",
        pages = listOf(Page("page_1", name = "Do arquivo", modules = listOf(slot("slot_1", "of another phone"))))
    )

    private fun import(key: String, layout: Layout? = file) =
        assertTrue(runBlocking { imports.replace(layout?.toJson(), key) })

    @Test
    fun anImportReplacesTheWholeLayoutAndCanBeUndone() {
        change(Layout::restoringDefault)
        val before = saved()
        import("first")
        val imported = saved()
        assertEquals("reticula" to ThemeStyle.Dark, imported.themeId to imported.theme)
        assertEquals("Do arquivo", imported.pages.single().name)
        assertEquals("What only another phone has", null, imported.instances.single().settings[held])
        val ids = imported.keptInstances.map { it.id }
        assertEquals("Every module has an id of its own", ids.distinct(), ids)
        assertEquals(DataResult.Ok("first"), runBlocking { imports.importKey() })

        // Neither the default pages nor their way back lose the one of the import.
        change { it.renaming("page_1", "Outro") }
        change(Layout::restoringDefault)
        change(Layout::undoingRestore)
        change(Layout::restoringDefault)
        assertEquals(emptyList<String>(), slot.freed)
        runBlocking { editor.freeLeftovers() }
        assertEquals("Still in use", listOf("one", "two", "three"), slot.inUse.filterNotNull())

        assertTrue(runBlocking { imports.putBack("first") })
        assertEquals(before, saved())
        assertEquals("Only the slot of the file, which had nothing", listOf(null), slot.freed)
    }

    @Test
    fun whatAnImportReplacedIsFreedWhenItCannotComeBack() {
        import("first")
        assertEquals("It can still come back", emptyList<String>(), slot.freed)
        change { it.configuring(it.instances.single().id) { settings -> settings.with(held, "new") } }
        slot.freed.clear()
        import("second")
        assertEquals(listOf("one", "two", "three"), slot.freed)
        assertEquals("new", saved().imported?.before?.instances?.single()?.settings?.get(held))

        assertTrue(runBlocking { imports.putBack("first") })
        assertEquals("Only the last import can be undone", "second", saved().imported?.key)
    }

    @Test
    fun anImportWithoutPagesLeavesTheLayoutAsItIs() {
        import("first", layout = null)
        assertEquals(mine, saved().copy(imported = null))
        change { it.renaming("page_1", "Depois") }
        assertTrue(runBlocking { imports.putBack("first") })
        assertEquals("Not older than the change", "Depois", saved().pages.first().name)
        assertNull(saved().imported)
    }

    @Test
    fun aLayoutThatBreuNeverSavesIsNotValid() {
        assertEquals(1, imports.pagesIn(file.toJson()))
        for (text in listOf(
            "{}",
            "[]",
            """{"pages":[]}""",
            """{"pages":[{"id":"a"},{"id":"a"}]}""",
            """{"pages":7}"""
        )) {
            assertNull(text, imports.pagesIn(text))
            assertFalse(text, runBlocking { imports.replace(text, "key") })
        }
        assertEquals(mine, saved())
    }

    private companion object {
        val held = SetupAnswer("held")
    }
}
