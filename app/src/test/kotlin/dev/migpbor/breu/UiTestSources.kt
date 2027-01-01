package dev.migpbor.breu

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Where a real source reads in a UI test, so that its results arrive on the main thread. Every UI test that creates a
 * source gives it [scope] or [dispatcher].
 *
 * The app reads in the background and Compose brings the result back to the main thread. In a test Compose does not: it
 * goes on in the thread that delivers the result, and Android throws when that thread changes the screen.
 */
object UiTestSources {
    val dispatcher: CoroutineDispatcher
        get() = Dispatchers.Main.immediate

    fun scope() = CoroutineScope(dispatcher + SupervisorJob())
}

/** The app that every test starts, set in `robolectric.properties`. */
open class UiTestApplication : BreuApplication() {
    override val sourceDispatcher
        get() = UiTestSources.dispatcher

    /** The setup of a new install is over, so that each test starts on the pages. `FirstRunTest` takes this away. */
    override fun onCreate() {
        super.onCreate()
        firstRunFile.writeText("""{"isOver":true}""")
    }

    val firstRunFile
        get() = File(filesDir, "first_run.json")

    /**
     * Robolectric calls it at the end of each test, before it removes the app. A file that is still being read in the
     * background would then fail, and the failure would reach the main thread in the middle of the next test.
     */
    override fun onTerminate() {
        sourceScope.cancel()
        saveScope.cancel()
        super.onTerminate()
    }
}
