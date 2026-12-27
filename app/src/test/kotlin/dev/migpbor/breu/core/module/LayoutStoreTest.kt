package dev.migpbor.breu.core.module

import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LayoutStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Knows no module, so that every layout stays as it is. */
    private val modules = ModuleRegistry(emptyList())

    private lateinit var file: File
    private lateinit var corruptCopy: File
    private lateinit var newerCopy: File

    private val layout = Layout(
        navigation = NavigationStyle.Tabs,
        pages = listOf(
            Page(
                "1",
                name = "Apps",
                modules = listOf(ModuleInstance("a", ModuleIds.FAVORITES), ModuleInstance("b", "from_the_future"))
            )
        )
    )

    @Before
    fun setUp() {
        file = File(folder.root, "layout.json")
        corruptCopy = File(folder.root, "layout.json.corrupt")
        newerCopy = File(folder.root, "layout.json.newer")
    }

    /** Opens the store as a new app process would, and closes it at the end. */
    private fun <T> withStore(first: Layout = DefaultLayout, block: suspend (LayoutStore) -> T): T = runBlocking {
        val job = Job()
        try {
            block(LayoutStore(file, { modules }, CoroutineScope(Dispatchers.IO + job)) { first })
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun startsWithTheDefaultLayout() = assertEquals(DefaultLayout, withStore { it.layout.first() })

    /** An update can bring another default layout, which must not reach who already has one. */
    @Test
    fun theFirstLayoutIsSavedAtOnceAndNoLaterDefaultReplacesIt() {
        for (first in listOf(DefaultLayout, EarlierDefaultLayout)) {
            assertEquals(first, withStore(first) { it.layout.first() })
            assertEquals(first, Layout.fromJson(file.readText()))
            assertEquals(first, withStore(layout) { it.layout.first() })
            assertTrue(file.delete())
        }
    }

    @Test
    fun aSavedLayoutIsNotWrittenAgainWhenItIsRead() {
        val old = layout.copy(version = 3).toJson().replace(",\"previous\":null", "")
        file.writeText(old)
        assertEquals(layout.copy(version = 3), withStore { it.layout.first() })
        assertEquals(old, file.readText())
    }

    @Test
    fun layoutSurvivesARestartWithItsUnknownModules() {
        assertTrue(withStore { store -> store.update { layout } })
        assertEquals(layout, withStore { it.layout.first() })
        assertEquals(layout, Layout.fromJson(file.readText()))
    }

    @Test
    fun switchingTheNavigationKeepsEveryModuleAndItsSettings() {
        val grayscale = Setting.Toggle("grayscale", label = 0, default = false, batteryImpact = false)
        val pages = listOf(
            Page("1", modules = listOf(ModuleInstance("a", "clock", ModuleSettings().with(grayscale, true)))),
            Page("2", name = "Apps", modules = listOf(ModuleInstance("b", ModuleIds.APP_LIST)))
        )
        withStore { store -> store.update { Layout(navigation = NavigationStyle.Pages, pages = pages) } }

        for (style in listOf(NavigationStyle.Tabs, NavigationStyle.Pages)) {
            withStore { store -> store.update { it.copy(navigation = style) } }
            assertEquals(Layout(navigation = style, pages = pages), withStore { it.layout.first() })
        }
    }

    @Test
    fun layoutWithoutAWayToTheAppsIsSavedAsItIs() {
        val withoutApps = Layout(pages = listOf(Page("1", modules = listOf(ModuleInstance("a", "clock")))))
        withStore { store -> store.update { withoutApps } }
        assertEquals(withoutApps, Layout.fromJson(file.readText()))
        assertEquals(withoutApps, withStore { it.layout.first() })
    }

    /** The file changes only with the next save. */
    @Test
    fun theOldSearchModuleIsLeftOutWhenReadAndWhenSaved() {
        val search = ModuleInstance("s", "app_search")
        val old = layout.copy(pages = layout.pages.map { it.copy(modules = it.modules + search) })
        file.writeText(old.toJson())
        assertEquals(layout, withStore { it.layout.first() })
        assertEquals(old, Layout.fromJson(file.readText()))

        switchTo(NavigationStyle.Pages)
        assertEquals(layout.copy(navigation = NavigationStyle.Pages), Layout.fromJson(file.readText()))
    }

    @Test
    fun corruptFileIsCopiedBeforeTheDefaultLayoutReplacesIt() {
        val corrupt = layout.toJson().dropLast(5)
        file.writeText(corrupt)

        assertEquals(DefaultLayout, withStore { it.layout.first() })
        assertEquals(corrupt, corruptCopy.readText())
        assertEquals(DefaultLayout, Layout.fromJson(file.readText()))
    }

    @Test
    fun laterCorruptFilesKeepTheEarlierCopies() {
        for (corrupt in listOf("{", "[", "", "[")) {
            file.writeText(corrupt)
            assertEquals(DefaultLayout, withStore { it.layout.first() })
        }
        val copies = folder.root.listFiles().orEmpty().filter { ".corrupt" in it.name }
        assertEquals(
            mapOf("layout.json.corrupt" to "{", "layout.json.corrupt.2" to "[", "layout.json.corrupt.3" to ""),
            copies.associate { it.name to it.readText() }
        )
    }

    /** Opens the layout as the screen does, then says whether it was reset. */
    private fun wasReset() = withStore { store ->
        store.layout.first()
        store.wasReset.value
    }

    @Test
    fun resetIsKnownAfterARestartUntilItIsDismissed() {
        assertFalse(wasReset())
        file.writeText("{")
        assertTrue(wasReset())
        assertTrue(switchTo(NavigationStyle.Tabs))
        assertTrue(wasReset())

        withStore { store ->
            store.layout.first()
            store.dismissReset()
            assertFalse(store.wasReset.value)
        }
        assertFalse(wasReset())
        assertEquals("{", corruptCopy.readText())
    }

    /** The launcher also reads the saved layout by itself while the screen opens it, so either can find the damage. */
    @Test
    fun resetIsKnownWhereverAnotherReaderFindsTheDamage() {
        for (steps in 0..20) {
            File(file.path + LayoutStore.RESET_SUFFIX).delete()
            file.writeText("{")
            val files = StepDispatcher()
            val screen = StepDispatcher()
            val job = SupervisorJob()
            val store = LayoutStore(file, { modules }, CoroutineScope(files + job))

            val opened = CoroutineScope(screen + job).async { store.layout.first() }
            repeat(steps) {
                screen.step()
                files.runAll()
            }
            val other = CoroutineScope(Dispatchers.Unconfined + job).async { store.saved() }
            // The other reader goes first, but may have to wait for the screen.
            do files.runAll() while (screen.step())
            assertTrue("A reader did not end", opened.isCompleted && other.isCompleted)
            assertTrue("The reset was lost when the damage was found after $steps steps", store.wasReset.value)

            job.cancel()
            files.runAll()
            screen.runAll()
            assertTrue("The store did not close", job.isCompleted)
        }
    }

    /** Runs one task at a time, when the test says so. */
    private class StepDispatcher : CoroutineDispatcher() {
        private val tasks = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks += block
        }

        /** Returns false when there is nothing to run. */
        fun step(): Boolean = tasks.removeFirstOrNull()?.run() != null

        fun runAll() {
            while (step()) Unit
        }
    }

    @Test
    fun unreadableFileCountsAsResetOnlyWhileItCannotBeRead() {
        file.mkdirs()
        assertTrue(wasReset())
        file.delete()
        assertFalse(wasReset())
    }

    @Test
    fun corruptFileStaysInPlaceWhenItCannotBeCopied() {
        file.writeText("{")
        // A folder with something in it cannot be overwritten by the copy.
        File(corruptCopy, "blocker").apply { parentFile?.mkdirs() }.writeText("")

        assertEquals(DefaultLayout, withStore { it.layout.first() })
        assertFalse(withStore { store -> store.update { layout } })
        assertEquals("{", file.readText())
    }

    @Test
    fun validFileIsNotCopied() {
        withStore { store -> store.update { layout } }
        withStore { it.layout.first() }
        withStore { store -> store.update { it.copy(navigation = NavigationStyle.Pages) } }
        assertFalse(corruptCopy.exists())
        assertFalse(newerCopy.exists())
    }

    /** Has a field that this version does not know and drops when it saves. */
    private fun newerLayout(future: String) =
        """{"version":99,"future":"$future","navigation":"Tabs","pages":[{"id":"1","modules":[""" +
            """{"id":"a","moduleId":"app_list","settings":{"future":1}}]}]}"""

    private fun switchTo(style: NavigationStyle) = withStore { store -> store.update { it.copy(navigation = style) } }

    @Test
    fun newerLayoutIsCopiedBeforeTheFirstSaveReplacesIt() {
        val newer = newerLayout("one")
        file.writeText(newer)
        withStore { it.layout.first() }
        assertEquals(newer, file.readText())

        assertTrue(switchTo(NavigationStyle.Pages))
        assertEquals(newer, newerCopy.readText())
        assertEquals(Layout.fromJson(newer).copy(navigation = NavigationStyle.Pages).toJson(), file.readText())
        assertTrue("\"version\":99" in file.readText())
    }

    @Test
    fun laterSavesKeepTheCopyOfTheNewerLayout() {
        val newer = newerLayout("one")
        file.writeText(newer)
        withStore { store ->
            store.update { it.copy(navigation = NavigationStyle.Pages) }
            store.update { it.copy(navigation = NavigationStyle.Tabs) }
        }
        switchTo(NavigationStyle.Pages)
        assertEquals(newer, newerCopy.readText())
    }

    @Test
    fun layoutSavedAgainByTheNewerVersionIsCopiedAgain() {
        file.writeText(newerLayout("one"))
        switchTo(NavigationStyle.Pages)

        val again = newerLayout("two")
        file.writeText(again)
        switchTo(NavigationStyle.Pages)
        assertEquals(again, newerCopy.readText())
    }

    @Test
    fun newerLayoutWithoutUnknownFieldsIsCopiedToo() {
        val newer = layout.copy(version = 99).toJson()
        file.writeText(newer)
        switchTo(NavigationStyle.Pages)
        assertEquals(newer, newerCopy.readText())
    }

    @Test
    fun newerLayoutStaysInPlaceWhenItCannotBeCopied() {
        val newer = newerLayout("one")
        file.writeText(newer)
        File(newerCopy, "blocker").apply { parentFile?.mkdirs() }.writeText("")

        assertFalse(switchTo(NavigationStyle.Pages))
        assertEquals(newer, file.readText())
    }

    @Test
    fun olderLayoutGetsTheCurrentVersionWhenSaved() {
        file.writeText(layout.copy(version = 0).toJson())
        assertTrue(switchTo(NavigationStyle.Pages))
        assertEquals(layout.copy(navigation = NavigationStyle.Pages), Layout.fromJson(file.readText()))
        assertFalse(newerCopy.exists())
    }

    @Test
    fun versionOneFixtureKeepsEverythingAfterAnEdit() {
        val fixture = checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()
        file.writeText(fixture)
        val opened = Layout.fromJson(fixture).repaired()
        assertEquals(opened, withStore { it.layout.first() })

        switchTo(NavigationStyle.Pages)
        val expected = opened.copy(version = Layout.CURRENT_VERSION, navigation = NavigationStyle.Pages)
        assertEquals(expected, withStore { it.layout.first() })
    }

    @Test
    fun choosingTheThemeInAVersionOneLayoutKeepsEverythingElse() {
        val fixture = checkNotNull(javaClass.getResource("/layout/version_1.json")).readText()
        file.writeText(fixture)

        assertTrue(withStore { store -> store.update { it.copy(theme = ThemeStyle.Light) } })
        val expected = Layout.fromJson(
            fixture
        ).repaired().copy(version = Layout.CURRENT_VERSION, theme = ThemeStyle.Light)
        assertEquals(expected, withStore { it.layout.first() })
        assertFalse(newerCopy.exists())
    }

    @Test
    fun unreadableFileGivesTheDefaultLayoutAndReportsTheFailedSave() {
        file.mkdirs()
        assertEquals(DefaultLayout, withStore { it.layout.first() })
        assertFalse(withStore { store -> store.update { layout } })
    }
}
