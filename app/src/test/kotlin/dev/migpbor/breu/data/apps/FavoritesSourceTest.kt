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

    @Test
    fun aCorruptFileCountsAsEmptyAndPinningWorksAgain() {
        file.writeText("""{"pins":[{"packa""")
        assertEquals(DataResult.Missing, saved())
        toggle(clock)
        assertEquals(DataResult.Ok(listOf(clock)), saved())
    }

    @Test
    fun anUnreadableFileIsInvalidAndPinningDoesNotCrash() {
        file.mkdirs()
        toggle(clock)
        assertEquals(DataResult.Invalid, saved())
    }
}
