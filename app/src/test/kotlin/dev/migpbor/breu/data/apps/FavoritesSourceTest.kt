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

    @Test
    fun readsASavedFileEvenWithFieldsItDoesNotKnow() {
        file.writeBytes(checkNotNull(javaClass.getResource("/apps/favorites.json")).readBytes())
        assertEquals(DataResult.Ok(listOf(water, clock)), saved())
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
            assertEquals(failed, source.failedToggle.value)
            assertEquals(DataResult.Ok(listOf(clock)), source.favorites.first())

            blocker.parentFile?.deleteRecursively()
            source.toggle(water).join()
            assertNull(source.failedToggle.value)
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
