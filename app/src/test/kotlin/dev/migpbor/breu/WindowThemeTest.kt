package dev.migpbor.breu

import android.app.Activity
import android.app.Application
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.fitted
import dev.migpbor.breu.ui.theme.DefaultTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class WindowThemeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val file = File(application.filesDir, "layout.json")

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForFirstPage() = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithContentDescription("Page 2 of 3").fetchSemanticsNodes().isNotEmpty()
    }

    /** Opens them from the Everyday page, which is still without favorites. */
    private fun openThemes() {
        waitForFirstPage()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Breu settings").performClick()
        compose.onNodeWithText("Appearance").performClick()
        compose.onNodeWithText("Theme").performClick()
    }

    /** The option shows as selected only after the layout is saved. */
    private fun choose(option: String) {
        compose.onNodeWithText(option).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(option) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertWindowIs(theme: ThemeStyle, activity: Activity) {
        val light = theme == ThemeStyle.Light
        assertEquals((if (light) DefaultTheme.paper else DefaultTheme.dark).background.toArgb(), activity.background())
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertEquals("Dark status bar icons", light, bars.isAppearanceLightStatusBars)
        assertEquals("Dark navigation bar icons", light, bars.isAppearanceLightNavigationBars)
    }

    @Test
    fun theChoiceIsSavedAndTheWindowFollowsIt() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openThemes()
            compose.onNodeWithText("Dark").assertIsSelected()
            scenario.onActivity { assertWindowIs(ThemeStyle.Dark, it) }

            choose("Paper")
            scenario.onActivity { assertWindowIs(ThemeStyle.Light, it) }
            assertEquals(
                DefaultLayout.fitted(application.modules).copy(theme = ThemeStyle.Light),
                Layout.fromJson(file.readText())
            )

            scenario.recreate()
            waitForText("Theme")
            scenario.onActivity { assertWindowIs(ThemeStyle.Light, it) }

            choose("Dark")
            scenario.onActivity { assertWindowIs(ThemeStyle.Dark, it) }
            assertEquals(DefaultLayout.fitted(application.modules), Layout.fromJson(file.readText()))
        }
    }

    @Test
    fun everyThemeIsSavedInBothVersionsAndChangesNothingElse() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openThemes()
            val before = DefaultLayout.fitted(application.modules)
            for ((name, id) in listOf("Reticula" to "reticula", "Persiana" to "persiana", "Fresta" to "fresta")) {
                for ((version, style) in listOf("Paper" to ThemeStyle.Light, "Dark" to ThemeStyle.Dark)) {
                    choose(name)
                    choose(version)
                    scenario.onActivity { assertWindowIs(style, it) }
                    assertEquals(before.copy(themeId = id, theme = style), Layout.fromJson(file.readText()))
                }
            }
            choose("Persiana")
            scenario.recreate()
            waitForText("Persiana")
            compose.onNodeWithText("Persiana").assertIsSelected()

            // Back goes to Appearance, which says what was chosen.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForText("Persiana, dark")
        }
    }

    /** The manifest theme is black, so a frame drawn before the layout is read would be a black flash. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun noFrameIsDrawnBeforeTheSavedThemeIsKnown() {
        file.writeText(DefaultLayout.copy(theme = ThemeStyle.Light).toJson())
        val drawn = mutableListOf<Int>()
        application.registerActivityLifecycleCallbacks(
            object : NoCallbacks() {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                    activity.window.decorView.viewTreeObserver.addOnDrawListener { drawn += activity.background() }
                }
            }
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForFirstPage()
            compose.waitForIdle()
        }
        assertTrue("Nothing was drawn, so this test proves nothing", drawn.isNotEmpty())
        assertEquals(setOf(DefaultTheme.paper.background.toArgb()), drawn.toSet())
    }

    private fun Activity.background() = (window.decorView.background as ColorDrawable).color

    private abstract class NoCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
