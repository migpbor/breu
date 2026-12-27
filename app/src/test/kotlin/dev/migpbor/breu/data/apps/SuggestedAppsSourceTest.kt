package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.pm.PackageInfo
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** Native graphics for the same reason as in [AppsSourceTest]. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class SuggestedAppsSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var file: File

    /** In alphabetical order. The number is when it was installed. */
    private val apps = listOf("A" to 10L, "B" to 60L, "C" to 20L, "D" to 50L, "E" to 30L, "F" to 40L, "G" to 5L)
        .associate { (name, time) -> name to app(name).also { install(it, time) } }

    private fun app(name: String) = App("com.$name", "com.$name.Main", name)

    private fun install(app: App, time: Long) {
        installApp(app)
        val info = PackageInfo().apply {
            packageName = app.packageName
            firstInstallTime = time
        }
        shadowOf(context.packageManager).installPackage(info)
    }

    @Before
    fun setUp() {
        file = File(folder.root, "suggested.json")
    }

    /** Opens the source as a new app process would, and closes it at the end. */
    private fun <T> withSource(block: suspend (SuggestedAppsSource) -> T): T = runBlocking {
        val job: Job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            withTimeout(10_000) { block(SuggestedAppsSource(AppsSource(context, scope), file, scope)) }
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun open(names: String) =
        withSource { source -> names.forEach { source.onOpened(apps.getValue("$it")).join() } }

    private fun suggested() = withSource { source ->
        when (val result = source.suggestions.first()) {
            is DataResult.Ok -> result.value.joinToString("") { it.label }
            else -> result.toString()
        }
    }

    private fun setEnabled(enabled: Boolean) = assertTrue(withSource { it.setEnabled(enabled) })

    @Test
    fun startsWithTheLastInstalled() = assertEquals("BDFEC", suggested())

    @Test
    fun theLastOpenedComeFirstAndEachAppShowsOnce() {
        open("GB")
        assertEquals("BGDFE", suggested())
        open("G")
        assertEquals("GBDFE", suggested())
    }

    @Test
    fun onlyTheLastFiveOpenedAreKept() {
        open("ABCDEFG")
        assertEquals("GFEDC", suggested())
        assertFalse("com.A" in file.readText() || "com.B" in file.readText())
    }

    @Test
    fun anUninstalledAppLeavesItsPlaceToTheNext() {
        open("AG")
        uninstallApp(apps.getValue("A"))
        assertEquals("GBDFE", suggested())
    }

    @Test
    fun anAppWithTwoEntriesAndBreuItselfDoNotFillTheList() {
        install(app("B").copy(activityName = "com.B.Second", label = "B2"), 60)
        install(App(context.packageName, "Main", "Breu"), 99)
        assertEquals("BDFEC", suggested())
    }

    @Test
    fun turnedOffItSuggestsNothingForgetsTheAppsAndSavesNoMore() {
        open("A")
        setEnabled(false)
        assertEquals("Missing", suggested())
        assertFalse(withSource { it.enabled.first() })
        assertFalse("com." in file.readText())
        open("G")
        assertFalse("com." in file.readText())

        setEnabled(true)
        assertEquals("BDFEC", suggested())
    }

    @Test
    fun aDamagedFileCountsAsOffUntilTheUserTurnsItOn() {
        file.writeText("""{"enabled":tr""")
        assertEquals("Missing", suggested())
        setEnabled(true)
        assertEquals("BDFEC", suggested())
    }

    @Test
    fun aFileThatCannotBeReadOrSavedDoesNotCrash() {
        file.mkdirs()
        assertEquals("Missing", suggested())
        open("A")
        assertFalse(withSource { it.setEnabled(true) })
    }
}
