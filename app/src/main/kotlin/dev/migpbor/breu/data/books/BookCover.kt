package dev.migpbor.breu.data.books

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt

/** The space for a cover, in pixels. A cover keeps its shape and is never enlarged. */
internal const val COVER_WIDTH = 480
internal const val COVER_HEIGHT = 720

/** Far more than any real cover. Some formats need memory for the whole image even to make a small one. */
private const val MAX_PIXELS = 40_000_000L

/** A small copy of the [image] file. Null when Android cannot read the format, as with SVG, or it is damaged or too large. */
internal fun smallCover(image: ByteArray): Bitmap? {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(image, 0, image.size, size)
    if (size.outWidth <= 0 || size.outHeight <= 0) return null
    if (size.outWidth.toLong() * size.outHeight > MAX_PIXELS) return null

    val shrink = maxOf(size.outWidth / COVER_WIDTH.toFloat(), size.outHeight / COVER_HEIGHT.toFloat(), 1f)
    val options = BitmapFactory.Options().apply { inSampleSize = shrink.toInt().takeHighestOneBit() }
    val decoded = BitmapFactory.decodeByteArray(image, 0, image.size, options) ?: return null

    val width = (size.outWidth / shrink).roundToInt().coerceAtLeast(1)
    val height = (size.outHeight / shrink).roundToInt().coerceAtLeast(1)
    val cover = createBitmap(width, height)
    Canvas(cover).apply {
        // The cache saves a JPEG, which has no transparency.
        drawColor(Color.WHITE)
        drawBitmap(decoded, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return cover
}
