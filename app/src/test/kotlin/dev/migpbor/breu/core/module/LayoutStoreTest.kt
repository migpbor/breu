package dev.migpbor.breu.core.module

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    private lateinit var file: File
    private lateinit var corruptCopy: File

    private val fallback = Layout().repaired()
    private val layout = Layout(
        navigation = NavigationStyle.Tabs,
        pages = listOf(
            Page(
                "1",
                name = "Apps",
                modules = listOf(ModuleInstance("a", AppAccess.APP_SEARCH), ModuleInstance("b", "from_the_future"))
            )
        )
    )

    @Before
    fun setUp() {
        file = File(folder.root, "layout.json")
        corruptCopy = File(folder.root, "layout.json.corrupt")
    }

    /** Opens the store as a new app process would, and closes it at the end. */
    private fun <T> withStore(block: suspend (LayoutStore) -> T): T = runBlocking {
        val job = Job()
        try {
            block(LayoutStore(file, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun startsWithTheDefaultLayout() = assertEquals(DefaultLayout, withStore { it.layout.first() })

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
            Page("2", name = "Apps", modules = listOf(ModuleInstance("b", AppAccess.APP_LIST)))
        )
        withStore { store -> store.update { Layout(navigation = NavigationStyle.Pages, pages = pages) } }

        for (style in listOf(NavigationStyle.Tabs, NavigationStyle.Pages)) {
            withStore { store -> store.update { it.copy(navigation = style) } }
            assertEquals(Layout(navigation = style, pages = pages), withStore { it.layout.first() })
        }
    }

    @Test
    fun updateThatRemovesTheLastAppAccessIsRepaired() {
        val withoutApps = Layout(pages = listOf(Page("1", modules = listOf(ModuleInstance("a", "clock")))))
        withStore { store -> store.update { withoutApps } }
        assertEquals(withoutApps.repaired(), Layout.fromJson(file.readText()))
    }

    @Test
    fun savedLayoutWithoutAppAccessIsRepairedWhenRead() {
        val withoutApps = Layout(pages = listOf(Page("1", modules = listOf(ModuleInstance("a", "clock")))))
        file.writeText(withoutApps.toJson())
        assertEquals(withoutApps.repaired(), withStore { it.layout.first() })
    }

    @Test
    fun corruptFileIsCopiedBeforeTheFallbackReplacesIt() {
        val corrupt = layout.toJson().dropLast(5)
        file.writeText(corrupt)

        assertEquals(fallback, withStore { it.layout.first() })
        assertEquals(corrupt, corruptCopy.readText())
        assertEquals(fallback, Layout.fromJson(file.readText()))
    }

    @Test
    fun corruptFileStaysInPlaceWhenItCannotBeCopied() {
        file.writeText("{")
        // A folder with something in it cannot be overwritten by the copy.
        File(corruptCopy, "blocker").apply { parentFile?.mkdirs() }.writeText("")

        assertEquals(fallback, withStore { it.layout.first() })
        assertFalse(withStore { store -> store.update { layout } })
        assertEquals("{", file.readText())
    }

    @Test
    fun validFileIsNotCopied() {
        withStore { store -> store.update { layout } }
        withStore { it.layout.first() }
        assertFalse(corruptCopy.exists())
    }

    @Test
    fun unreadableFileGivesTheFallbackAndReportsTheFailedSave() {
        file.mkdirs()
        assertEquals(fallback, withStore { it.layout.first() })
        assertFalse(withStore { store -> store.update { layout } })
    }
}
