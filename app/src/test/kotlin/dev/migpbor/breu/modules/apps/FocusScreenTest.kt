package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.focus.FocusGroup
import dev.migpbor.breu.data.focus.FocusSource
import dev.migpbor.breu.data.focus.setDefaultApps
import dev.migpbor.breu.data.koreader.KOREADER_PACKAGE
import dev.migpbor.breu.platform.DefaultApps
import dev.migpbor.breu.runWithMainThread
import dev.migpbor.breu.ui.theme.BreuTheme
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The choice of the focus apps, on top of the real data sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class FocusScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val restoration = StateRestorationTester(compose)
    private val file
        get() = File(folder.root, "focus.json")

    private val settings = app("Ajustes")
    private val bank = app("Banco")
    private val feed = app("Feed")
    private val messages = app("Mensagens")
    private val phone = app("Telefone")
    private val apps = listOf(
        app("Agenda"), settings, bank, app("Câmera"), feed, App(KOREADER_PACKAGE, "Main", "KOReader"), app("Mapas"),
        messages, phone, app("Vídeos")
    )

    private var saveFailures by mutableIntStateOf(0)
    private var closed = 0

    private fun app(label: String) = App("com.$label", "com.$label.Main", label)

    /** @param chosen whether the user has already put an app in each group. */
    private fun show(
        theme: String = "dark",
        chosen: Boolean = true,
        installed: List<App> = apps,
        context: Context = this.context
    ) {
        val icons = AppIconSource(context, UiTestSources.dispatcher)
        installed.forEach { installApp(it, ColorDrawable(0xFF1E88E5.toInt())) }
        // First, so that no screenshot depends on how long that takes.
        runBlocking { installed.forEach { icons.mainColor(it) } }
        setDefaultApps(phone, messages, settings)
        val scope = UiTestSources.scope()
        val source = AppsSource(context, scope)
        val focus = FocusSource(source, DefaultApps(context), file, scope)
        if (chosen) {
            runWithMainThread {
                focus.mark(bank, FocusGroup.Essential)
                focus.mark(feed, FocusGroup.Paused)
            }
        }
        val picker = AppPicker(source, icons)
        val groups = LastKnown(focus.groups)
        restoration.setContent {
            val saves = rememberCoroutineScope()
            BreuTheme(darkTheme = theme == "dark") {
                CompositionLocalProvider(LocalAppListLook provides AppListLook(AppStyle.Dots)) {
                    FocusScreen(
                        groups = groups.value(),
                        picker = picker,
                        onMark = { app, group ->
                            saves.launch { if (focus.mark(app, group)) saveFailures = 0 else saveFailures++ }
                        },
                        onPauseChange = { saves.launch { focus.choosePause(it) } },
                        saveFailures = saveFailures,
                        onClose = { closed++ }
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun row(name: String) = compose.onNode(isToggleable() and hasText(name))

    private fun waitForRow(name: String, line: String) = compose.waitUntil("$name: $line", 5_000) {
        compose.onAllNodes(isToggleable() and hasText(name) and hasText(line)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = compose.waitUntil(text, 5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun anAppMovesFromOneGroupToTheOther() {
        show()
        compose.onNodeWithText("5 apps").assertIsDisplayed()
        compose.onNodeWithText("1 app").assertIsDisplayed()
        click("Apps with a pause")
        row("Feed").assertIsOn()
        row("Banco").assertIsOff().performClick()
        compose.waitUntil("The other group", 5_000) {
            compose.onAllNodes(hasText("Banco") and hasText("Essential")).fetchSemanticsNodes().isEmpty()
        }
        row("Banco").assertIsOn()
        click("Done")
        waitForText("2 apps")
        compose.onNodeWithText("4 apps").assertIsDisplayed()
        click("Essential apps")
        waitForRow("Banco", "With a pause")
        row("Banco").assertIsOff()
        assertEquals(0, closed)
        click("Done")
        click("Settings")
        assertEquals(1, closed)
    }

    @Test
    fun thePhoneAndTheSettingsCannotBeChangedInAnyGroup() {
        show(chosen = false)
        click("Essential apps")
        waitForRow("Ajustes", "Always essential")
        row("Ajustes").assertIsOn().assertIsNotEnabled().performClick().assertIsOn()
        row("KOReader").assertIsOn().performClick()
        compose.waitUntil("KOReader can leave", 5_000) {
            compose.onAllNodes(hasText("KOReader")).fetchSemanticsNodes().isNotEmpty() && file.isFile
        }
        compose.waitForIdle()
        row("KOReader").assertIsOff()
        click("Done")
        click("Apps with a pause")
        waitForRow("Ajustes", "Always essential")
        row("Ajustes").assertIsOff().assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("tele")
        row("Telefone").assertIsOff().assertIsNotEnabled()
    }

    @Test
    fun theUserChoosesHowLongThePauseIs() {
        show()
        compose.onNodeWithText("10 s").assertIsSelected()
        click("20 s")
        compose.waitUntil("It is saved", 5_000) {
            compose.onAllNodes(hasText("20 s") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("10 s").assertIsNotSelected()
        assertTrue("\"pause_seconds\":20" in file.readText())
        compose.onNodeWithText("not from a notification", substring = true).assertIsDisplayed()
    }

    @Test
    fun theOpenGroupIsStillThereAfterBreuIsRebuilt() {
        show()
        click("Apps with a pause")
        restoration.emulateSavedInstanceStateRestore()
        waitForText("They open after a pause.")
        row("Feed").assertIsOn()
    }

    /** Every picture of one language and theme. */
    private fun captureAll(theme: String, language: String) {
        val portuguese = "pt" in language
        show(theme)
        compose.captureScreen("focus_${language}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark", marksOne = true)
        click(if (portuguese) "Apps essenciais" else "Essential apps")
        compose.captureScreen("focus_essential_${language}_$theme")
        compose.onNode(hasSetTextAction()).performTextInput("tele")
        row("Telefone").assertIsDisplayed().assertIsNotEnabled()
        compose.captureScreen("focus_search_${language}_$theme")
        click(if (portuguese) "Concluir" else "Done")
        click(if (portuguese) "Apps com pausa" else "Apps with a pause")
        compose.captureScreen("focus_paused_${language}_$theme")
    }

    @Test fun englishDark() = captureAll("dark", "en")

    @Test fun englishLight() = captureAll("light", "en")

    @Test
    @Config(qualifiers = "+pt")
    fun portugueseDark() = captureAll("dark", "pt")

    @Test
    @Config(qualifiers = "+pt")
    fun portugueseLight() = captureAll("light", "pt")

    @Test
    @Config(fontScale = 2f)
    fun largeTextDark() = captureAll("dark", "large_text_en")

    @Test
    @Config(fontScale = 2f)
    fun largeTextLight() = captureAll("light", "large_text_en")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextInPortugueseDark() = captureAll("dark", "large_text_pt")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextInPortugueseLight() = captureAll("light", "large_text_pt")

    /** One line says so, in both places, until a change that can be saved. */
    private fun captureDamaged(theme: String) {
        file.writeText("{")
        // Without a copy nothing replaces it.
        val blocked = File(folder.root, "focus.json.corrupt").apply { mkdir() }
        File(blocked, "blocker").writeText("")
        show(theme, chosen = false)
        val damaged = "Apps not readable. Choose again."
        compose.onNodeWithText(damaged).assertIsDisplayed()
        compose.captureScreen("focus_damaged_$theme")
        click("Essential apps")
        compose.onNodeWithText(damaged).assertIsDisplayed()
        row("KOReader").assertIsOn()
        compose.captureScreen("focus_essential_damaged_$theme")

        row("Banco").performClick()
        waitForText("The change could not be saved. Try again.")
        row("Banco").assertIsOff()
        compose.captureScreen("focus_essential_not_saved_$theme")
        click("Done")
        compose.captureScreen("focus_not_saved_$theme")
        assertEquals("{", file.readText())

        assertTrue(blocked.deleteRecursively())
        click("Essential apps")
        row("Banco").performClick()
        waitForText("They stay visible in focus mode.")
        row("Banco").assertIsOn()
        assertEquals("{", File(folder.root, "focus.json.corrupt").readText())
    }

    @Test fun damagedDark() = captureDamaged("dark")

    @Test fun damagedLight() = captureDamaged("light")

    private fun captureUnreadable(theme: String) {
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed")
                return super.getSystemService(name)
            }
        }
        show(theme, chosen = false, installed = emptyList(), context = failing)
        compose.captureScreen("focus_error_$theme")
    }

    @Test fun unreadableDark() = captureUnreadable("dark")

    @Test fun unreadableLight() = captureUnreadable("light")

    private fun captureEmpty(theme: String) {
        show(theme, chosen = false, installed = listOf(app("Agenda")))
        compose.captureScreen("focus_empty_$theme")
    }

    @Test fun emptyDark() = captureEmpty("dark")

    @Test fun emptyLight() = captureEmpty("light")
}
