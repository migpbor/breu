package dev.migpbor.breu

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.junit.Assert.assertEquals

/**
 * The screen has the frame of Fresta, as every one of settings, of edit mode and of a setup must: its line from the top
 * to the bottom, and its first title at the margin of a page.
 */
fun ComposeTestRule.assertHasTheFrame(darkTheme: Boolean) {
    val dp = density.density
    val image = screenImage()
    val line = (0 until image.height).map { image.getPixel((33 * dp).toInt(), it) }.distinct()
    val gray = if (darkTheme) 0xFF666666 else 0xFF888888
    assertEquals("The line of the page is whole", listOf(gray.toInt()), line)
    image.recycle()
    val title = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().first()
    assertEquals("The title is at the margin", 60f, title.positionInRoot.x / dp, 0.5f)
}
