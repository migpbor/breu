package dev.migpbor.breu.data.focus

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppShortcut
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.platform.DefaultApps
import dev.migpbor.breu.runWithMainThread
import java.io.File
import java.time.Duration
import kotlinx.coroutines.job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** The wait before an app opens. The places that open one, and what ends the wait, are in PauseTest. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppPauseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val looper = shadowOf(Looper.getMainLooper())
    private val feed = app("Feed")
    private val game = app("Jogo")
    private val clock = app("Relógio")

    private val waits = UiTestSources.scope()
    private lateinit var focus: FocusSource
    private lateinit var pause: AppPause
    private lateinit var apps: AppsSource

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    @Before
    fun setUp() {
        listOf(feed, game, clock).forEach { installApp(it) }
        val scope = UiTestSources.scope()
        apps = AppsSource(context, scope, pause = { app, start -> pause.before(app, start) })
        focus = FocusSource(apps, DefaultApps(context), File(folder.root, "focus.json"), scope)
        pause = AppPause(focus, waits)
        runWithMainThread {
            focus.mark(feed, FocusGroup.Paused)
            focus.mark(game, FocusGroup.Paused)
        }
    }

    private fun after(millis: Long) = looper.idleFor(Duration.ofMillis(millis))

    private fun opened(): String? = shadowOf(context).nextStartedActivity?.component?.packageName

    /** Nothing waits, and no work is left that could still do something. */
    private fun assertNothingIsLeft() {
        assertNull(pause.waiting.value)
        assertTrue(waits.coroutineContext.job.children.none())
        after(60_000)
        pause.open()
        assertNull(pause.waiting.value)
        assertNull(opened())
    }

    @Test
    fun anAppWithoutAPauseOpensAtOnce() {
        apps.open(clock)
        assertEquals(clock.packageName, opened())
        assertNothingIsLeft()
    }

    @Test
    fun anAppWithAPauseOpensOnlyAfterItAndOnlyWhenAsked() {
        for (length in PauseLength.entries) {
            runWithMainThread { focus.choosePause(length) }
            apps.open(feed)
            assertEquals(PausedApp(feed, length), pause.waiting.value)
            after(length.seconds * 1000L - 100)
            pause.open()
            assertEquals("It still waits", PausedApp(feed, length), pause.waiting.value)
            assertNull(opened())

            after(100)
            assertEquals(PausedApp(feed, length, isReady = true), pause.waiting.value)
            after(60_000)
            assertNull("It never opens by itself", opened())
            pause.open()
            assertEquals(feed.packageName, opened())
            assertNothingIsLeft()
        }
    }

    @Test
    fun aShortcutHasThePauseOfItsApp() {
        apps.openShortcut(feed, AppShortcut("new", "New"))
        assertEquals(PausedApp(feed, PauseLength.Medium), pause.waiting.value)
        pause.giveUp()
        assertNothingIsLeft()
    }

    @Test
    fun givingUpEndsTheWaitAndTheNextOneStartsAgain() {
        apps.open(feed)
        after(9_000)
        pause.giveUp()
        assertNothingIsLeft()

        apps.open(feed)
        after(9_000)
        assertEquals(PausedApp(feed, PauseLength.Medium), pause.waiting.value)
        after(1_000)
        pause.giveUp()
        assertNothingIsLeft()
    }

    @Test
    fun anotherAppTakesThePlaceOfTheOneThatWaits() {
        apps.open(feed)
        after(9_000)
        apps.open(game)
        after(9_000)
        assertEquals(PausedApp(game, PauseLength.Medium), pause.waiting.value)
        apps.open(clock)
        assertEquals(clock.packageName, opened())
        assertNothingIsLeft()
    }
}
