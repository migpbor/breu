package dev.migpbor.breu.ui.settings

import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.nav.AppLooks
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.ButtonColor
import dev.migpbor.breu.data.apps.ButtonDistance
import dev.migpbor.breu.data.apps.ButtonGesture
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.ButtonStyle
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.QuickAction.OpenApp
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.modules.apps.ActionPicker
import dev.migpbor.breu.modules.apps.AppPicker
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class ButtonSettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val apps = listOf("Agenda", "Câmera", "Mapas", "Mensagens", "Telefone")
        .map { App("com.$it", "com.$it.Main", it) }
    private val chosen = ShortcutButton(ButtonSide.Right, tap = OpenApp(apps[0]), swipeUp = QuickAction.Search)
    private val missing = chosen.copy(swipeUp = OpenApp("Banco", app = null))

    private var button by mutableStateOf(ShortcutButton())
    private val changes = mutableListOf<Any>()

    private fun show(
        button: ShortcutButton,
        darkTheme: Boolean = true,
        theme: Theme = DefaultTheme,
        context: Context = ApplicationProvider.getApplicationContext()
    ) {
        this.button = button
        apps.forEachIndexed { index, app ->
            installApp(app, ColorDrawable(if (index == 0) 0xFF2E9E44.toInt() else 0xFFD32F2F.toInt()))
        }
        val icons = AppIconSource(context, UiTestSources.dispatcher)
        val picker = AppPicker(
            AppsSource(context, UiTestSources.scope()),
            icons
        )
        compose.setContent {
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                ButtonSettingsScreen(
                    button = this.button,
                    onSideChange = {
                        changes += it
                        this.button = this.button.copy(side = it)
                    },
                    onActionChange = { gesture, action -> changes += gesture to action },
                    onStyleChange = { this.button = this.button.copy(style = it(this.button.style)) },
                    looks = AppLooks(icons, ColorPolicy()),
                    saveFailures = 0,
                    back = "Settings",
                    onClose = {}
                ) { gesture, action, onChoose -> ActionPicker(picker, gesture, action, onChoose) }
            }
        }
    }

    @Test
    fun theActionsShowOnlyWhileTheButtonIsOn() {
        show(ShortcutButton())
        compose.onNodeWithText("Off").assertIsSelected()
        compose.onNodeWithText("Tap").assertDoesNotExist()
        compose.onNodeWithText("Left side").performClick()
        compose.onNodeWithText("Tap").assertIsDisplayed()
        assertEquals(listOf<Any>(ButtonSide.Left), changes)
    }

    @Test
    fun eachGestureGetsAnyAction() {
        show(chosen)
        compose.onNodeWithText("Tap").performClick()
        // Above the others, and in its place among them.
        compose.onAllNodesWithText("Agenda").assertCountEquals(2).assertAll(isSelected())
        compose.onNodeWithText("Mapas").performScrollTo().performClick()
        // The choice goes back to the button.
        compose.onNodeWithText("Swipe up").performClick()
        compose.onNode(hasText("Search apps") and isSelectable()).assertIsSelected()
        compose.onNodeWithText("Breu settings").performClick()
        compose.onNodeWithText("Swipe up").performClick()
        compose.onNodeWithText("Nothing").performClick()
        assertEquals(
            listOf<Any>(
                ButtonGesture.Tap to OpenApp(apps[2]),
                ButtonGesture.SwipeUp to QuickAction.Settings,
                ButtonGesture.SwipeUp to QuickAction.Nothing
            ),
            changes
        )
    }

    @Test
    fun theAppsThatCannotBeReadAreExplained() {
        val failing = object : ContextWrapper(ApplicationProvider.getApplicationContext()) {
            override fun getSystemService(name: String): Any? {
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed")
                return super.getSystemService(name)
            }
        }
        show(chosen, context = failing)
        compose.onNodeWithText("Tap").performClick()
        compose.onNodeWithText("The apps could not be read.").assertIsDisplayed()
        compose.onNodeWithText("Nothing").assertIsDisplayed()
    }

    @Test
    fun everyChoiceChangesTheStyle() {
        show(chosen)
        fun choose(label: String) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            compose.onNodeWithText(label).assertIsSelected()
        }
        listOf("Line", "Gray", "Far", "Larger").forEach(::choose)
        assertEquals(
            ButtonStyle(ButtonLook.Line, ButtonColor.Gray, ButtonDistance.Far, ButtonSize.Larger),
            button.style
        )
        listOf("Dot", "Arrow", "Ring", "Name", "Icon", "Invisible").forEach {
            choose(it)
            assertEquals(ButtonLook.valueOf(it), button.style.look)
        }
        assertEquals(chosen, button.copy(style = ButtonStyle()))
    }

    @Test
    fun aChoiceWithoutEffectIsNotShown() {
        show(chosen)
        fun assertGroups(vararg titles: String) {
            val all = listOf("Color", "Distance from the edge", "Size")
            assertEquals(
                titles.toList(),
                all.filter {
                    compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()
                }
            )
        }
        assertGroups("Distance from the edge", "Size")
        compose.onNodeWithText("Ring").performScrollTo().performClick()
        assertGroups("Color", "Distance from the edge", "Size")
        compose.onNodeWithText("Center").performScrollTo().performClick()
        assertGroups("Color", "Size")
        compose.onNodeWithText("Invisible").performScrollTo().performClick()
        assertGroups()
    }

    private fun capture(name: String, button: ShortcutButton, theme: String, marksOne: Boolean = true) {
        show(button, darkTheme = theme == "dark")
        compose.captureScreen("button_settings_${name}_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark", marksOne = marksOne)
    }

    private val quiet = chosen.copy(
        side = ButtonSide.Center,
        swipeUp = OpenApp(apps[2]),
        style = ButtonStyle(ButtonLook.Line)
    )

    @Test
    fun quietDark() = capture("quiet", quiet, "dark")

    @Test
    fun quietLight() = capture("quiet", quiet, "light")

    private fun captureIn(theme: Theme, version: String) {
        show(quiet.copy(style = ButtonStyle()), darkTheme = version == "dark", theme = theme)
        compose.captureScreen("button_settings_${theme.id}_$version")
    }

    @Test
    fun reticulaDark() = captureIn(Reticula, "dark")

    @Test
    fun reticulaLight() = captureIn(Reticula, "light")

    @Test
    fun persianaDark() = captureIn(Persiana, "dark")

    @Test
    fun persianaLight() = captureIn(Persiana, "light")

    private fun captureEnd(version: String) {
        show(chosen, darkTheme = version == "dark")
        compose.onNodeWithText("Larger").performScrollTo()
        compose.captureScreen("button_settings_end_$version")
    }

    @Test
    fun endDark() = captureEnd("dark")

    @Test
    fun endLight() = captureEnd("light")

    @Test
    fun offDark() = capture("off", ShortcutButton(), "dark")

    @Test
    fun offLight() = capture("off", ShortcutButton(), "light")

    @Test
    fun onDark() = capture("on", chosen, "dark")

    @Test
    fun onLight() = capture("on", chosen, "light")

    @Test
    fun missingAppDark() = capture("missing_app", missing, "dark")

    @Test
    fun missingAppLight() = capture("missing_app", missing, "light")

    /** What is marked comes further down. */
    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = capture("large_text_pt", missing, "dark", marksOne = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = capture("large_text_pt", missing, "light", marksOne = false)

    /** There each look has a line of its own, with what it is in words. */
    private fun captureLooksInLargeText(version: String) {
        show(quiet, darkTheme = version == "dark")
        compose.onNodeWithText("Seta").performScrollTo()
        compose.captureScreen("button_settings_looks_large_text_pt_$version")
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun looksInLargeTextDark() = captureLooksInLargeText("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun looksInLargeTextLight() = captureLooksInLargeText("light")
}
