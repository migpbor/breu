package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap

/** The color in the middle of every shape that is apart from the others on [background], in any order. */
internal fun Bitmap.shapes(background: Int): List<Int> {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    val left = pixels.indices.filterTo(mutableSetOf()) { pixels[it] != background }
    val colors = mutableListOf<Int>()
    while (left.isNotEmpty()) {
        val shape = mutableListOf(left.first().also(left::remove))
        var next = 0
        while (next < shape.size) {
            val pixel = shape[next++]
            val x = pixel % width
            listOf(pixel - width, pixel + width, pixel - 1, pixel + 1)
                .filter { it % width in x - 1..x + 1 && left.remove(it) }
                .let(shape::addAll)
        }
        val middleX = (shape.minOf { it % width } + shape.maxOf { it % width }) / 2
        val middleY = (shape.minOf { it / width } + shape.maxOf { it / width }) / 2
        colors += pixels[middleY * width + middleX]
    }
    return colors
}

/** How many dotted dividers go from one side of a page to the other, on a true black background. */
internal fun Bitmap.dottedDividers(): Int = dottedDividerTops().size

/** The first row of pixels of each dotted divider. */
internal fun Bitmap.dottedDividerTops(): List<Int> {
    val row = IntArray(width)
    val dotted = (0 until height).map { y ->
        getPixels(row, 0, width, 0, y, width, 1)
        // Nothing else on a page has this many parts side by side. The letters of a line are not as regular.
        val starts = (1 until width).filter { row[it - 1] == BLACK && row[it] != BLACK }
        val distances = starts.zipWithNext { one, next -> next - one }
        starts.size >= 50 && distances.max() - distances.min() <= 1
    }
    return (1 until height).filter { dotted[it] && !dotted[it - 1] }
}

/** Reticula has no line between its modules, but a custom theme can have this one. */
internal val LinedReticula = Reticula.copy(slots = Reticula.slots.copy(moduleFrame = DotsModuleFrame.id))

private const val BLACK = 0xFF000000.toInt()
