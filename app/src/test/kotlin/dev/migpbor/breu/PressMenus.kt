package dev.migpbor.breu

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals

private fun hasPaneTitle(title: String) = SemanticsMatcher("has the title $title") {
    it.config.getOrNull(SemanticsProperties.PaneTitle) == title
}

private val isMenu = hasPaneTitle("Menu")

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

/** Where each line of the open menu is in its window, as far as it can be seen, with the place of the window added. */
fun ComposeTestRule.menuPlaces(): List<Rect> {
    waitForIdle()
    return onAllNodes(isInMenu and hasClickAction()).fetchSemanticsNodes().map { line ->
        val window = IntArray(2).also((line.root as ViewRootForTest).view::getLocationOnScreen)
        assertEquals("A line is cut", line.size.height.toFloat(), line.boundsInRoot.height, 1f)
        line.boundsInRoot.translate(window[0].toFloat(), window[1].toFloat())
    }
}

fun ComposeTestRule.chooseInMenu(item: String) {
    onNode(isInMenu and hasText(item)).performClick()
    waitForIdle()
}

/** Also in the list of folders that takes the place of the menu, which has the name of what was chosen. */
fun ComposeTestRule.chooseFolderInMenu(folder: String) {
    chooseInMenu("Add to folder")
    onNode(hasAnyAncestor(hasPaneTitle("Add to folder")) and hasText(folder)).performClick()
    waitForIdle()
}

/** The groups of the open menu, as screen readers find them. */
fun ComposeTestRule.menuGroups(): List<String> {
    waitForIdle()
    return onAllNodes(isInMenu and isHeading()).fetchSemanticsNodes().map { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.single()?.text
            ?: node.config[SemanticsProperties.ContentDescription].single()
    }
}

/** What the folders and "New folder" are listed as, once "Add to folder" is chosen. The last group stays below them. */
fun ComposeTestRule.foldersInMenu(): List<String> {
    waitForIdle()
    return onAllNodes(hasAnyAncestor(hasPaneTitle("Add to folder")) and hasClickAction()).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].single().text }
        .also { assertEquals(listOf("Edit page", "Settings"), it.takeLast(2)) }
        .dropLast(2)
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
