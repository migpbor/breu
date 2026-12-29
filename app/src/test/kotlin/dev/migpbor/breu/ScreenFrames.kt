package dev.migpbor.breu

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * The screen has the frame of Fresta, as every one of settings, of edit mode and of a setup must: its line from the top
 * to the bottom, and its first title at the margin of a page.
 *
 * @param marksOne whether the line is brighter beside one entry of the list, and only there.
 */
fun ComposeTestRule.assertHasTheFrame(darkTheme: Boolean, marksOne: Boolean = false) {
    val dp = density.density
    val image = screenImage()
    val line = (0 until image.height).map { image.getPixel((33 * dp).toInt(), it) }
    val gray = (if (darkTheme) 0xFF666666 else 0xFF888888).toInt()
    if (marksOne) {
        val marked = line.indices.filter { line[it] != gray }
        assertTrue("Nothing is marked", marked.isNotEmpty())
        assertEquals("One part is marked, without gaps", marked.size, marked.last() - marked.first() + 1)
        assertTrue("Only one entry is marked", marked.size < image.height / 4)
    } else {
        assertEquals("The line of the page is whole", listOf(gray), line.distinct())
    }
    image.recycle()
    val title = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().first()
    assertEquals("The title is at the margin", 60f, title.positionInRoot.x / dp, 0.5f)
}
