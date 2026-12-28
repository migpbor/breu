package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Color

/**
 * The bright parts of the line of Fresta in an image of the dark version, from top to bottom, in pixels.
 *
 * @param x the middle of the line.
 * @param density how many pixels a dp has.
 */
internal fun Bitmap.brightParts(density: Int, x: Int = 33 * density): List<IntRange> {
    // Only the bright parts are this wide.
    val bright = (0 until height).filter { getPixel(x - 2 * density, it) == Color.WHITE }
    return bright.fold(emptyList()) { parts, y ->
        val last = parts.lastOrNull()
        if (last?.last == y - 1) parts.dropLast(1).plusElement(last.first..y) else parts.plusElement(y..y)
    }
}
