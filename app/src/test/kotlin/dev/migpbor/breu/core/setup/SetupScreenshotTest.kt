package dev.migpbor.breu.core.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.assertHasTheFrame
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.data.SystemScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SetupScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val slot = SlotModule()
    private val registry = ModuleRegistry(listOf(slot, SharedModule()))
    private var editing by mutableStateOf(false)
    private var saveFailures by mutableIntStateOf(0)

    private fun show(theme: String) = compose.setContent {
        val scope = rememberCoroutineScope()
        val setup = remember {
            SetupState(registry, scope, openScreen = { _: SystemScreen -> false }, change = { _, _ -> })
        }
        BreuTheme(darkTheme = theme == "dark") {
            val placed = setup.moduleIn(EarlierDefaultLayout)
            when {
                placed != null -> SetupScreen(placed, setup, saveFailures)

                editing -> EditScreen(
                    layout = EarlierDefaultLayout,
                    registry = registry,
                    pageId = null,
                    saveFailures = 0,
                    layoutWasReset = false,
                    onDismissReset = {},
                    onChange = { _, _ -> },
                    onRemoveModule = { _, _ -> },
                    onDeletePage = {},
                    onRequestPermissions = {},
                    onSetUp = setup::start,
                    onOpenSettings = {},
                    onClose = {}
                )

                else -> NavigationHost(
                    layout = EarlierDefaultLayout,
                    registry = registry,
                    pageId = null,
                    onPageChange = {},
                    onEdit = {},
                    onSetUp = setup::start,
                    onSearch = {}
                )
            }
        }
    }

    /** The page with the line, and the setup that a tap on it starts. */
    private fun captureLineAndSetup(theme: String) {
        show(theme)
        compose.onNodeWithText(SlotModule.LINE)
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        compose.captureScreen("setup_line_$theme")
        compose.onNodeWithText(SlotModule.LINE).performClick()
        compose.onNodeWithText("Pick").assertIsDisplayed()
        compose.captureScreen("setup_step_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
        compose.runOnIdle { saveFailures = 1 }
        compose.captureScreen("setup_not_saved_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
    }

    @Test
    fun lineAndSetupDark() = captureLineAndSetup("dark")

    @Test
    fun lineAndSetupLight() = captureLineAndSetup("light")

    private fun captureSettings(theme: String) {
        editing = true
        show(theme)
        compose.onNodeWithText("Pinned").performClick()
        compose.captureScreen("setup_in_settings_$theme")
        compose.assertHasTheFrame(darkTheme = theme == "dark")
    }

    @Test
    fun settingsDark() = captureSettings("dark")

    @Test
    fun settingsLight() = captureSettings("light")

    /** A screen that the phone does not have counts as one the user left. */
    @Test
    fun screenThatCannotBeOpenedCancels() {
        show("dark")
        compose.onNodeWithText(SlotModule.LINE).performClick()
        compose.onNodeWithText("Pick").performClick()
        compose.onNodeWithText(SlotModule.LINE).assertIsDisplayed()
    }
}
