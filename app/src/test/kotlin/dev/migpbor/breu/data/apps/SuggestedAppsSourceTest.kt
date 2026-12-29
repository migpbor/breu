package dev.migpbor.breu.data.apps

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import org.robolectric.shadows.ShadowLog

/** Native graphics for the same reason as in [AppsSourceTest]. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(AndroidJUnit4::class)
class SuggestedAppsSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var file: File

    private var now = 1_800_000_000_000

    private val apps = "ABCDEFGH".associateWith { app("$it").also(::installApp) }

    private fun app(name: String) = App("com.$name", "com.$name.Main", name)

    @Before
    fun setUp() {
        file = File(folder.root, "suggested.json")
    }

    private class Sources(val apps: AppsSource, val favorites: FavoritesSource, val suggested: SuggestedAppsSource)

    /** Opens the sources as a new app process would, and closes them at the end. */
    private fun <T> withSources(block: suspend (Sources) -> T): T = runBlocking {
        val job: Job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            val apps = AppsSource(context, scope)
            val favorites = FavoritesSource(apps, File(folder.root, "favorites.json"), scope)
            withTimeout(10_000) {
                block(Sources(apps, favorites, SuggestedAppsSource(apps, favorites, file, scope) { now }))
            }
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun <T> withSource(block: suspend (SuggestedAppsSource) -> T): T = withSources { block(it.suggested) }

    /** One after the other, a minute apart. */
    private fun open(names: String) = withSource { source ->
        names.forEach {
            now += 60_000
            source.onOpened(apps.getValue(it)).join()
        }
    }

    private fun suggested() = withSource { source ->
        when (val result = source.suggestions.first()) {
            is DataResult.Ok -> result.value.joinToString("") { it.label }
            else -> result.toString()
        }
    }

    private fun days(count: Int) {
        now += count * 24 * 60 * 60 * 1000L
    }

    private fun pin(name: Char) = withSources { it.favorites.pin(apps.getValue(name)).join() }

    private fun unpin(name: Char) = withSources { it.favorites.unpin(apps.getValue(name)).job.join() }

    private fun fixture(name: String) = file.writeText(checkNotNull(javaClass.getResource("/apps/$name")).readText())

    private fun setEnabled(enabled: Boolean) = assertTrue(withSource { it.setEnabled(enabled) })

    @Test
    fun suggestsNothingUntilAnAppIsOpened() = assertEquals("Missing", suggested())

    @Test
    fun theMostOpenedComesFirstAndThenTheLastOpened() {
        open("AAABC")
        assertEquals("ACB", suggested())
        open("BB")
        assertEquals("BAC", suggested())
    }

    @Test
    fun anAppThatWasOpenedALotLongAgoGoesBelowARecentOne() {
        open("AAA")
        days(7)
        open("B")
        assertEquals("AB", suggested())
        days(14)
        open("C")
        assertEquals("CAB", suggested())
    }

    @Test
    fun showsFiveButCountsTheOthersToo() {
        open("ABCDEFG")
        assertEquals("GFEDC", suggested())
        open("A")
        assertEquals("AGFED", suggested())
    }

    private fun mostUsed() = withSource { source -> source.mostUsed.first().joinToString("") { it.label } }

    /** The search needs also the favorites, and every app that is counted. */
    @Test
    fun theMostUsedHaveTheFavoritesTooAndNothingWhileSuggestionsAreOff() {
        assertEquals("", mostUsed())
        open("ABCDEFGG")
        pin('G')
        assertEquals("GFEDCBA", mostUsed())
        setEnabled(false)
        assertEquals("", mostUsed())
        setEnabled(true)
        assertEquals("Turning it off forgets them", "", mostUsed())
    }

    @Test
    fun favoritesAreLeftOutAndComeBackWhenUnpinned() {
        open("ABCDEFG")
        pin('G')
        pin('E')
        assertEquals("FDCBA", suggested())
        unpin('G')
        assertEquals("GFDCB", suggested())
    }

    @Test
    fun whenEveryOpenedAppIsAFavoriteItSuggestsNothing() {
        open("A")
        pin('A')
        assertEquals("Missing", suggested())
    }

    @Test
    fun aRemovedAppDisappearsAndLeavesItsPlaceToTheNext() {
        open("ABCDEFG")
        uninstallApp(apps.getValue('G'))
        assertEquals("FEDCB", suggested())
        "ABCDEF".forEach { uninstallApp(apps.getValue(it)) }
        assertEquals("Missing", suggested())
    }

    @Test
    fun aRemovedAppDisappearsWhileTheSuggestionsAreOnScreen() {
        open("AB")
        withSource { source ->
            val results = Channel<DataResult<List<App>>>(Channel.UNLIMITED)
            val collector = CoroutineScope(Dispatchers.IO).launch { source.suggestions.collect(results::send) }
            assertEquals(DataResult.Ok(listOf(apps['B'], apps['A'])), results.receive())
            uninstallApp(apps.getValue('B'))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(DataResult.Ok(listOf(apps['A'])), results.receive())
            collector.cancelAndJoin()
        }
    }

    /** Runs what waits in the thread of the test, in an order that is always the same for the same [seed]. */
    private class AnyOrder(seed: Int) : CoroutineDispatcher() {
        private val random = Random(seed)
        private val waiting = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        fun runAll() {
            while (waiting.isNotEmpty()) waiting.removeAt(random.nextInt(waiting.size)).run()
        }
    }

    /** The favorites also follow the list of apps, so the suggestions hear of each change twice, in any order. */
    @Test
    fun aRemovedAppGivesOneNewListWhateverArrivesFirst() {
        open("AB")
        for (seed in 0 until 50) {
            val order = AnyOrder(seed)
            val job = SupervisorJob()
            val scope = CoroutineScope(order + job)
            val source = AppsSource(context, scope).let { apps ->
                val favorites = FavoritesSource(apps, File(folder.root, "favorites.json"), scope)
                SuggestedAppsSource(apps, favorites, file, scope) { now }
            }
            val results = mutableListOf<DataResult<List<App>>>()
            scope.launch { source.suggestions.collect(results::add) }
            order.runAll()
            assertEquals("Seed $seed", listOf(DataResult.Ok(listOf(apps['B'], apps['A']))), results)

            results.clear()
            uninstallApp(apps.getValue('B'))
            shadowOf(Looper.getMainLooper()).idle()
            order.runAll()
            assertEquals("Seed $seed", listOf(DataResult.Ok(listOf(apps['A']))), results)

            job.cancel()
            order.runAll()
            assertTrue("The sources are still open", job.isCompleted)
            installApp(apps.getValue('B'))
        }
    }

    @Test
    fun aClockThatWasAheadDoesNotKeepAnAppFirst() {
        days(3000)
        open("A")
        days(-3000)
        open("BB")
        assertEquals("BA", suggested())
    }

    @Test
    fun onlyTheMostUsedAreKeptAndANewAppCanStillGetIn() {
        val many = (10..50).map { app("App$it") }
        withSource { source -> many.forEach { app -> repeat(3) { source.onOpened(app).join() } } }
        open("A")
        assertEquals(30, Regex("lastOpened").findAll(file.readText()).count())
        assertTrue("\"com.A\"" in file.readText())
    }

    /** Whatever opened it: the list, the favorites, the search, the letters or the button. */
    @Test
    fun countsWhatIsOpenedFromAnywhereInBreuExceptBreuItself() {
        withSources { sources ->
            sources.apps.open(App(context.packageName, "Main", "Breu"))
            sources.apps.open(apps.getValue('C'))
            sources.suggested.suggestions.first { it is DataResult.Ok }
        }
        assertEquals("C", suggested())
        assertFalse(context.packageName in file.readText())
    }

    @Test
    fun theLogNeverSaysWhichAppsAreUsed() {
        fun open(name: Char) = withSources { it.apps.open(apps.getValue(name)) }
        open('A')
        shadowOf(context).checkActivities(true)
        open('B')
        withSources { it.suggested.onOpened(apps.getValue('C')).join() }
        file.writeText(file.readText().dropLast(3))
        assertEquals("Missing", suggested())

        val logs = ShadowLog.getLogs().map { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertTrue(logs.any { "no longer there" in it } && logs.any { "are not valid" in it })
        assertEquals(emptyList<String>(), logs.filter { log -> apps.values.any { it.packageName in log } })
    }

    /** The file from before the apps were counted. Its list also had no times, so it starts again. */
    @Test
    fun anEarlierFileKeepsTheChoiceOfTheUser() {
        fixture("suggested_apps_version_1.json")
        assertTrue(withSource { it.enabled.first() })
        assertEquals("Missing", suggested())
        open("B")
        assertEquals("B", suggested())

        fixture("suggested_apps_version_1_off.json")
        assertFalse(withSource { it.enabled.first() })
        open("B")
        assertEquals("Missing", suggested())
    }

    @Test
    fun readsTheSavedCounts() {
        fixture("suggested_apps_version_2.json")
        assertEquals("BAC", suggested())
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
        assertEquals("Missing", suggested())
        open("G")
        assertEquals("G", suggested())
    }

    @Test
    fun aDamagedFileCountsAsOffUntilTheUserTurnsItOn() {
        file.writeText("""{"enabled":tr""")
        assertEquals("Missing", suggested())
        setEnabled(true)
        open("B")
        assertEquals("B", suggested())
    }

    @Test
    fun aFileThatCannotBeReadOrSavedDoesNotCrash() {
        file.mkdirs()
        assertEquals("Missing", suggested())
        open("A")
        assertFalse(withSource { it.setEnabled(true) })
    }
}
