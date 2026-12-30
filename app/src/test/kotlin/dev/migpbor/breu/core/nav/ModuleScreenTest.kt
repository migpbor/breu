package dev.migpbor.breu.core.nav

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.migpbor.breu.MainActivity
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.removingModule
import dev.migpbor.breu.core.module.undoingRemoval
import dev.migpbor.breu.runWithMainThread
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole launcher, with the module on the second page and nothing but a clock on the start page. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DiaryApplication::class, qualifiers = "en-w360dp-h780dp-xhdpi")
class ModuleScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<DiaryApplication>()

    private fun launch(
        themeId: String = "fresta",
        style: ThemeStyle = ThemeStyle.Dark,
        test: ActivityScenario<MainActivity>.() -> Unit
    ) {
        val layout = Layout(
            theme = style,
            themeId = themeId,
            pages = listOf(
                Page("start", modules = listOf(ModuleInstance("clock_1", ModuleIds.CLOCK))),
                Page(
                    "days",
                    modules = listOf(ModuleInstance("clock_2", ModuleIds.CLOCK), ModuleInstance("diary_1", "diary"))
                )
            )
        )
        File(app.filesDir, "layout.json").writeText(layout.toJson())
        ActivityScenario.launch(MainActivity::class.java).use(test)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) = compose.waitUntil(what, timeoutMillis = 5_000) {
        compose.waitForIdle()
        condition()
    }

    private fun isThere(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) = waitUntil("$text is on screen") { isThere(text) }

    private fun waitForStartPage() = waitUntil("The start page") {
        !isThere("Monday") && !isThere("About Monday") && dot("Page 1 of 2")
    }

    private fun dot(description: String) =
        compose.onAllNodes(hasContentDescription(description, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun goToDays() {
        waitForStartPage()
        compose.onRoot().performTouchInput { swipeLeft() }
        waitUntil("The second page") { dot("Page 2 of 2") }
    }

    private fun open(day: String) {
        waitForText(day)
        compose.onNodeWithText(day).performClick()
        waitForText("About $day")
    }

    private fun type(text: String) =
        compose.onNodeWithContentDescription(DiaryModule.SCREEN_FIELD).performTextInput(text)

    private fun ActivityScenario<MainActivity>.pressBack() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun ActivityScenario<MainActivity>.pressHome() = onActivity {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, home)
    }

    @Test
    fun backReturnsToTheSamePage() = launch {
        goToDays()
        open("Monday")
        assertTrue("The page is not found below it", !isThere("Tuesday"))
        pressBack()
        waitForText("Tuesday")
        assertTrue(dot("Page 2 of 2"))
        open("Tuesday")
        compose.onNodeWithText("Back").performClick()
        waitForText("Monday")
        assertTrue(dot("Page 2 of 2"))
    }

    /** There the module is closed until the user opens it, and it is still the open one after Back. */
    @Test
    fun backReturnsToTheSamePlaceWithOneOpenModule() = launch(themeId = "persiana") {
        goToDays()
        waitForText("Favorite")
        assertTrue("It is closed", !isThere("Monday"))
        compose.onNode(hasText("Favorite") and hasStateDescription("Closed")).performClick()
        open("Monday")
        pressBack()
        waitForText("Monday")
        compose.onNode(hasContentDescription("Favorite") and hasStateDescription("Open")).assertExists()
        assertTrue(dot("Page 2 of 2"))
    }

    @Test
    fun homeClosesItAndGoesToTheStartPage() = launch {
        goToDays()
        open("Monday")
        type("Rain")
        pressHome()
        waitForStartPage()
        goToDays()
        open("Monday")
        compose.onNodeWithText("Rain").assertDoesNotExist()
    }

    @Test
    fun itComesBackWithTheTypedTextAfterAndroidClosesBreu() = launch {
        goToDays()
        open("Monday")
        type("Rain")
        recreate()
        waitForText("About Monday")
        compose.onNodeWithContentDescription(DiaryModule.SCREEN_FIELD).assertTextContains("Rain")
        pressBack()
        waitForText("Tuesday")
        assertTrue(dot("Page 2 of 2"))
    }

    /** What was typed belongs to one opening. */
    @Test
    fun itOpensEmptyAgain() = launch {
        goToDays()
        open("Monday")
        type("Rain")
        pressBack()
        open("Tuesday")
        compose.onNodeWithText("Rain").assertDoesNotExist()
        pressBack()
        open("Monday")
        compose.onNodeWithText("Rain").assertDoesNotExist()
    }

    /** As the last step of a screen that saves something. */
    @Test
    fun itChangesTheSettingsOfItsModuleAndClosesItself() = launch {
        goToDays()
        open("Monday")
        type("Rain")
        compose.onNodeWithText("Keep").performClick()
        waitForText("Kept: Rain")
        assertTrue(!isThere("About Monday"))
    }

    /** The page stays below the screen, and would get what the keyboard writes. */
    @Test
    fun aFieldOfThePageLosesTheKeyboard() = launch {
        goToDays()
        waitForText("Monday")
        compose.onNodeWithContentDescription(DiaryModule.PAGE_FIELD).performClick().assertIsFocused()
        open("Monday")
        pressBack()
        waitForText("Monday")
        compose.onNodeWithContentDescription(DiaryModule.PAGE_FIELD).assertIsNotFocused()
    }

    /** Also when the module comes back later. */
    @Test
    fun itClosesWhenItsModuleIsGone() = launch {
        goToDays()
        open("Monday")
        runWithMainThread { app.layoutStore.update { it.removingModule("diary_1", "key") } }
        waitUntil("The page is back") { !isThere("About Monday") && dot("Page 2 of 2") }
        runWithMainThread { app.layoutStore.update { it.undoingRemoval("key", app.modules) } }
        waitForText("Monday")
        assertTrue(!isThere("About Monday"))
    }

    private fun capture(name: String, style: ThemeStyle, themeId: String = "fresta") = launch(themeId, style) {
        goToDays()
        if (themeId == "persiana") compose.onNode(hasText("Favorite") and hasStateDescription("Closed")).performClick()
        open("Monday")
        type("Rain all day, and a long walk")
        compose.onNodeWithText("Keep").performScrollTo().assertIsDisplayed()
        val version = if (style == ThemeStyle.Dark) "dark" else "light"
        compose.captureScreen("module_screen_${name}_$version")
        if (themeId == "fresta") compose.assertHasTheFrame(darkTheme = style == ThemeStyle.Dark)
    }

    @Test
    fun screenDark() = capture("fresta", ThemeStyle.Dark)

    @Test
    fun screenLight() = capture("fresta", ThemeStyle.Light)

    @Test
    fun persianaDark() = capture("persiana", ThemeStyle.Dark, "persiana")

    @Test
    fun persianaLight() = capture("persiana", ThemeStyle.Light, "persiana")

    @Test
    @Config(fontScale = 2f)
    fun largeTextDark() = capture("large_text", ThemeStyle.Dark)

    @Test
    @Config(fontScale = 2f)
    fun largeTextLight() = capture("large_text", ThemeStyle.Light)
}
