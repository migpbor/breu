package dev.migpbor.breu.data.apps

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Native graphics for the same reason as in [AppsSourceTest]. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class FavoritesSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File

    private val clock = App("com.clock", "com.clock.Main", "Clock")
    private val water = App("com.water", "com.water.Main", "Água")
    private val zoom = App("com.zoom", "com.zoom.Main", "Zoom")

    @Before
    fun setUp() {
        file = File(folder.root, "favorites.json")
        installApp(clock)
        installApp(water)
    }

    /** Opens the source as a new app process would, and closes it at the end. */
    private fun <T> withSource(block: suspend (FavoritesSource) -> T): T = runBlocking {
        val job: Job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            withTimeout(10_000) {
                block(
                    FavoritesSource(
                        AppsSource(ApplicationProvider.getApplicationContext<Application>(), scope),
                        file,
                        scope
                    )
                )
            }
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun toggle(vararg apps: App) = withSource { source -> apps.forEach { source.toggle(it).join() } }

    private fun saved() = withSource { it.favorites.first() }

    @Test
    fun startsEmpty() = assertEquals(DataResult.Missing, saved())

    @Test
    fun favoritesAndTheirOrderSurviveARestart() {
        installApp(zoom)
        toggle(zoom, water, clock)
        assertEquals(DataResult.Ok(listOf(zoom, water, clock)), saved())
    }

    @Test
    fun unpinningKeepsTheOrderAndPinningAgainGoesLast() {
        installApp(zoom)
        toggle(zoom, water, clock)
        toggle(zoom)
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
        toggle(zoom)
        assertEquals(DataResult.Ok(listOf(water, clock, zoom)), saved())
    }

    @Test
    fun unpinningTheLastOneIsMissing() {
        toggle(clock)
        toggle(clock)
        assertEquals(DataResult.Missing, saved())
    }

    @Test
    fun anAppThatIsNotInstalledIsLeftOutAndKeepsItsPlace() {
        toggle(clock, zoom, water)
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
        installApp(zoom)
        assertEquals(DataResult.Ok(listOf(clock, zoom, water)), saved())
    }

    @Test
    fun anUpdatedAppStaysPinned() {
        toggle(clock.copy(label = "Old clock", apkPath = "/data/app/first/base.apk"))
        assertEquals(DataResult.Ok(listOf(clock)), saved())
    }

    private fun useFixture(version: Int) =
        file.writeBytes(checkNotNull(javaClass.getResource("/apps/favorites_version_$version.json")).readBytes())

    @Test
    fun readsASavedFileEvenWithFieldsItDoesNotKnow() {
        useFixture(version = 1)
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
    }

    /** Also the app that is not installed now, which nobody sees until it is back. */
    @Test
    fun theFavoritesFromBeforeFoldersAllStayInTheirOrder() {
        val pins = listOf(zoom, water, clock).joinToString { app ->
            """{"packageName":"${app.packageName}","activityName":"${app.activityName}"}"""
        }
        file.writeText("""{"pins":[$pins]}""")
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())

        change({ addFolder("uni") })
        assertTrue(file.readText(), file.readText().startsWith("""{"version":2,"entries":["""))
        installApp(zoom)
        assertEquals(DataResult.Ok(pinned(zoom, water, clock) + folder("")), savedEntries())
        assertEquals(DataResult.Ok(listOf(zoom, water, clock)), saved())
        assertEquals(emptyMap<String, String>(), copies())
    }

    @Test
    fun versionTwoOpensUnchanged() {
        useFixture(version = 2)
        installApp(zoom)
        assertEquals(
            DataResult.Ok(
                pinned(water) + folder("Universidade", zoom, clock) + Favorite.Folder("empty", "", emptyList()) +
                    pinned(clock)
            ),
            savedEntries()
        )
    }

    /** Each change in a new app process. */
    private fun change(vararg changes: FavoritesSource.() -> Job) =
        changes.forEach { change -> withSource { it.change().join() } }

    private fun savedEntries() = withSource { it.entries.first() }

    private fun pinned(vararg apps: App): List<Favorite> = apps.map(Favorite::Pinned)

    private fun folder(name: String, vararg apps: App): Favorite.Folder = Favorite.Folder("uni", name, apps.toList())

    private fun FavoritesSource.move(app: App, step: Int) = move(Favorite.Pinned(app), step)

    @Test
    fun aFolderAndEveryChangeToItSurviveARestart() {
        installApp(zoom)
        change({ toggle(clock) }, { addFolder("uni") })
        assertEquals(DataResult.Ok(pinned(clock) + folder("")), savedEntries())

        change({
            renameFolder("uni", "Universidade")
        }, { toggleInFolder("uni", clock) }, { toggleInFolder("uni", zoom) })
        change({ toggleInFolder("uni", water) })
        assertEquals(DataResult.Ok(pinned(clock) + folder("Universidade", clock, zoom, water)), savedEntries())

        change({ moveInFolder("uni", water, -1) }, { moveInFolder("uni", clock, 1) }, { toggleInFolder("uni", zoom) })
        assertEquals(DataResult.Ok(pinned(clock) + folder("Universidade", water, clock)), savedEntries())

        change({ move(clock, 1) })
        assertEquals(DataResult.Ok(listOf(folder("Universidade", water, clock)) + pinned(clock)), savedEntries())
        assertEquals(DataResult.Ok(listOf(clock)), saved())
    }

    @Test
    fun deletingAFolderLeavesItsAppsInItsPlaceOnce() {
        installApp(zoom)
        change({ addFolder("uni") }, { toggle(clock) })
        listOf(zoom, clock, water).forEach { change({ toggleInFolder("uni", it) }) }
        change({ deleteFolder("uni") })
        assertEquals(DataResult.Ok(pinned(zoom, water, clock)), savedEntries())
    }

    @Test
    fun anAppInAFolderIsPinnedAndUnpinnedApart() {
        change({ addFolder("uni") }, { toggleInFolder("uni", clock) })
        assertEquals(DataResult.Missing, saved())
        change({ toggle(clock) })
        assertEquals(DataResult.Ok(listOf(folder("", clock)) + pinned(clock)), savedEntries())
        change({ toggle(clock) })
        assertEquals(DataResult.Ok(listOf(folder("", clock))), savedEntries())
    }

    @Test
    fun anUninstalledAppLeavesTheFolderWhichStaysEmpty() {
        change({ addFolder("uni") }, { toggleInFolder("uni", clock) })
        uninstallApp(clock)
        assertEquals(DataResult.Ok(listOf(folder(""))), savedEntries())
        uninstallApp(water)
        assertEquals(DataResult.Ok(listOf(folder(""))), savedEntries())
    }

    @Test
    fun movingGoesPastTheNextOneOnScreenAndNoFurtherThanTheEnds() {
        change({ toggle(clock) }, { toggle(zoom) }, { toggle(water) }, { addFolder("uni") })
        listOf(clock, zoom, water).forEach { change({ toggleInFolder("uni", it) }) }
        // Zoom is not installed, so nobody sees it between the other two.
        change({
            move(water, -1)
        }, { move(water, -1) }, { moveInFolder("uni", clock, 1) }, { moveInFolder("uni", clock, 1) })
        assertEquals(DataResult.Ok(pinned(water, clock) + folder("", water, clock)), savedEntries())
        installApp(zoom)
        assertEquals(DataResult.Ok(pinned(water, clock, zoom) + folder("", zoom, water, clock)), savedEntries())
    }

    /** As when the user types a name. */
    @Test
    fun quickChangesAreSavedInTheirOrder() {
        val name = "Universidade Federal do Rio de Janeiro"
        withSource { source ->
            source.addFolder("uni")
            name.indices.map { source.renameFolder("uni", name.take(it + 1)) }.last().join()
        }
        assertEquals(DataResult.Ok(listOf(folder(name))), savedEntries())
    }

    @Test
    fun changingAFolderThatIsGoneChangesNothing() {
        change({ toggle(clock) }, { renameFolder("uni", "Universidade") }, { deleteFolder("uni") })
        assertEquals(DataResult.Ok(pinned(clock)), savedEntries())
    }

    private fun copies() = folder.root.listFiles().orEmpty()
        .filter { ".corrupt" in it.name }
        .associate { it.name to it.readText() }

    @Test
    fun aCorruptFileIsCopiedAndReportedAndPinningWorksAgain() {
        file.writeText(CORRUPT)
        // Still reported after a restart, with only one copy.
        repeat(2) { assertEquals(DataResult.Invalid, saved()) }
        assertEquals(mapOf("favorites.json.corrupt" to CORRUPT), copies())

        toggle(clock)
        assertEquals(DataResult.Ok(listOf(clock)), saved())
        assertEquals(mapOf("favorites.json.corrupt" to CORRUPT), copies())
    }

    @Test
    fun aLaterCorruptFileGetsItsOwnCopy() {
        for (corrupt in listOf(CORRUPT, "")) {
            file.writeText(corrupt)
            toggle(clock)
        }
        assertEquals(mapOf("favorites.json.corrupt" to CORRUPT, "favorites.json.corrupt.2" to ""), copies())
    }

    @Test
    fun aCorruptFileThatCannotBeCopiedIsNotReplaced() {
        file.writeText(CORRUPT)
        // A folder with something in it cannot be replaced by the copy.
        File(folder.root, "favorites.json.corrupt/blocker").apply { parentFile?.mkdirs() }.writeText("")
        toggle(clock)
        assertEquals(DataResult.Invalid, saved())
        assertEquals(CORRUPT, file.readText())
    }

    @Test
    fun aToggleThatCannotBeSavedIsKnownUntilOneIsSaved() {
        toggle(clock)
        val blocker = File(folder.root, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocker.writeText("")
        withSource { source ->
            val failed = source.toggle(water)
            failed.join()
            assertEquals(failed, source.failedChange.value)
            assertEquals(DataResult.Ok(listOf(clock)), source.favorites.first())

            blocker.parentFile?.deleteRecursively()
            source.toggle(water).join()
            assertNull(source.failedChange.value)
            assertEquals(DataResult.Ok(listOf(clock, water)), source.favorites.first())
        }
    }

    private fun entry(name: String) = App("com.zoom", "com.zoom.$name", "Zoom")

    @Test
    fun anAppWithAnotherEntryKeepsItsPlaceAndOneToggleUnpinsIt() {
        installApp(zoom)
        toggle(clock, zoom, water)
        updateApp(entry("Alternative"))
        assertEquals(DataResult.Ok(listOf(clock, entry("Alternative"), water)), saved())

        toggle(entry("Alternative"))
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
        updateApp(zoom)
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
    }

    @Test
    fun severalPinsOfOneEntryShowOnceAndOneToggleUnpinsThemAll() {
        installApp(entry("First"))
        installApp(entry("Second"))
        toggle(entry("First"), clock, entry("Second"), water)

        // The entry that is still there does not move.
        updateApp(entry("Second"))
        assertEquals(DataResult.Ok(listOf(clock, entry("Second"), water)), saved())

        updateApp(entry("Third"))
        assertEquals(DataResult.Ok(listOf(entry("Third"), clock, water)), saved())

        toggle(entry("Third"))
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
    }

    @Test
    fun anAppWithSeveralOtherEntriesIsLeftOutAndKeepsItsPlace() {
        installApp(zoom)
        toggle(zoom, clock)
        updateApp(entry("First"))
        installApp(entry("Second"))
        assertEquals(DataResult.Ok(listOf(clock)), saved())
        updateApp(zoom)
        assertEquals(DataResult.Ok(listOf(zoom, clock)), saved())
    }

    @Test
    fun anUnreadableFileIsInvalidAndPinningDoesNotCrash() {
        file.mkdirs()
        toggle(clock)
        assertEquals(DataResult.Invalid, saved())
    }

    private companion object {
        const val CORRUPT = """{"pins":[{"packa"""
    }
}
