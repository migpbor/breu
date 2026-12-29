package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import java.util.WeakHashMap
import kotlin.math.cbrt
import kotlin.math.roundToInt

/** The picture as it is, or an outline in the place of one that is missing. */
internal object PlainCover : CoverVariant {
    override val id = "plain"

    @Composable
    override fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier) =
        if (cover == null) Box(modifier.coverOutline()) else BreuCoverPicture(cover, colorPolicy, modifier)
}

internal object DotsCover : CoverVariant by HalftoneCover(Halftones())

/** Dots in the colors of the picture. In the place of a cover that is missing there are only small gray ones. */
internal class HalftoneCover(private val halftones: Halftones) : CoverVariant {
    override val id = "dots"
    override val redraws = true

    @Composable
    override fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier) {
        val background = MaterialTheme.colorScheme.background
        val faint = MaterialTheme.colorScheme.outlineVariant
        if (cover == null) {
            Spacer(
                modifier.drawWithCache {
                    val pitch = EmptyPitch.toPx()
                    val dots = List((size.height / pitch).toInt()) { row ->
                        List((size.width / pitch).toInt()) { Offset((it + 0.5f) * pitch, (row + 0.5f) * pitch) }
                    }.flatten()
                    onDrawBehind { drawDots(dots, faint, EmptyDot.toPx()) }
                }
            )
            return
        }
        val inColor = colorPolicy.allowsColor(ColorContent.BookCover)
        Spacer(
            modifier.aspectRatio(cover.width / cover.height.toFloat()).drawWithCache {
                val pitch = Pitch.toPx().roundToInt().coerceAtLeast(2)
                val look = HalftoneLook(
                    columns = (size.width / pitch).toInt(),
                    rows = (size.height / pitch).toInt(),
                    pitch = pitch,
                    background = background,
                    inColor = inColor
                )
                val image = if (look.columns > 0 && look.rows > 0) halftones.of(cover, look) else null
                onDrawBehind { image?.let(::drawImage) }
            }
        )
    }

    private companion object {
        /** From one dot to the next, as in docs/design/reticula. */
        val Pitch = 4.dp
        val EmptyPitch = 8.dp
        val EmptyDot = 2.dp
    }
}

/** All that a halftone of one cover depends on. [pitch] is in pixels. */
internal data class HalftoneLook(
    val columns: Int,
    val rows: Int,
    val pitch: Int,
    val background: Color,
    val inColor: Boolean
)

/**
 * The halftones that were already drawn, so that each cover is drawn once in each size and in its colors. They are kept
 * for as long as the cache of the books, or whoever else shows it, keeps the cover itself. Only for the main thread.
 */
internal class Halftones(private val draw: (Bitmap, HalftoneLook) -> Bitmap = ::halftoneOf) {
    private val drawn = WeakHashMap<Bitmap, MutableMap<HalftoneLook, ImageBitmap>>()

    fun of(cover: Bitmap, look: HalftoneLook): ImageBitmap {
        val looks = drawn.getOrPut(cover) { Looks() }
        return looks[look] ?: draw(cover, look).asImageBitmap().also { looks[look] = it }
    }

    /** The ones used last. While the user changes the size of a module, each step has another one. */
    private class Looks : LinkedHashMap<HalftoneLook, ImageBitmap>(MOST_LOOKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<HalftoneLook, ImageBitmap>) = size > MOST_LOOKS
    }

    private companion object {
        /** Two sizes, in color and in gray. */
        const val MOST_LOOKS = 4
    }
}

/**
 * One dot for each part of the [cover], in its mean color. The further its lightness is from the background, the larger it is, so
 * on a dark page a light part has large dots and on paper a dark one has. A color that would not be seen on the page
 * gets lighter or darker, as the one of an app marker does. The rest is transparent.
 */
internal fun halftoneOf(cover: Bitmap, look: HalftoneLook): Bitmap {
    val (columns, rows, pitch, background) = look
    val image = createBitmap(columns * pitch, rows * pitch)
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val isDark = background.luminance() < 0.5f
    val policy = if (look.inColor) ColorPolicy() else ColorPolicy(inColor = emptySet())
    // Many parts of a cover have the same color.
    val seen = HashMap<Int, Int>()
    val pixels = IntArray(cover.width * cover.height)
    cover.getPixels(pixels, 0, cover.width, 0, 0, cover.width, cover.height)
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val mean = pixels.meanColor(
                cover.width,
                columns = partOf(column, columns, cover.width),
                rows = partOf(row, rows, cover.height)
            )
            val lightness = mean.lightness()
            val size = SMALLEST + (1 - SMALLEST) * if (isDark) lightness else 1 - lightness
            paint.color = seen.getOrPut(mean.toArgb()) {
                policy.flatColor(ColorContent.BookCover, mean).seenOn(background).toArgb()
            }
            canvas.drawCircle((column + 0.5f) * pitch, (row + 0.5f) * pitch, size * pitch / 2, paint)
        }
    }
    return image
}

/** The pixels that one of [count] equal parts of [length] has, always at least one. */
private fun partOf(index: Int, count: Int, length: Int): IntRange {
    val start = index * length / count
    return start until maxOf((index + 1) * length / count, start + 1)
}

private fun IntArray.meanColor(width: Int, columns: IntRange, rows: IntRange): Color {
    var red = 0
    var green = 0
    var blue = 0
    for (y in rows) {
        for (x in columns) {
            val pixel = this[y * width + x]
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
        }
    }
    val count = columns.count() * rows.count()
    return Color(red / count, green / count, blue / count)
}

/** As the eye sees it, from 0 to 1: the L* of CIELAB. */
private fun Color.lightness(): Float {
    val light = luminance()
    return if (light > 0.008856f) 1.16f * cbrt(light) - 0.16f else 9.033f * light
}

/** The width of the dot of the part that is most like the page, compared with the largest one, which touches the next. */
private const val SMALLEST = 0.38f
