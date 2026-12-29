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
import org.junit.Assert.assertFalse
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

    private fun pin(vararg apps: App) = withSource { source -> apps.forEach { source.pin(it).join() } }

    private fun unpin(app: App) = withSource { source -> assertTrue(source.unpin(app).wasSaved()) }

    private fun saved() = withSource { it.favorites.first() }

    @Test
    fun startsEmpty() = assertEquals(DataResult.Missing, saved())

    @Test
    fun favoritesAndTheirOrderSurviveARestart() {
        installApp(zoom)
        pin(zoom, water, clock)
        assertEquals(DataResult.Ok(listOf(zoom, water, clock)), saved())
    }

    @Test
    fun unpinningKeepsTheOrderAndPinningAgainGoesLast() {
        installApp(zoom)
        pin(zoom, water, clock)
        unpin(zoom)
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
        pin(zoom)
        assertEquals(DataResult.Ok(listOf(water, clock, zoom)), saved())
    }

    @Test
    fun unpinningTheLastOneIsMissing() {
        pin(clock)
        unpin(clock)
        assertEquals(DataResult.Missing, saved())
    }

    @Test
    fun anAppThatIsNotInstalledIsLeftOutAndKeepsItsPlace() {
        pin(clock, zoom, water)
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
        installApp(zoom)
        assertEquals(DataResult.Ok(listOf(clock, zoom, water)), saved())
    }

    @Test
    fun anUpdatedAppStaysPinned() {
        pin(clock.copy(label = "Old clock", apkPath = "/data/app/first/base.apk"))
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

        change({ addFolder("uni", "") })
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
        change({ pin(clock) }, { addFolder("uni", "") })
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
        change({ addFolder("uni", "") }, { pin(clock) })
        listOf(zoom, clock, water).forEach { change({ toggleInFolder("uni", it) }) }
        change({ deleteFolder("uni") })
        assertEquals(DataResult.Ok(pinned(zoom, water, clock)), savedEntries())
    }

    @Test
    fun anAppInAFolderIsPinnedAndUnpinnedApart() {
        change({ addFolder("uni", "") }, { toggleInFolder("uni", clock) })
        assertEquals(DataResult.Missing, saved())
        change({ pin(clock) })
        assertEquals(DataResult.Ok(listOf(folder("", clock)) + pinned(clock)), savedEntries())
        change({ unpin(clock).job })
        assertEquals(DataResult.Ok(listOf(folder("", clock))), savedEntries())
    }

    @Test
    fun anUninstalledAppLeavesTheFolderWhichStaysEmpty() {
        change({ addFolder("uni", "") }, { toggleInFolder("uni", clock) })
        uninstallApp(clock)
        assertEquals(DataResult.Ok(listOf(folder(""))), savedEntries())
        uninstallApp(water)
        assertEquals(DataResult.Ok(listOf(folder(""))), savedEntries())
    }

    @Test
    fun movingGoesPastTheNextOneOnScreenAndNoFurtherThanTheEnds() {
        change({ pin(clock) }, { pin(zoom) }, { pin(water) }, { addFolder("uni", "") })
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
            source.addFolder("uni", "")
            name.indices.map { source.renameFolder("uni", name.take(it + 1)) }.last().join()
        }
        assertEquals(DataResult.Ok(listOf(folder(name))), savedEntries())
    }

    @Test
    fun changingAFolderThatIsGoneChangesNothing() {
        change({ pin(clock) }, { renameFolder("uni", "Universidade") }, { deleteFolder("uni") })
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

        pin(clock)
        assertEquals(DataResult.Ok(listOf(clock)), saved())
        assertEquals(mapOf("favorites.json.corrupt" to CORRUPT), copies())
    }

    @Test
    fun aLaterCorruptFileGetsItsOwnCopy() {
        for (corrupt in listOf(CORRUPT, "")) {
            file.writeText(corrupt)
            pin(clock)
        }
        assertEquals(mapOf("favorites.json.corrupt" to CORRUPT, "favorites.json.corrupt.2" to ""), copies())
    }

    @Test
    fun aCorruptFileThatCannotBeCopiedIsNotReplaced() {
        file.writeText(CORRUPT)
        // A folder with something in it cannot be replaced by the copy.
        File(folder.root, "favorites.json.corrupt/blocker").apply { parentFile?.mkdirs() }.writeText("")
        pin(clock)
        assertEquals(DataResult.Invalid, saved())
        assertEquals(CORRUPT, file.readText())
    }

    @Test
    fun aPinThatCannotBeSavedIsKnownUntilOneIsSaved() {
        pin(clock)
        val blocker = File(folder.root, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocker.writeText("")
        withSource { source ->
            val failed = source.pin(water)
            failed.join()
            assertEquals(failed, source.failedChange.value)
            assertEquals(DataResult.Ok(listOf(clock)), source.favorites.first())

            blocker.parentFile?.deleteRecursively()
            source.pin(water).join()
            assertNull(source.failedChange.value)
            assertEquals(DataResult.Ok(listOf(clock, water)), source.favorites.first())
        }
    }

    @Test
    fun pinningAgainChangesNothing() {
        pin(water, clock, water)
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
    }

    @Test
    fun undoingPutsAnAppBackInEachPlace() {
        installApp(zoom)
        pin(zoom, water, clock)
        for (app in listOf(zoom, water, clock)) {
            withSource { source ->
                val removal = source.unpin(app)
                assertTrue(removal.wasSaved())
                assertEquals(DataResult.Ok(listOf(zoom, water, clock) - app), source.favorites.first())
                removal.undo().join()
            }
            assertEquals(DataResult.Ok(listOf(zoom, water, clock)), saved())
        }
    }

    @Test
    fun undoingPutsAnAppBackInEachPlaceOfItsFolder() {
        installApp(zoom)
        change({ addFolder("uni", "") }, { pin(water) })
        val apps = listOf(zoom, water, clock)
        apps.forEach { change({ toggleInFolder("uni", it) }) }
        val whole = savedEntries()
        for (app in apps) {
            withSource { source ->
                val removal = source.removeFromFolder("uni", app)
                assertTrue(removal.wasSaved())
                val left = Favorite.Folder("uni", "", apps - app)
                assertEquals(DataResult.Ok(listOf(left) + pinned(water)), source.entries.first())
                removal.undo().join()
            }
            assertEquals(whole, savedEntries())
        }
    }

    @Test
    fun undoingInAFolderKeepsWhatChangedMeanwhile() {
        installApp(zoom)
        change({ addFolder("uni", "") })
        listOf(zoom, water, clock).forEach { change({ toggleInFolder("uni", it) }) }
        withSource { source ->
            val removal = source.removeFromFolder("uni", water)
            source.renameFolder("uni", "Universidade")
            source.moveInFolder("uni", clock, -1).join()
            removal.undo().join()
            assertFalse("It is not there", source.removeFromFolder("gone", water).wasSaved())
        }
        assertEquals(
            DataResult.Ok(listOf(Favorite.Folder("uni", "Universidade", listOf(clock, zoom, water)))),
            savedEntries()
        )
    }

    /** What changed meanwhile stays, and the app is back after the one that was above it. */
    @Test
    fun undoingAfterOtherChangesKeepsThem() {
        installApp(zoom)
        val mail = App("com.mail", "com.mail.Main", "Mail")
        installApp(mail)
        change({ pin(zoom) }, { addFolder("uni", "") }, { pin(water) }, { pin(clock) })
        withSource { source ->
            val removal = source.unpin(water)
            source.renameFolder("uni", "Universidade")
            source.moveToFolder("uni", water)
            source.unpin(zoom)
            source.pin(mail)
            source.pin(water).join()
            removal.undo().join()
            // A second time changes nothing.
            removal.undo().join()
        }
        assertEquals(DataResult.Ok(listOf(folder("Universidade", water)) + pinned(water, clock, mail)), savedEntries())
    }

    @Test
    fun aRemovalThatCannotBeSavedOffersNothingToUndo() {
        pin(water, clock)
        val blocker = File(folder.root, "favorites.json.tmp/blocker").apply { parentFile?.mkdirs() }
        blocker.writeText("")
        withSource { source ->
            val removal = source.unpin(water)
            assertFalse(removal.wasSaved())
            assertEquals(removal.job, source.failedChange.value)
            blocker.parentFile?.deleteRecursively()
            removal.undo().join()
            assertFalse("Not pinned", source.unpin(zoom).wasSaved())
        }
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
    }

    @Test
    fun addingToAFolderNeverTakesTheAppOut() {
        change({ addFolder("uni", "") }, { moveToFolder("uni", clock).job }, { moveToFolder("uni", clock).job })
        assertEquals(DataResult.Ok(listOf(folder("", clock))), savedEntries())
    }

    @Test
    fun aFavoriteMovesToAFolderAndUndoTakesItBack() {
        installApp(zoom)
        change({ pin(zoom) }, { pin(clock) }, { addFolder("uni", "") }, { toggleInFolder("uni", water) })
        withSource { source ->
            val removal = source.moveToFolder("uni", zoom)
            assertTrue(removal.wasSaved())
            assertEquals(DataResult.Ok(pinned(clock) + folder("", water, zoom)), source.entries.first())
            removal.undo().join()
        }
        assertEquals(DataResult.Ok(pinned(zoom, clock) + folder("", water)), savedEntries())
    }

    /** It keeps its own place too, since it goes nowhere. */
    @Test
    fun aFavoriteThatTheFolderAlreadyHasStaysWhereItIs() {
        change({ pin(clock) }, { addFolder("uni", "") }, { toggleInFolder("uni", clock) })
        withSource { source ->
            val removal = source.moveToFolder("uni", clock)
            assertFalse(removal.wasSaved())
            removal.undo().join()
            assertFalse("No folder", source.moveToFolder("gone", clock).wasSaved())
        }
        assertEquals(DataResult.Ok(pinned(clock) + folder("", clock)), savedEntries())
    }

    @Test
    fun aNewFolderTakesThePlaceOfItsAppAndUndoTakesItAway() {
        installApp(zoom)
        pin(zoom, water, clock)
        withSource { source ->
            val removal = source.moveToNewFolder("uni", "Work", water)
            assertTrue(removal.wasSaved())
            assertEquals(DataResult.Ok(pinned(zoom) + folder("Work", water) + pinned(clock)), source.entries.first())
            removal.undo().join()
        }
        assertEquals(DataResult.Ok(pinned(zoom, water, clock)), savedEntries())
    }

    @Test
    fun undoKeepsANewFolderThatGotAnotherApp() {
        pin(water, clock)
        withSource { source ->
            val removal = source.moveToNewFolder("uni", "Work", water)
            source.moveToFolder("uni", clock)
            removal.undo().join()
        }
        assertEquals(DataResult.Ok(pinned(water) + folder("Work", clock)), savedEntries())
    }

    @Test
    fun aNewFolderWithAnAppThatIsNotAFavoriteGoesLastAndOffersNoUndo() {
        pin(clock)
        withSource { assertFalse(it.moveToNewFolder("uni", "", water).wasSaved()) }
        assertEquals(DataResult.Ok(pinned(clock) + folder("", water)), savedEntries())
    }

    private fun entry(name: String) = App("com.zoom", "com.zoom.$name", "Zoom")

    @Test
    fun anAppWithAnotherEntryKeepsItsPlaceAndUnpinningTakesIt() {
        installApp(zoom)
        pin(clock, zoom, water)
        updateApp(entry("Alternative"))
        assertEquals(DataResult.Ok(listOf(clock, entry("Alternative"), water)), saved())

        unpin(entry("Alternative"))
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
        updateApp(zoom)
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
    }

    @Test
    fun severalPinsOfOneEntryShowOnceAndUnpinningTakesThemAll() {
        installApp(entry("First"))
        installApp(entry("Second"))
        pin(entry("First"), clock, entry("Second"), water)

        // The entry that is still there does not move.
        updateApp(entry("Second"))
        assertEquals(DataResult.Ok(listOf(clock, entry("Second"), water)), saved())

        updateApp(entry("Third"))
        assertEquals(DataResult.Ok(listOf(entry("Third"), clock, water)), saved())

        unpin(entry("Third"))
        assertEquals(DataResult.Ok(listOf(clock, water)), saved())
    }

    @Test
    fun anAppWithSeveralOtherEntriesIsLeftOutAndKeepsItsPlace() {
        installApp(zoom)
        pin(zoom, clock)
        updateApp(entry("First"))
        installApp(entry("Second"))
        assertEquals(DataResult.Ok(listOf(clock)), saved())
        updateApp(zoom)
        assertEquals(DataResult.Ok(listOf(zoom, clock)), saved())
    }

    @Test
    fun anUnreadableFileIsInvalidAndPinningDoesNotCrash() {
        file.mkdirs()
        pin(clock)
        assertEquals(DataResult.Invalid, saved())
    }

    private companion object {
        const val CORRUPT = """{"pins":[{"packa"""
    }
}
