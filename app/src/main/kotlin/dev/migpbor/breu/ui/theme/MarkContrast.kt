package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/** How finely the lightness is searched. More steps than a color channel has. */
private const val LIGHTNESS_STEPS = 1024

/**
 * This color when it reaches [least] on [background], or else the closest one that does, with the same hue and
 * saturation. A gray stays gray. For an opaque color; it computes, so remember the result.
 */
internal fun Color.seenOn(background: Color, least: Float = MARK_CONTRAST): Color {
    if (contrast(this, background) >= least) return this
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }
    fun withLightness(lightness: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1], lightness)))
    // Away from the background there is always enough: white on a dark one and black on a light one.
    val end = if (contrast(Color.White, background) >= contrast(Color.Black, background)) 1f else 0f
    fun step(step: Int) = withLightness(hsl[2] + (end - hsl[2]) * step / LIGHTNESS_STEPS)
    fun isSeen(color: Color) =
        contrast(color, background) >= least && (color.luminance() > background.luminance()) == (end == 1f)
    var tooClose = 0
    var seen = LIGHTNESS_STEPS
    while (seen - tooClose > 1) {
        val middle = (tooClose + seen) / 2
        if (isSeen(step(middle))) seen = middle else tooClose = middle
    }
    return step(seen)
}
