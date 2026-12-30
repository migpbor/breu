package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h1200dp-xhdpi")
class AppearanceScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private fun styled(style: AppStyle) = ModuleSettings().with(AppStyle.setting, style.id)

    /** Three current books, two of them on one page, and two favorites, one of them already in gray. */
    private val several = Layout(
        pages = listOf(
            Page(
                "one",
                name = "Morning",
                modules = listOf(
                    ModuleInstance("book_1", "current_book"),
                    ModuleInstance("favorites_1", "favorites", styled(AppStyle.Dots)),
                    ModuleInstance("book_2", "current_book")
                )
            ),
            Page(
                "two",
                name = "Night",
                modules = listOf(
                    ModuleInstance("book_3", "current_book"),
                    ModuleInstance("favorites_2", "favorites", styled(AppStyle.GrayDots)),
                    ModuleInstance("app_list_1", "app_list", styled(AppStyle.TextOnly))
                )
            )
        )
    )

    private var layout by mutableStateOf(several)
    private var saveFailures by mutableIntStateOf(0)
    private var canSave = true
    private val restoration = StateRestorationTester(compose)

    private fun show() = restoration.setContent {
        BreuTheme {
            AppearanceScreen(
                layout = layout,
                registry = registry,
                motion = Motion.Subtle,
                motionRemoved = false,
                onMotionChange = {},
                onOpenThemes = {},
                onOpenPosition = {},
                onChange = { change, onFailed ->
                    if (canSave) {
                        layout = change(layout)
                    } else {
                        saveFailures++
                        onFailed()
                    }
                },
                saveFailures = saveFailures,
                onClose = {}
            )
        }
    }

    private fun inColor() = compose.runOnIdle {
        layout.colors(registry).filter { it.color.isOn }.map { it.placed.instance.id }
    }

    private fun toggle(name: String, place: String) =
        compose.onNode(isToggleable() and hasTexts(name, place)).performScrollTo()

    private fun hasTexts(vararg texts: String): SemanticsMatcher = texts.map { hasText(it) }.reduce { a, b -> a and b }

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun eachModuleOfAKindHasItsOwnCheckbox() {
        show()
        toggle(COVER, "Morning, number 1").assertIsOn()
        toggle(COVER, "Morning, number 2").assertIsOn()
        toggle(MARKERS, "Night").assertIsOff()
        toggle(COVER, "Night").assertIsOn().performClick()
        toggle(COVER, "Night").assertIsOff()
        assertEquals(listOf("book_1", "favorites_1", "book_2"), inColor())

        // A module alone in its kind needs no page to be told apart.
        compose.runOnIdle {
            layout = Layout(pages = listOf(Page("one", modules = listOf(several.pages[1].modules[0]))))
        }
        compose.onNode(isToggleable() and hasText(COVER)).assertIsDisplayed()
        compose.onNodeWithText("Page 1").assertDoesNotExist()
    }

    @Test
    fun makingEverythingGrayAndUndoingItKeepsEachChoice() {
        show()
        compose.onNodeWithText(UNDO).assertDoesNotExist()
        click(GRAY)
        assertEquals(emptyList<String>(), inColor())
        compose.onNodeWithText(GRAY).assertIsNotEnabled()

        // Also after Android builds the screen again.
        restoration.emulateSavedInstanceStateRestore()
        click(UNDO)
        // The favorites of the second page were already gray.
        assertEquals(several.colorsOn(), inColor())
        assertEquals(
            several.instances.map { it.id to AppStyle.of(it.settings) },
            compose.runOnIdle { layout.instances.map { it.id to AppStyle.of(it.settings) } }
        )
        compose.onNodeWithText(UNDO).assertDoesNotExist()
    }

    private fun Layout.colorsOn() = colors(registry).filter { it.color.isOn }.map { it.placed.instance.id }

    @Test
    fun undoLeavesAloneWhatWasTurnedOnSince() {
        show()
        click(GRAY)
        toggle(MARKERS, "Night").performClick()
        click(UNDO)
        assertEquals(several.colorsOn() + "favorites_2", inColor())
    }

    @Test
    fun grayThatCouldNotBeSavedOffersNoUndo() {
        canSave = false
        show()
        click(GRAY)
        assertEquals(several.colorsOn(), inColor())
        compose.onNodeWithText("The change could not be saved. Try again.").assertIsDisplayed()
        compose.onNodeWithText(UNDO).assertDoesNotExist()
        canSave = true
        click(GRAY)
        canSave = false
        click(UNDO)
        // It can be tried again.
        assertEquals(emptyList<String>(), inColor())
        canSave = true
        click(UNDO)
        assertEquals(several.colorsOn(), inColor())
    }

    @Test
    fun withoutColorsThereIsNothingToMakeGray() {
        layout = Layout(pages = listOf(Page("one", modules = listOf(ModuleInstance("clock_1", "clock")))))
        show()
        compose.onNodeWithText("Theme").assertIsDisplayed()
        compose.onNodeWithText("Show in color").assertDoesNotExist()
        compose.onNodeWithText(GRAY).assertDoesNotExist()
    }

    private companion object {
        const val COVER = "Cover of the current book"
        const val MARKERS = "Markers of the favorites"
        const val GRAY = "Make everything gray"
        const val UNDO = "Undo"
    }
}
