package dev.migpbor.breu.modules.apps

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.UiTestSources
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Theme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The one screen that chooses apps, on top of the real data sources. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class AppPickerTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val icons = AppIconSource(context, UiTestSources.dispatcher)
    private val scope = UiTestSources.scope()

    private val apps = listOf(
        app("Agenda"), app("Authenticator", "com.google.auth"), app("Authenticator", "com.azure.auth"), app("Banco"),
        app("Câmera"), app("Drive"), app("Fotos"), app("Gmail"), app("Mapas"), app("Notas"), app("Player"),
        app("Relógio"), app("Saúde"), app("Spotify"), app("Telefone"), app("WhatsApp"), app("YouTube")
    )

    private val chosenActions = mutableListOf<QuickAction>()
    private val checked = mutableStateListOf<String>()
    private var finished by mutableStateOf(0)

    private fun app(label: String, packageName: String = "com.$label") = App(packageName, "$packageName.Main", label)

    private fun source(context: Context, installed: List<App>): AppsSource {
        installed.forEach { installApp(it, ColorDrawable(0xFF1E88E5.toInt())) }
        // First, so that no screenshot depends on how long that takes.
        runBlocking { installed.forEach { icons.mainColor(it) } }
        return AppsSource(context, scope)
    }

    private fun show(
        darkTheme: Boolean = true,
        installed: List<App> = apps,
        context: Context = this.context,
        look: AppListLook = AppListLook(AppStyle.Dots),
        theme: Theme = DefaultTheme,
        content: @Composable (AppsSource, AppPicker) -> Unit
    ) {
        val source = source(context, installed)
        val picker = AppPicker(source, icons)
        compose.setContent {
            BreuTheme(darkTheme = darkTheme, theme = theme) {
                CompositionLocalProvider(LocalAppListLook provides look) { content(source, picker) }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun One(picker: AppPicker, chosen: QuickAction = QuickAction.OpenApp(app("Mapas"))) =
        ActionPicker(picker, "Tap", chosen, onChoose = { chosenActions += it })

    @Composable
    private fun Several(picker: AppPicker) = picker.Several(
        title = "Apps in Estudo",
        chosen = apps.filter { it.label in checked },
        onToggle = { if (!checked.remove(it.label)) checked += it.label },
        onDone = { finished++ }
    )

    /** Slides from the top of the letters to [letter]. */
    private fun slideTo(letter: String) {
        val letters = listOf("A", "B", "C", "D", "F", "G", "M", "N", "P", "R", "S", "T", "W", "Y")
        compose.onNodeWithContentDescription("Letters on the edge").performTouchInput {
            down(Offset(centerX, 1f))
            moveBy(Offset(0f, viewConfiguration.touchSlop + 1))
            moveTo(Offset(centerX, height * (letters.indexOf(letter) + 0.5f) / letters.size))
            up()
        }
        compose.waitForIdle()
    }

    private val field
        get() = compose.onNode(hasSetTextAction())

    private fun largeLetter(letter: String) = compose.onNode(isHeading() and hasContentDescription(letter))

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun theLettersFindAnApp() {
        show { _, picker -> One(picker) }
        slideTo("S")
        largeLetter("S").assertIsDisplayed()
        compose.onNodeWithText("Nothing").assertDoesNotExistOnScreen()
        compose.onNodeWithText("Spotify").assertIsDisplayed().performClick()
        assertEquals("Spotify", (chosenActions.single() as QuickAction.OpenApp).app?.label)
    }

    /** What is above the letters is laid out also when it was scrolled away. */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertDoesNotExistOnScreen() {
        val field = field.getUnclippedBoundsInRoot()
        assertTrue(getUnclippedBoundsInRoot().bottom <= field.bottom + 1.dp)
    }

    @Test
    fun theSearchFindsAnAppAndEnterChoosesTheFirst() {
        show { _, picker -> One(picker) }
        field.performTextInput("sau")
        compose.onNodeWithText("Saúde").assertIsDisplayed()
        compose.onNodeWithText("Spotify").assertDoesNotExist()
        compose.onNodeWithText("Nothing").assertDoesNotExist()
        compose.onNodeWithContentDescription("Letters on the edge").assertDoesNotExist()
        field.performImeAction()
        assertEquals("Saúde", (chosenActions.single() as QuickAction.OpenApp).app?.label)
        field.performTextInput("xyz")
        compose.onNodeWithText("No app with this name.").assertIsDisplayed()
        field.performImeAction()
        assertEquals(1, chosenActions.size)
    }

    @Test
    fun theChosenAppIsAboveTheOtherActionsAndMarkedInTheList() {
        show { _, picker -> One(picker) }
        assertTrue(top("Mapas") < top("Nothing"))
        assertTrue(top("Breu settings") < largeLetter("A").getUnclippedBoundsInRoot().top)
        compose.onAllNodes(isSelected()).assertCountEquals(1)
        slideTo("M")
        compose.onAllNodes(hasText("Mapas") and isSelected()).assertCountEquals(2)
        compose.onAllNodes(isSelected()).assertCountEquals(2)
    }

    @Test
    fun anotherActionThatIsChosenIsMarkedInItsPlace() {
        show { _, picker -> One(picker, QuickAction.Settings) }
        compose.onNodeWithText("Breu settings").assertIsSelected().performClick()
        compose.onNode(hasText("Search apps") and isSelectable()).performClick()
        assertEquals(listOf(QuickAction.Settings, QuickAction.Search), chosenActions)
    }

    @Test
    fun scrollingTakesTheActionsAwayFirst() {
        show { _, picker -> One(picker) }
        val before = top("Agenda") - top("Nothing")
        compose.onRoot().performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, 60.dp.toPx()), endVelocity = 0f)
        }
        compose.waitForIdle()
        assertEquals("The list has not moved", before.value, (top("Agenda") - top("Nothing")).value, 1f)
        repeat(6) { compose.onRoot().performTouchInput { swipeUp(startY = height * 0.9f, endY = height * 0.4f) } }
        // The large one, above the one in the list.
        compose.onAllNodes(isHeading() and hasContentDescription("Y")).onFirst().assertIsDisplayed()
    }

    @Test
    fun severalAppsAreCheckedUntilTheUserIsDone() {
        show { _, picker -> Several(picker) }
        slideTo("S")
        compose.onNodeWithText("Spotify").assertIsOff().performClick().assertIsOn()
        assertEquals(0, finished)
        field.performTextInput("dri")
        compose.onNodeWithText("Drive").performClick().assertIsOn()
        field.performImeAction()
        assertEquals("Enter checks nothing", listOf("Spotify", "Drive"), checked.toList())
        compose.onNodeWithText("Done").performClick()
        assertEquals(1, finished)
    }

    @Test
    fun withoutLettersTheListAndTheSearchStay() {
        show(look = AppListLook(AppStyle.Dots, IndexEdge.Off)) { _, picker -> Several(picker) }
        compose.onNodeWithContentDescription("Letters on the edge").assertDoesNotExist()
        largeLetter("A").assertIsDisplayed()
        field.performTextInput("tele")
        compose.onNodeWithText("Telefone").performClick().assertIsOn()
    }

    /** On a screen this low the actions leave no room for the list until they are scrolled away. */
    @Test
    @Config(qualifiers = "en-w640dp-h320dp-xhdpi", fontScale = 2f)
    fun everyAppIsReachableOnALowScreenWithLargeText() {
        show { _, picker -> One(picker) }
        slideTo("S")
        compose.onNodeWithText("Saúde").performClick()
        assertEquals("Saúde", (chosenActions.single() as QuickAction.OpenApp).app?.label)
    }

    /** Beside the list of the letters, with the same apps. */
    private fun captureBesideTheList(theme: String) {
        checked += listOf("Agenda", "Câmera")
        show(darkTheme = theme == "dark") { source, picker ->
            val index =
                AlphabetIndex(source, icons, FavoritesSource(source, File(folder.root, "favorites.json"), scope))
            Row {
                val screen = Modifier.width(360.dp).fillMaxHeight()
                Box(screen) {
                    index.Around(IndexEdge.Right, NavigationStyle.Pages, AppStyle.Dots, open = true, onOpen = {}) {}
                }
                Box(screen) { One(picker) }
                Box(screen) { Several(picker) }
            }
        }
        compose.captureScreen("app_picker_beside_list_$theme")
    }

    @Test
    @Config(qualifiers = "en-w1080dp-h780dp-xhdpi")
    fun besideTheListDark() = captureBesideTheList("dark")

    @Test
    @Config(qualifiers = "en-w1080dp-h780dp-xhdpi")
    fun besideTheListLight() = captureBesideTheList("light")

    private fun capturePersiana(theme: String) {
        checked += "Spotify"
        var one by mutableStateOf(true)
        show(darkTheme = theme == "dark", theme = Persiana) { _, picker -> if (one) One(picker) else Several(picker) }
        compose.captureScreen("persiana_app_picker_$theme")
        slideTo("M")
        compose.captureScreen("persiana_app_picker_letter_$theme")
        one = false
        compose.waitForIdle()
        slideTo("S")
        compose.captureScreen("persiana_app_picker_several_$theme")
    }

    @Test
    fun persianaDark() = capturePersiana("dark")

    @Test
    fun persianaLight() = capturePersiana("light")

    private fun captureStates(theme: String) {
        checked += "Spotify"
        var one by mutableStateOf(true)
        show(darkTheme = theme == "dark") { _, picker -> if (one) One(picker) else Several(picker) }
        slideTo("M")
        compose.captureScreen("app_picker_one_letter_$theme")
        field.performTextInput("auth")
        compose.captureScreen("app_picker_one_search_$theme")
        one = false
        compose.waitForIdle()
        slideTo("S")
        compose.captureScreen("app_picker_several_letter_$theme")
    }

    @Test
    fun statesDark() = captureStates("dark")

    @Test
    fun statesLight() = captureStates("light")

    private fun captureMissing(theme: String) {
        show(darkTheme = theme == "dark") { _, picker -> One(picker, QuickAction.OpenApp("Loja", app = null)) }
        compose.captureScreen("app_picker_missing_app_$theme")
    }

    @Test
    fun missingAppDark() = captureMissing("dark")

    @Test
    fun missingAppLight() = captureMissing("light")

    private fun captureEmpty(theme: String) {
        show(darkTheme = theme == "dark", installed = emptyList()) { _, picker -> One(picker, QuickAction.Nothing) }
        compose.onNodeWithText("No apps to show.").assertIsDisplayed()
        compose.captureScreen("app_picker_empty_$theme")
    }

    @Test
    fun emptyDark() = captureEmpty("dark")

    @Test
    fun emptyLight() = captureEmpty("light")

    private fun captureUnreadable(theme: String) {
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                if (name == Context.LAUNCHER_APPS_SERVICE) throw SecurityException("Not allowed")
                return super.getSystemService(name)
            }
        }
        show(darkTheme = theme == "dark", context = failing) { _, picker -> Several(picker) }
        compose.onNodeWithText("The apps could not be read.").assertIsDisplayed()
        compose.onAllNodes(isToggleable()).assertCountEquals(0)
        compose.captureScreen("app_picker_error_$theme")
    }

    @Test
    fun unreadableDark() = captureUnreadable("dark")

    @Test
    fun unreadableLight() = captureUnreadable("light")

    private fun captureLargeText(theme: String) {
        show(darkTheme = theme == "dark") { _, picker -> One(picker) }
        compose.captureScreen("app_picker_large_text_pt_$theme")
    }

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = captureLargeText("dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = captureLargeText("light")
}
