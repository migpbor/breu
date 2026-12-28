package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ColorPolicyTest {
    private val orange = Color(0xFFFF8800)

    @Test
    fun onlyNewsImagesAndWidgetsAreGrayscaleByDefault() {
        val policy = ColorPolicy()
        val grayscale = ColorContent.entries.filterNot(policy::allowsColor)
        assertEquals(listOf(ColorContent.NewsImage, ColorContent.Widget), grayscale)
    }

    @Test
    fun everyContentCanBeGrayscale() = ColorContent.entries.forEach { content ->
        val policy = ColorPolicy(inColor = emptySet())
        assertFalse(policy.allowsColor(content))
        assertNotNull(policy.imageFilter(content))
        val gray = policy.flatColor(content, orange)
        assertEquals(gray.red, gray.green)
        assertEquals(gray.green, gray.blue)
    }

    @Test
    fun onlyTheAllowedContentKeepsItsColor() {
        val policy = ColorPolicy(setOf(ColorContent.BookCover))
        assertNull(policy.imageFilter(ColorContent.BookCover))
        assertEquals(orange, policy.flatColor(ColorContent.BookCover, orange))
        (ColorContent.entries - ColorContent.BookCover).forEach { assertNotNull(policy.imageFilter(it)) }
    }

    @Test
    fun grayKeepsWhiteBlackAndTransparency() {
        val policy = ColorPolicy(inColor = emptySet())
        assertEquals(Color.White, policy.flatColor(ColorContent.AppMarker, Color.White))
        assertEquals(Color.Black, policy.flatColor(ColorContent.AppMarker, Color.Black))
        assertEquals(0.5f, policy.flatColor(ColorContent.AppMarker, orange.copy(alpha = 0.5f)).alpha, 0.01f)
    }
}
