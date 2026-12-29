package dev.migpbor.breu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput

/** The editor of [page], which screen readers tell apart from the other screens with the same title. */
fun isEditorOf(page: String): SemanticsMatcher = hasContentDescription("Edit: $page")

fun ComposeTestRule.isEditorOpen(page: String): Boolean =
    onAllNodes(isEditorOf(page)).fetchSemanticsNodes().isNotEmpty()

/** Holds the row of a module in the editor and moves it by [rows] times its height, in small steps as a finger does. */
fun ComposeTestRule.dragInEditor(name: String, rows: Float, drop: Boolean = true) =
    onNodeWithTag("drag $name").performTouchInput {
        down(center)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        repeat(20) { moveBy(Offset(0f, rows * height / 20)) }
        if (drop) up()
    }
