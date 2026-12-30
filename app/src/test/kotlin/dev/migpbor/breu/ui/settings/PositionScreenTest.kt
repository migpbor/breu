package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.Theme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PositionScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val registry = ApplicationProvider.getApplicationContext<BreuApplication>().modules

    private var layout by mutableStateOf(DefaultLayout)
    private var look by mutableStateOf<Theme>(DefaultTheme)

    private fun show() = compose.setContent {
        BreuTheme(theme = look) {
            PositionScreen(
                layout = layout,
                registry = registry,
                button = ButtonSize.AsTheme,
                onChange = { layout = it(layout) },
                saveFailures = 0,
                onClose = {}
            )
        }
    }

    /** The [index]-th choice with this name, from the top. */
    private fun choose(name: String, index: Int) {
        compose.onAllNodesWithText(name)[index].performScrollTo().performClick().assertIsSelected()
        compose.waitForIdle()
    }

    private fun assertNotes(count: Int) = compose.onAllNodesWithText(LIMITED).assertCountEquals(count)

    @Test
    fun eachChoiceChangesOnlyItsOwnAnswer() {
        show()
        choose("Center", 0)
        assertEquals(DefaultLayout.with(ModuleIds.CLOCK to "center"), layout)
        choose("Right", 1)
        choose("Center", 2)
        val moved = DefaultLayout.with(
            ModuleIds.CLOCK to "center",
            ModuleIds.CURRENT_BOOK to "right",
            ModuleIds.FAVORITES to "center"
        )
        assertEquals(moved, layout)
        choose("Tight", 0)
        assertEquals(moved.copy(moduleSpace = SpaceChoice.Tight), layout)
        choose("Loose", 1)
        assertEquals(moved.copy(moduleSpace = SpaceChoice.Tight, lineSpace = SpaceChoice.Loose), layout)

        for (index in 0..2) choose("Left", index)
        for (index in 0..1) choose("Theme", index)
        val left = listOf(ModuleIds.CLOCK, ModuleIds.CURRENT_BOOK, ModuleIds.FAVORITES).map { it to "left" }
        assertEquals(DefaultLayout.with(*left.toTypedArray()), layout)
    }

    private fun Layout.with(vararg positions: Pair<String, String>) = copy(
        shared = positions.fold(shared) { settings, (id, position) ->
            settings.with(checkNotNull(registry.find(id)?.position), position)
        }
    )

    @Test
    fun aPageWithTooLittleRoomIsSaidOnlyWhenLooseDoesNotFit() {
        val roomy = Layout(pages = listOf(Page("one", modules = listOf(ModuleInstance("clock_1", "clock")))))
        layout = roomy
        show()
        choose("Loose", 0)
        choose("Loose", 1)
        assertNotes(0)
        layout = DefaultLayout.copy(moduleSpace = SpaceChoice.Loose)
        compose.waitForIdle()
        assertNotes(1)
        // As in the theme and tight always fit.
        choose("Tight", 0)
        assertNotes(0)
    }

    @Test
    fun everyChoiceIsLargeEnoughForAFinger() {
        show()
        for (theme in BuiltInThemes) {
            for (space in SpaceChoice.entries) {
                look = theme
                layout = DefaultLayout.copy(moduleSpace = space, lineSpace = space)
                compose.waitForIdle()
                val lowest = compose.onAllNodes(isSelectable())
                    .fetchSemanticsNodes()
                    .minOf { it.size.height }
                assertTrue("${theme.id} $space", lowest >= 48 * compose.density.density - 1)
            }
        }
    }

    private companion object {
        const val LIMITED = "Not every page has room for this. Those use the most that fits."
    }
}
