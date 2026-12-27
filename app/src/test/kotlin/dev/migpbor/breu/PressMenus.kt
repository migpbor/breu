package dev.migpbor.breu

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick

private val isMenu = SemanticsMatcher("is the menu of a long press") {
    it.config.getOrNull(SemanticsProperties.PaneTitle) == "Menu"
}

private val isInMenu = hasAnyAncestor(isMenu)

fun ComposeTestRule.isMenuOpen(): Boolean {
    waitForIdle()
    return onAllNodes(isMenu).fetchSemanticsNodes().isNotEmpty()
}

/** What the open menu offers, from top to bottom. Empty when none is open. */
fun ComposeTestRule.menuItems(): List<String> {
    waitForIdle()
    return onAllNodes(isInMenu and hasClickAction()).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].single().text }
}

fun ComposeTestRule.chooseInMenu(item: String) {
    onNode(isInMenu and hasText(item)).performClick()
    waitForIdle()
}

/** The menu has a window of its own, which gets the keys and the taps outside it. */
private fun ComposeTestRule.inMenuWindow(action: (View) -> Unit) {
    val window = (onNode(isMenu).fetchSemanticsNode().root as ViewRootForTest).view.rootView
    runOnUiThread { action(window) }
    waitForIdle()
}

fun ComposeTestRule.pressBackOnMenu() = inMenuWindow { window ->
    for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
        window.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_BACK))
    }
}

fun ComposeTestRule.tapOutsideMenu() = inMenuWindow { window ->
    val now = SystemClock.uptimeMillis()
    window.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, -20f, 0))
}
