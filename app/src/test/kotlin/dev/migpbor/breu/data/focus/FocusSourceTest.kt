package dev.migpbor.breu.data.focus

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.apps.uninstallApp
import dev.migpbor.breu.data.koreader.KOREADER_PACKAGE
import dev.migpbor.breu.platform.DefaultApps
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val file
        get() = File(folder.root, "focus.json")

    private val bank = app("Banco")
    private val feed = app("Feed")
    private val koreader = App(KOREADER_PACKAGE, "$KOREADER_PACKAGE.MainActivity", "KOReader")
    private val messages = app("Mensagens")
    private val phone = app("Telefone")
    private val settings = app("Ajustes")

    private fun app(label: String, name: String = "com.$label") = App(name, "$name.Main", label)

    private fun install(vararg apps: App) = apps.forEach { installApp(it) }

    private fun installAll() {
        install(bank, feed, koreader, messages, phone, settings)
        setDefaultApps(phone, messages, settings)
    }

    /** Opens the file as a new start of Breu does, and closes it at the end. */
    private fun <T> use(context: Context = this.context, block: suspend (FocusSource) -> T): T = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            block(FocusSource(AppsSource(context, scope), DefaultApps(context), file, scope))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun FocusSource.now() = (groups.first() as DataResult.Ok).value

    private fun names(apps: List<App>) = apps.map { it.label }

    /** The essential apps and the ones with a pause, by name. */
    private suspend fun FocusSource.names() = now().let { names(it.essential) to names(it.paused) }

    @Test
    fun theAppsOfThePhoneAndKoreaderStartAsEssential() {
        installAll()
        use {
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens", "Telefone") to emptyList<String>(), it.names())
            assertEquals(listOf("Ajustes", "Telefone"), names(it.now().always))
        }
        assertFalse("Reading saves nothing", file.exists())
    }

    @Test
    fun aPhoneWithoutKoreaderHasOnlyTheOthers() {
        install(bank, messages, phone, settings)
        setDefaultApps(phone, messages, settings)
        use {
            assertEquals(listOf("Ajustes", "Mensagens", "Telefone") to emptyList<String>(), it.names())
            assertTrue(it.mark(bank, FocusGroup.Paused))
        }
        // It comes later, after the user has already chosen something.
        install(koreader)
        use {
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens", "Telefone") to listOf("Banco"), it.names())
        }
    }

    @Test
    fun aPhoneWithoutAnyOfThemHasNone() {
        install(bank)
        setDefaultApps(null, null, null)
        use { assertEquals(FocusGroups(emptyList(), emptyList(), emptyList()), it.now()) }
    }

    @Test
    fun anAppIsInOneGroupOnlyAndStaysThereAfterARestart() {
        installAll()
        use {
            assertTrue(it.mark(bank, FocusGroup.Essential))
            assertTrue(it.mark(feed, FocusGroup.Essential))
            assertTrue(it.mark(feed, FocusGroup.Paused))
            assertTrue(it.mark(messages, FocusGroup.Paused))
            assertTrue(it.mark(koreader, null))
        }
        val chosen = listOf("Ajustes", "Banco", "Telefone") to listOf("Feed", "Mensagens")
        use {
            assertEquals(chosen, it.names())
            assertTrue(it.mark(feed, FocusGroup.Essential))
            assertTrue(it.mark(messages, null))
            assertTrue(it.mark(bank, null))
        }
        use { assertEquals(listOf("Ajustes", "Feed", "Telefone") to emptyList<String>(), it.names()) }
    }

    @Test
    fun thePhoneAppAndTheSettingsNeverLeave() {
        installAll()
        use {
            for (app in listOf(phone, settings)) {
                assertTrue(it.mark(app, null))
                assertTrue(it.mark(app, FocusGroup.Paused))
            }
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens", "Telefone") to emptyList<String>(), it.names())
        }
        // Also one that became the phone app after it got a pause.
        use { it.mark(feed, FocusGroup.Paused) }
        setDefaultApps(feed, messages, settings)
        use {
            assertEquals(listOf("Ajustes", "Feed", "KOReader", "Mensagens") to emptyList<String>(), it.names())
            assertEquals(listOf("Ajustes", "Feed"), names(it.now().always))
        }
    }

    @Test
    fun anAppThatIsGoneIsNotShownAndKeepsItsMark() {
        installAll()
        use {
            it.mark(bank, FocusGroup.Essential)
            it.mark(feed, FocusGroup.Paused)
        }
        uninstallApp(bank)
        uninstallApp(feed)
        use {
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens", "Telefone") to emptyList<String>(), it.names())
            it.mark(koreader, null)
        }
        install(bank, feed)
        use { assertEquals(listOf("Ajustes", "Banco", "Mensagens", "Telefone") to listOf("Feed"), it.names()) }
    }

    /** As after the user picks another icon in the app: the entry has another name, and is the only one of its app. */
    @Test
    fun aMarkFollowsAnAppWhoseEntryChanged() {
        installAll()
        use { it.mark(feed, FocusGroup.Paused) }
        uninstallApp(feed)
        val other = feed.copy(activityName = "com.Feed.OtherIcon")
        install(other)
        use {
            assertEquals(listOf("Feed"), it.names().second)
            assertTrue(it.mark(other, null))
            assertEquals("The older mark does not come back", emptyList<String>(), it.names().second)
        }
    }

    @Test
    fun aDamagedFileIsCopiedSaidAndReplacedByTheNextChange() {
        installAll()
        file.writeText("{")
        use {
            val groups = it.now()
            assertTrue(groups.isDamaged)
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens", "Telefone"), names(groups.essential))
            assertEquals("{", File(folder.root, "focus.json.corrupt").readText())
            assertEquals("It stays until a change", "{", file.readText())
            assertTrue(it.mark(feed, FocusGroup.Paused))
            assertEquals(FocusGroups(groups.essential, listOf(feed), groups.always), it.now())
        }
        use { assertFalse(it.now().isDamaged) }
    }

    /** What opening an app asks for says the same as the screen, also when the entry of the app has another name. */
    @Test
    fun onlyAnAppWithAPauseWaits() {
        installAll()
        use {
            assertEquals(null, it.pauseBefore(feed))
            it.mark(feed, FocusGroup.Paused)
            it.mark(koreader, FocusGroup.Paused)
            it.mark(bank, FocusGroup.Essential)
        }
        use { source ->
            suspend fun waiting() = listOf(bank, feed, koreader, messages, phone, settings)
                .filter { source.pauseBefore(it) != null }.toSet()
            assertEquals(setOf(feed, koreader), waiting())
            assertEquals(source.now().paused.toSet(), waiting())
            source.mark(koreader, null)
            assertEquals(setOf(feed), waiting())
            // Its phone app never waits.
            setDefaultApps(feed, messages, settings)
            assertEquals(emptySet<App>(), waiting())
            setDefaultApps(phone, messages, settings)
        }
        uninstallApp(feed)
        val other = feed.copy(activityName = "com.Feed.OtherIcon")
        install(other)
        use { assertEquals(PauseLength.Medium, it.pauseBefore(other)) }
        // With several entries, the mark of the one that is gone stands for none of them.
        val third = feed.copy(activityName = "com.Feed.Third")
        install(third)
        use { assertEquals(listOf(null, null), listOf(other, third).map { app -> it.pauseBefore(app) }) }
        file.writeText("{")
        use { assertEquals(null, it.pauseBefore(other)) }
    }

    @Test
    fun theLengthOfThePauseIsKeptWithTheMarks() {
        installAll()
        use {
            it.mark(feed, FocusGroup.Paused)
            assertEquals(PauseLength.Medium, it.now().pause)
            assertFalse("The default is not written", "pause_seconds" in file.readText())
            assertTrue(it.choosePause(PauseLength.Long))
            assertEquals(listOf("Feed"), it.names().second)
        }
        use {
            assertEquals(PauseLength.Long, it.now().pause)
            it.mark(bank, FocusGroup.Paused)
            assertEquals(PauseLength.Long, it.pauseBefore(bank))
        }
        // From a version with another length.
        file.writeText(file.readText().replace("20", "7"))
        use {
            assertEquals(PauseLength.Medium, it.now().pause)
            assertEquals(PauseLength.Medium, it.pauseBefore(feed))
        }
    }

    @Test
    fun aSaveThatFailsChangesNothing() {
        installAll()
        use { it.mark(bank, FocusGroup.Essential) }
        val before = file.readText()
        // DataStore writes here first, and a folder with something in it cannot be replaced.
        val blocked = File(folder.root, "focus.json.tmp").apply { mkdir() }
        File(blocked, "blocker").writeText("")
        use {
            val shown = it.now()
            assertFalse(it.mark(feed, FocusGroup.Paused))
            assertEquals(shown, it.now())
            assertEquals(before, file.readText())
            assertTrue(blocked.deleteRecursively())
            assertTrue("It can be tried again", it.mark(feed, FocusGroup.Paused))
            assertEquals(listOf("Feed"), it.names().second)
        }
    }

    /** Neither the list of apps nor what Android says about them can end Breu. */
    @Test
    fun aPhoneThatDoesNotAnswerIsNoCrash() {
        installAll()
        fun without(vararg services: String) = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name in services) throw SecurityException("com.Telefone") else super.getSystemService(name)
        }
        use(without(Context.LAUNCHER_APPS_SERVICE)) { assertEquals(DataResult.Invalid, it.groups.first()) }
        use(without(Context.TELECOM_SERVICE)) {
            assertEquals(listOf("Ajustes", "KOReader", "Mensagens"), it.names().first)
        }
        val logs = ShadowLog.getLogs().filter { it.tag == "Breu" && "default one" in it.msg }
        assertTrue(logs.isNotEmpty())
        assertEquals(emptyList<String>(), logs.map { "${it.msg} ${it.throwable}" }.filter { "Telefone" in it })
    }
}
