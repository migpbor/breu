package dev.migpbor.breu

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.updateApp
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class UiTestSourcesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val clock = App("com.clock", "com.clock.Main", "Clock")

    /** Unconfined goes on in the thread that delivers a result, as Compose does in a test. */
    private val collectors = CoroutineScope(Dispatchers.Unconfined)
    private val threads = CopyOnWriteArrayList<Thread>()

    @After
    fun stop() = collectors.cancel()

    private fun collect(results: Flow<*>) {
        collectors.launch { results.collect { threads += Thread.currentThread() } }
    }

    private fun waitForResults(count: Int) {
        val end = System.nanoTime() + 5_000_000_000
        while (threads.size < count && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        assertTrue("Only ${threads.size} of $count results", threads.size >= count)
        assertEquals(setOf(Looper.getMainLooper().thread), threads.toSet())
    }

    private fun assertChangesArriveOnTheMainThread(apps: AppsSource) {
        installApp(clock)
        collect(apps.apps)
        waitForResults(1)
        updateApp(clock.copy(apkPath = "/data/app/second/base.apk"))
        waitForResults(2)
    }

    @Test
    fun appsArriveOnTheMainThread() = assertChangesArriveOnTheMainThread(AppsSource(context, UiTestSources.scope()))

    @Test
    fun appsOfTheTestApplicationArriveOnTheMainThread() = assertChangesArriveOnTheMainThread(context.appsSource)

    /** With `runBlocking` this waits for ever: the read holds the file until the main thread takes its result. */
    @Test
    fun aTestCanWaitForAFileThatTheAppIsReading() {
        val app = CoroutineScope(Dispatchers.Main.immediate)
        val reading = app.launch { context.layoutStore.saved() }
        // Its first step on the main thread takes the file, and a later one lets go of it. A fast read may need neither.
        val main = shadowOf(Looper.getMainLooper())
        while (main.isIdle && reading.isActive) Thread.sleep(1)
        main.runOneTask()
        assertTrue(runWithMainThread { context.layoutStore.update { it.copy(index = IndexEdge.Off) } })
        assertEquals(IndexEdge.Off, runWithMainThread { context.layoutStore.layout.first() }.index)
        runWithMainThread { reading.join() }
    }

    /** Else a read that a test left behind fails in the next one, where the app is no longer installed. */
    @Test
    fun theWorkOfTheAppEndsWithItsTest() {
        val works = listOf(context.sourceScope, context.saveScope).map { it.launch { awaitCancellation() } }
        assertTrue(works.all { it.isActive })
        context.onTerminate()
        assertTrue(works.all { it.isCancelled })
    }

    @Test
    fun noTestBlocksTheMainThreadForTheLayoutOfTheRunningApp() {
        val blocks = Regex("""runBlocking \{[^}]*\b(app\.layoutStore|store)\b""")
        val blocking = File("src/test/kotlin").walk().filter { it.isFile }.filter { file ->
            val code = file.readText()
            ("MainActivity" in code || "app.layoutStore" in code) && blocks.containsMatchIn(code)
        }
        assertEquals(emptyList<String>(), blocking.map { it.name }.toList())
    }

    /**
     * The new screen is empty until the layout is read again, so the next step has to wait for something on it. The
     * preview that opens books has no layout.
     */
    @Test
    fun everyTestWaitsAfterRecreate() {
        val tooSoon = Regex(
            """\brecreate\(\)(\s|//.*|})*(assert|compose\.(waitForIdle|on(Node|AllNodes|Root))|pressBack|pressHome)"""
        )
        assertTrue(tooSoon.containsMatchIn("scenario.recreate()\n        // The page.\n        assertIsOnThePage()"))
        assertTrue(tooSoon.containsMatchIn("compose.runOnUiThread { compose.activity.recreate() }\n    pressBack()"))
        assertFalse(tooSoon.containsMatchIn("scenario.recreate()\n        waitForText(name)\n        pressBack()"))
        val tests = File("src/test/kotlin").walk().filter { it.isFile && it.name != "UiTestSourcesTest.kt" }
        assertEquals(
            listOf("BookOpenTest.kt"),
            tests.filter { tooSoon.containsMatchIn(it.readText()) }.map { it.name }.toList()
        )
    }

    @Test
    fun favoritesArriveOnTheMainThread() {
        installApp(clock)
        val scope = UiTestSources.scope()
        val favorites = FavoritesSource(AppsSource(context, scope), File(folder.root, "favorites.json"), scope)
        collect(favorites.favorites)
        waitForResults(1)
        favorites.pin(clock)
        waitForResults(2)
    }

    @Test
    fun iconsArriveOnTheMainThread() {
        installApp(clock)
        val icons = AppIconSource(context, UiTestSources.dispatcher)
        collectors.launch {
            icons.icon(clock)
            threads += Thread.currentThread()
        }
        waitForResults(1)
    }
}
