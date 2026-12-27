package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.R
import dev.migpbor.breu.captureScreen
import dev.migpbor.breu.chooseInMenu
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.isMenuOpen
import dev.migpbor.breu.menuItems
import dev.migpbor.breu.pressBackOnMenu
import dev.migpbor.breu.tapOutsideMenu
import dev.migpbor.breu.ui.theme.BreuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class PressMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private var settings = 0
    private var taps = 0
    private var longPresses = 0
    private var row by mutableStateOf(true)

    /** The menu of a module, over a page with a row that goes away with its long press, as an unpinned app does. */
    private fun show(darkTheme: Boolean = true) = compose.setContent {
        BreuTheme(darkTheme = darkTheme) {
            Surface(Modifier.fillMaxSize()) {
                PressMenuHost(onOpenSettings = { settings++ }) { menus ->
                    val menu = menus.menu {
                        listOf(MenuItem(R.string.edit_page) {}, MenuItem(R.string.settings_of_module) {})
                    }
                    Column(Modifier.fillMaxSize().opensMenu { menu }) {
                        val rowMenu = LocalPressMenu.current
                        if (row) {
                            Text(
                                text = "Row",
                                modifier = Modifier.combinedClickable(
                                    onLongClick = {
                                        longPresses++
                                        row = false
                                        rowMenu.open()
                                    },
                                    onClick = { taps++ }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun captureCorners(name: String, darkTheme: Boolean) {
        row = false
        show(darkTheme)
        for ((corner, place) in corners) {
            compose.onRoot().performTouchInput {
                longClick(Offset(place.x * (width - 1), place.y * (height - 1)))
            }
            assertEquals(3, compose.menuItems().size)
            compose.captureScreen("press_menu_${corner}${name}_${if (darkTheme) "dark" else "light"}")
            compose.pressBackOnMenu()
        }
    }

    @Test
    fun cornersDark() = captureCorners("", darkTheme = true)

    @Test
    fun cornersLight() = captureCorners("", darkTheme = false)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun cornersWithLargeTextDark() = captureCorners("_large_text_pt", darkTheme = true)

    @Test
    @Config(qualifiers = "+pt", fontScale = 2f)
    fun cornersWithLargeTextLight() = captureCorners("_large_text_pt", darkTheme = false)

    @Test
    fun theMenuIsNearTheFingerAndAlwaysInside() {
        val area = IntRect(20, 40, 700, 1500)
        val menu = IntSize(400, 300)
        fun place(x: Int, y: Int, size: IntSize = menu) =
            NearFinger(IntOffset(x, y), area, gap = 50).calculatePosition(area, IntSize(720, 1560), Ltr, size)
        assertEquals("Above", IntOffset(160, 450), place(360, 800))
        assertEquals("Below", IntOffset(160, 150), place(360, 100))
        assertEquals(IntOffset(20, 50), place(0, 0))
        assertEquals(IntOffset(300, 1200), place(719, 1560))
        assertEquals("No room above or below", IntOffset(20, 40), place(360, 700, IntSize(680, 1460)))
    }

    @Test
    fun aTapOutsideAndBackCloseItAndAChoiceDoesToo() {
        show()
        for (close in listOf(compose::pressBackOnMenu, compose::tapOutsideMenu)) {
            compose.onRoot().performTouchInput { longClick() }
            assertTrue(compose.isMenuOpen())
            close()
            assertFalse(compose.isMenuOpen())
            assertEquals(0, settings)
        }
        compose.onRoot().performTouchInput { longClick() }
        compose.chooseInMenu("Breu settings")
        assertEquals(1, settings)
        assertFalse(compose.isMenuOpen())
    }

    @Test
    fun theRowKeepsItsLongPressAndIsNotTapped() {
        show()
        compose.onNodeWithText("Row").performTouchInput { longClick() }
        assertEquals(listOf("Breu settings"), compose.menuItems())
        assertEquals(1 to 0, longPresses to taps)
    }

    @Test
    fun screenReadersOpenTheSameMenu() {
        show()
        val action = compose.onNode(
            SemanticsMatcher("opens the menu") {
                it.config.getOrElseNullable(SemanticsActions.OnLongClick) { null }?.label == "Open menu"
            }
        ).fetchSemanticsNode().config[SemanticsActions.OnLongClick]
        compose.runOnIdle { action.action?.invoke() }
        assertEquals(listOf("Edit page", "Settings of this module", "Breu settings"), compose.menuItems())
    }

    private companion object {
        val Ltr = LayoutDirection.Ltr
        val corners = mapOf(
            "top_left" to Offset(0f, 0f),
            "top_right" to Offset(1f, 0f),
            "bottom_left" to Offset(0f, 1f),
            "bottom_right" to Offset(1f, 1f)
        )
    }
}
