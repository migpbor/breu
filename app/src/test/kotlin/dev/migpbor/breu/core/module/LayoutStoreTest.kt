package dev.migpbor.breu.core.module

import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.themeWithId
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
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

    /** Reads the layout as a new start of Breu, and says whether there was a file when each call came. */
    private fun callsBeforeFirst(): List<Boolean> = runBlocking {
        val calls = mutableListOf<Boolean>()
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        LayoutStore(file, { modules }, scope, beforeFirst = { calls += file.exists() }).layout.first()
        job.cancelAndJoin()
        calls
    }

    @Test
    fun aNewInstallIsKnownBeforeItsFirstLayoutIsSavedAndOnlyThen() {
        assertEquals(listOf(false), callsBeforeFirst())
        assertTrue(file.exists())
        assertEquals("It has a layout", emptyList<Boolean>(), callsBeforeFirst())
        file.writeText("{")
        assertEquals("Its layout was reset", emptyList<Boolean>(), callsBeforeFirst())
    }

    @Test
    fun aFirstLayoutThatWasNotSavedIsStillTheFirstOneAtTheNextStart() {
        val blocker = File(folder.root, "layout.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocker.writeText("")
        repeat(2) { assertEquals(listOf(false), callsBeforeFirst()) }
        assertFalse(file.exists())
    }

    @Test
    fun aSavedLayoutIsNotWrittenAgainWhenItIsRead() {
        val old = layout.copy(version = 3).toJson().replace(",\"previous\":null", "")
        file.writeText(old)
        assertEquals(layout.copy(version = 3).migrated(), withStore { it.layout.first() })
        assertEquals(old, file.readText())
    }

    /** A new default and finer rows change nothing that the user has. */
    @Test
    fun anExistingLayoutStaysAsItIsAfterTheUpdateAndAfterTheNextSave() {
        val old = checkNotNull(javaClass.getResource("/layout/version_6.json")).readText()
        file.writeText(old)
        val shown = withStore { it.layout.first() }
        assertEquals(Layout.fromJson(old).migrated().repaired(), shown)
        assertEquals("Reading writes nothing", old, file.readText())
        assertFalse(shown.isDefault())

        repeat(2) { switchTo(NavigationStyle.Tabs) }
        assertEquals(shown.copy(navigation = NavigationStyle.Tabs), Layout.fromJson(file.readText()))
        withStore { store -> store.update(Layout::undoingRestore) }
        assertEquals(shown.previous?.repaired()?.pages, withStore { it.layout.first() }.pages)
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

    /** Keeps what it is given until the test runs it, in the thread of the test. */
    private class OnDemand : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) = waiting.addLast(block)

        fun runNext() = waiting.removeFirst().run()

        fun runAll() {
            while (waiting.isNotEmpty()) runNext()
        }
    }

    /**
     * Opens the layout as the screen does, and lets [meanwhile] happen when the screen has gone on [steps] times and
     * what it asked for next is already known. The first step starts it, and each file it asks about takes one more.
     * Only the thread of the test runs anything, so the order is always the same.
     */
    private fun wasResetAfter(steps: Int, meanwhile: suspend (LayoutStore) -> Unit): Boolean {
        val screen = OnDemand()
        val files = OnDemand()
        val job = Job()
        val store = LayoutStore(file, { modules }, CoroutineScope(files + job))

        fun goOn() {
            screen.runNext()
            files.runAll()
        }

        val opening = CoroutineScope(screen).async { store.layout.first() }
        repeat(steps) { goOn() }
        val other = CoroutineScope(files).async { meanwhile(store) }
        files.runAll()
        assertTrue("The screen was already open after $steps steps", opening.isActive)
        while (opening.isActive) goOn()
        job.cancel()
        files.runAll()
        assertTrue("The store is still open", job.isCompleted)
        runBlocking {
            other.await()
            assertEquals(DefaultLayout, opening.await())
        }
        return store.wasReset.value
    }

    /** When the app starts, the cleanup of the modules reads the same file as the screen. */
    @Test
    fun aResetFoundByAnotherReadIsKnownWhateverTheScreenIsDoing() {
        for (steps in 0..2) {
            file.writeText("{")
            assertTrue("After $steps steps", wasResetAfter(steps) { it.saved() })
            assertTrue(File(folder.root, "layout.json.reset").delete())
        }
    }

    @Test
    fun aDismissedResetStaysDismissedWhateverTheScreenIsDoing() {
        for (steps in 0..2) {
            file.writeText("{")
            assertTrue(wasReset())
            assertFalse("After $steps steps", wasResetAfter(steps) { it.dismissReset() })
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
        val opened = Layout.fromJson(fixture).migrated().repaired()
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
        ).migrated().repaired().copy(theme = ThemeStyle.Light)
        assertEquals(expected, withStore { it.layout.first() })
        assertFalse(newerCopy.exists())
    }

    private fun currentFixture() =
        checkNotNull(javaClass.getResource("/layout/version_${Layout.CURRENT_VERSION}.json")).readText()

    /** Compares the files themselves, so that no field can be missed. */
    @Test
    fun changingTheThemeChangesNothingElseInTheFile() {
        file.writeText(currentFixture())
        // Saved once first, so that only the theme differs between the files.
        switchTo(NavigationStyle.Tabs)
        val before = Json.parseToJsonElement(file.readText()).jsonObject
        for (id in BuiltInThemes.map { it.id } + "from_the_future") {
            assertTrue(withStore { store -> store.update { it.copy(themeId = id) } })
            val after = Json.parseToJsonElement(file.readText()).jsonObject
            assertEquals(before + ("themeId" to JsonPrimitive(id)), after.toMap())
            assertEquals(id, withStore { it.layout.first() }.themeId)
        }
    }

    @Test
    fun anUnknownThemeShowsFrestaAndStaysSaved() {
        file.writeText(currentFixture().replaceFirst("persiana", "from_the_future"))
        val whole = Layout.fromJson(currentFixture())
        val shown = withStore { it.layout.first() }
        assertEquals(whole.pages, shown.pages)
        assertEquals(DefaultTheme, themeWithId(shown.themeId))

        switchTo(NavigationStyle.Tabs)
        assertEquals("from_the_future", Layout.fromJson(file.readText()).themeId)
        assertFalse(wasReset())
    }

    @Test
    fun aDamagedThemeIsNotADamagedLayout() {
        for (damaged in listOf("{}", "[]", "5", "null", "\"\"")) {
            file.writeText(currentFixture().replaceFirst("\"persiana\"", damaged).replaceFirst("\"Light\"", damaged))
            val expected = Layout.fromJson(currentFixture()).copy(themeId = "fresta", theme = ThemeStyle.Dark)
            assertEquals(damaged, expected, withStore { it.layout.first() })
            assertFalse(damaged, wasReset())
            assertFalse(damaged, corruptCopy.exists())
        }
    }

    @Test
    fun aWholeReplacementShowsAtOnceAndAFailedOneChangesNothing() {
        withStore { store ->
            val seen = Channel<Layout>(Channel.UNLIMITED)
            val screen = CoroutineScope(Dispatchers.IO).launch {
                store.layout.distinctUntilChanged().collect(seen::send)
            }
            assertEquals(DefaultLayout, seen.receive())
            assertTrue(store.update { layout })
            assertEquals(layout, seen.receive())

            val text = file.readText()
            val blocker = File(folder.root, "layout.json.tmp/blocker").apply { parentFile?.mkdirs() }
            blocker.writeText("")
            assertFalse(store.update { DefaultLayout })
            assertEquals(text, file.readText())
            assertEquals(layout, store.saved())

            // The next one that the screen gets is this one, so it was told nothing of the one that failed.
            assertTrue(blocker.parentFile?.deleteRecursively() == true)
            val next = layout.copy(navigation = NavigationStyle.entries.first { it != layout.navigation })
            assertTrue(store.update { next })
            assertEquals(next, seen.receive())
            screen.cancel()
        }
    }

    @Test
    fun unreadableFileGivesTheDefaultLayoutAndReportsTheFailedSave() {
        file.mkdirs()
        assertEquals(DefaultLayout, withStore { it.layout.first() })
        assertFalse(withStore { store -> store.update { layout } })
    }
}
