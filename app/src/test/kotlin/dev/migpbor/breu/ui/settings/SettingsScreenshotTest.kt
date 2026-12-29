package dev.migpbor.breu.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SettingsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dark() = capture(darkTheme = true, name = "settings_dark")

    @Test
    fun light() = capture(darkTheme = false, name = "settings_light")

    @Test
    fun problemsDark() = capture(darkTheme = true, problems = true, name = "settings_problems_dark")

    @Test
    fun problemsLight() = capture(darkTheme = false, problems = true, name = "settings_problems_light")

    @Test
    fun resetDark() = capture(darkTheme = true, layoutWasReset = true, name = "settings_layout_reset_dark")

    @Test
    fun resetLight() = capture(darkTheme = false, layoutWasReset = true, name = "settings_layout_reset_light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextDark() = capture(darkTheme = true, problems = true, name = "settings_large_text_pt_dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun largeTextLight() = capture(darkTheme = false, problems = true, name = "settings_large_text_pt_light")

    private var restores = 0
    private var undos = 0

    private fun captureLayout(theme: String, name: String = theme) {
        val portuguese = "pt" in name
        val restore = if (portuguese) "Restaurar layout padrão" else "Restore default layout"
        val undo = if (portuguese) "Trazer de volta o layout anterior" else "Bring back previous layout"
        val cancel = if (portuguese) "Cancelar" else "Cancel"
        show(darkTheme = theme == "dark", canUndo = true)
        compose.onNodeWithText(undo).performScrollTo()
        compose.captureScreen("settings_layout_$name")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
        for ((button, question) in listOf(restore to "restore", undo to "undo_restore")) {
            compose.onNodeWithText(button).performScrollTo().performClick()
            compose.captureScreen("settings_${question}_$name")
            compose.assertHasTheFrame(darkTheme = theme == "dark")
            compose.onNodeWithText(cancel).performScrollTo().performClick()
        }
        assertEquals("Cancel changes nothing", 0, restores + undos)
    }

    @Test
    fun layoutDark() = captureLayout("dark")

    @Test
    fun layoutLight() = captureLayout("light")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun layoutInLargeTextDark() = captureLayout("dark", "large_text_pt_dark")

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun layoutInLargeTextLight() = captureLayout("light", "large_text_pt_light")

    /** [problems]: the last change was not saved, Breu is not the Home app, Android has animations off and no app can search the web. */
    private fun capture(darkTheme: Boolean, name: String, problems: Boolean = false, layoutWasReset: Boolean = false) {
        show(darkTheme, problems, layoutWasReset)
        compose.captureScreen(name)
        compose.assertHasTheFrame(darkTheme)
    }

    private fun show(
        darkTheme: Boolean,
        problems: Boolean = false,
        layoutWasReset: Boolean = false,
        canUndo: Boolean = false
    ) {
        compose.setContent {
            BreuTheme(darkTheme = darkTheme) {
                SettingsScreen(
                    navigation = NavigationStyle.Pages,
                    onNavigationChange = {},
                    themeId = "fresta",
                    style = if (darkTheme) ThemeStyle.Dark else ThemeStyle.Light,
                    onOpenThemes = {},
                    motion = Motion.Subtle,
                    motionRemoved = problems,
                    onMotionChange = {},
                    index = IndexEdge.Right,
                    onIndexChange = {},
                    saveFailures = if (problems) 1 else 0,
                    layoutWasReset = layoutWasReset,
                    onDismissReset = {},
                    isHomeApp = !problems,
                    onSetAsHomeApp = {},
                    suggestsApps = !problems,
                    onSuggestAppsChange = {},
                    searchesWeb = problems,
                    canSearchWeb = !problems,
                    onSearchWebChange = {},
                    onOpenSearch = {},
                    onOpenButtonSettings = {},
                    isDefaultLayout = false,
                    onRestoreLayout = { restores++ },
                    canUndoRestore = canUndo,
                    onUndoRestore = { undos++ }
                )
            }
        }
    }
}
