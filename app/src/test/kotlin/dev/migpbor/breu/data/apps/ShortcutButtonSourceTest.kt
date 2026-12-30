package dev.migpbor.breu.data.apps

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.apps.QuickAction.OpenApp
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Android replaces a label it cannot draw with the package name, so the labels need the real graphics. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShortcutButtonSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "button.json")
    private val agenda = App("com.agenda", "com.agenda.Main", "Agenda", apkPath = "/agenda")
    private val maps = App("com.mapas", "com.mapas.Main", "Mapas", apkPath = "/mapas")

    /** Opens the file as a new start of Breu does, and closes it at the end. */
    private fun <T> withSource(block: suspend (ShortcutButtonSource) -> T): T = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val apps = AppsSource(ApplicationProvider.getApplicationContext<Application>(), scope)
        try {
            withTimeout(10_000) { block(ShortcutButtonSource(apps, file, scope)) }
        } finally {
            job.cancelAndJoin()
        }
    }

    /** Waits for the app list when [expected] needs it. */
    private fun assertButton(expected: ShortcutButton) =
        assertEquals(expected, withSource { source -> source.button.first { it == expected } })

    private fun choose(tap: QuickAction, swipeUp: QuickAction) = withSource {
        assertTrue(it.setSide(ButtonSide.Left))
        assertTrue(it.setAction(ButtonGesture.Tap, tap))
        assertTrue(it.setAction(ButtonGesture.SwipeUp, swipeUp))
    }

    @Test
    fun itStartsOffAndReadingSavesNothing() {
        assertEquals(ShortcutButton(), withSource { it.button.first() })
        assertFalse(file.exists())
    }

    @Test
    fun theSideAndBothActionsSurviveARestart() {
        installApp(agenda)
        installApp(maps)
        choose(OpenApp(agenda), OpenApp(maps))
        assertButton(ShortcutButton(ButtonSide.Left, OpenApp(agenda), OpenApp(maps)))
        choose(QuickAction.Search, QuickAction.Settings)
        assertButton(ShortcutButton(ButtonSide.Left, QuickAction.Search, QuickAction.Settings))
        choose(QuickAction.Nothing, OpenApp(agenda))
        assertButton(ShortcutButton(ButtonSide.Left, QuickAction.Nothing, OpenApp(agenda)))
    }

    @Test
    fun theStyleSurvivesARestartAndOtherChanges() {
        val style = ButtonStyle(ButtonLook.Ring, ButtonColor.App, ButtonDistance.Far, ButtonSize.Smaller)
        withSource { source ->
            assertTrue(source.setStyle { it.copy(look = style.look, color = style.color) })
            assertTrue(source.setStyle { it.copy(distance = style.distance, size = style.size) })
            assertTrue(source.setSide(ButtonSide.Center))
        }
        choose(QuickAction.Search, QuickAction.Settings)
        withSource { it.setSide(ButtonSide.Center) }
        assertButton(ShortcutButton(ButtonSide.Center, QuickAction.Search, QuickAction.Settings, style))
    }

    @Test
    fun turningItOffKeepsTheActions() {
        choose(QuickAction.Search, QuickAction.Settings)
        withSource { it.setSide(ButtonSide.Off) }
        assertButton(ShortcutButton(ButtonSide.Off, QuickAction.Search, QuickAction.Settings))
    }

    @Test
    fun anAppThatIsGoneOpensNothingUntilItComesBack() {
        installApp(agenda)
        installApp(maps)
        choose(OpenApp(agenda), OpenApp(maps))
        uninstallApp(agenda)
        val gone = OpenApp("Agenda", app = null)
        assertButton(ShortcutButton(ButtonSide.Left, gone, OpenApp(maps)))

        // Another change does not lose it.
        withSource { it.setSide(ButtonSide.Right) }
        installApp(agenda)
        assertButton(ShortcutButton(ButtonSide.Right, OpenApp(agenda), OpenApp(maps)))
    }

    /** The names here are written out on purpose: phones have them saved. */
    @Test
    fun theSavedFormatIsRead() {
        installApp(agenda)
        file.writeText(
            """{"side":"right","tap":{"type":"app","pin":{"packageName":"com.agenda",""" +
                """"activityName":"com.agenda.Main"},"name":"Agenda"},"swipe_up":{"type":"search"}}"""
        )
        assertButton(ShortcutButton(ButtonSide.Right, OpenApp(agenda), QuickAction.Search))
        file.writeText("""{"side":"left","tap":{"type":"nothing"},"swipe_up":{"type":"settings"}}""")
        assertButton(ShortcutButton(ButtonSide.Left, QuickAction.Nothing, QuickAction.Settings))

        fun written(style: String) =
            """{"side":"center","tap":{"type":"nothing"},"swipe_up":{"type":"nothing"},"style":{$style}}"""
        val looks = listOf("theme", "line", "dot", "arrow", "ring", "name", "icon", "invisible")
        looks.zip(ButtonLook.entries).forEach { (name, look) ->
            file.writeText(written(""""look":"$name""""))
            assertButton(ShortcutButton(ButtonSide.Center, style = ButtonStyle(look)))
        }
        val others = listOf(
            """"color":"app","distance":"near","size":"smaller"""" to
                ButtonStyle(color = ButtonColor.App, distance = ButtonDistance.Near, size = ButtonSize.Smaller),
            """"color":"white","distance":"theme","size":"theme"""" to ButtonStyle(),
            """"color":"gray","distance":"far","size":"larger"""" to
                ButtonStyle(color = ButtonColor.Gray, distance = ButtonDistance.Far, size = ButtonSize.Larger)
        )
        others.forEach { (text, style) ->
            file.writeText(written(text))
            assertButton(ShortcutButton(ButtonSide.Center, style = style))
        }
    }

    @Test
    fun aDamagedFileTurnsItOffAndCanBeReplaced() {
        file.writeText("{")
        assertButton(ShortcutButton())
        choose(QuickAction.Search, QuickAction.Nothing)
        assertButton(ShortcutButton(ButtonSide.Left, QuickAction.Search))
    }

    @Test
    fun aFileThatCannotBeUsedSaysThatNothingWasSaved() {
        file.mkdirs()
        assertEquals(ShortcutButton(), withSource { it.button.first() })
        assertFalse(withSource { it.setSide(ButtonSide.Left) })
    }
}
