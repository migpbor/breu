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
import dev.migpbor.breu.ui.theme.DarkColors
import dev.migpbor.breu.ui.theme.LightColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class WindowThemeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val file = File(application.filesDir, "layout.json")

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForFirstPage() = compose.waitUntil(timeoutMillis = 5_000) {
        compose.onAllNodesWithContentDescription("Page 1 of 3").fetchSemanticsNodes().isNotEmpty()
    }

    /** Opens them from the Day page, which is still empty. */
    private fun openSettings() {
        waitForFirstPage()
        repeat(2) { compose.onRoot().performTouchInput { swipeLeft() } }
        compose.onNodeWithText(EMPTY_PAGE, substring = true).performTouchInput { longClick() }
        compose.chooseInMenu("Edit page")
        compose.onNodeWithText("Breu settings").performClick()
    }

    /** The option shows as selected only after the layout is saved. */
    private fun choose(option: String) {
        compose.onNodeWithText(option).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(option) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertWindowIs(theme: ThemeStyle, activity: Activity) {
        val light = theme == ThemeStyle.Light
        assertEquals((if (light) LightColors else DarkColors).background.toArgb(), activity.background())
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertEquals("Dark status bar icons", light, bars.isAppearanceLightStatusBars)
        assertEquals("Dark navigation bar icons", light, bars.isAppearanceLightNavigationBars)
    }

    @Test
    fun theChoiceIsSavedAndTheWindowFollowsIt() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openSettings()
            compose.onNodeWithText("Dark").assertIsSelected()
            scenario.onActivity { assertWindowIs(ThemeStyle.Dark, it) }

            choose("Light")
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
        assertEquals(setOf(LightColors.background.toArgb()), drawn.toSet())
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

    private companion object {
        const val EMPTY_PAGE = "Nothing here yet"
    }
}
