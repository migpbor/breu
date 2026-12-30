package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import kotlin.math.ceil
import kotlin.math.floor

/** Numbers in the font of the theme. */
internal object TextNumbers : NumbersVariant {
    override val id = "text"

    @Composable
    override fun Time(time: String, dayPeriod: IntRange, modifier: Modifier, position: ContentPosition) = Text(
        text = time,
        style = BreuTheme.typography.clock,
        textAlign = position.textAlign,
        modifier = if (position == ContentPosition.Left) modifier else modifier.fillMaxWidth()
    )

    @Composable
    override fun Number(text: String, modifier: Modifier) = Text(
        text = text,
        style = BreuTheme.typography.bookProgress,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Digits made of dots, with the measures of docs/design/reticula/home. The time is over a grid of small dots as wide as
 * its place, which get larger in the rows below the digits. A number has no grid, and is as tall as a line of its text.
 */
internal object DotNumbers : NumbersVariant {
    override val id = "dots"
    override val areDrawn = true

    override fun tallestTime(width: Float): Float = width / TIME_COLUMNS * TALLEST_GRID

    @Composable
    override fun Time(time: String, dayPeriod: IntRange, modifier: Modifier, position: ContentPosition) =
        BoxWithConstraints(modifier) {
            val measurer = rememberTextMeasurer()
            val style = BreuTheme.typography.label
            val density = LocalDensity.current
            val bright = MaterialTheme.colorScheme.onBackground
            val faint = MaterialTheme.colorScheme.outlineVariant
            val width = constraints.maxWidth.toFloat()
            val height = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else Float.POSITIVE_INFINITY
            val written = time.substring(dayPeriod).trim()
            val grid = remember(time, dayPeriod, width, height, style, density, position) {
                // Measured large, because the size of a font is not always followed to the pixel.
                val periodWidth = if (written.isEmpty()) {
                    0f
                } else {
                    measurer.period(written, style, 100f, density).size.width /
                        100f
                }
                TimeGrid(time, dayPeriod, periodWidth, width, height, position)
            }
            val period = remember(grid, written, style, density) {
                if (written.isEmpty()) null else measurer.period(written, style, grid.pitch * PERIOD_SIZE, density)
            }
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { (grid.rows * grid.pitch).toDp() })
                    .drawWithCache {
                        fun centers(rows: IntRange, bright: Boolean) = rows.flatMap { row ->
                            (0 until grid.columns)
                                .filter { grid.isBright(it, row) == bright && !grid.isPeriod(it, row) }
                                .map { Offset((it + 0.5f) * grid.pitch, (row + 0.5f) * grid.pitch) }
                        }

                        val digits = centers(0 until grid.rows, bright = true)
                        val behind = centers(0 until grid.firstBelow, bright = false)
                        val below = (grid.firstBelow until grid.rows).map { centers(it..it, bright = false) }
                        onDrawBehind {
                            drawDots(behind, faint, grid.pitch * SMALL_DOT)
                            below.forEachIndexed { index, row ->
                                drawDots(row, faint, grid.pitch * (SMALL_DOT + (index + 1) * GROWTH))
                            }
                            drawDots(digits, bright, grid.pitch * LARGE_DOT)
                            if (period != null) {
                                // On the line below the digits, which is the edge of their lowest dots.
                                val top = grid.firstBelow * grid.pitch - period.firstBaseline
                                drawText(period, bright, Offset(grid.periodColumn * grid.pitch, top))
                            }
                        }
                    }
            )
        }

    @Composable
    override fun Number(text: String, modifier: Modifier) {
        val glyphs = remember(text) { text.map(::glyphOf).takeIf { null !in it }?.filterNotNull() }
        // A word, such as the one of a finished book.
        if (glyphs.isNullOrEmpty()) return TextNumbers.Number(text, modifier)
        val ink = MaterialTheme.colorScheme.onBackground
        val columns = glyphs.size * (GLYPH_COLUMNS + 1) - 1
        val tallest = with(LocalDensity.current) { BreuTheme.typography.bookProgress.lineHeight.toDp() } / GLYPH_ROWS
        BoxWithConstraints(modifier) {
            val pitch = minOf(tallest, maxWidth / columns)
            Spacer(
                Modifier.size(pitch * columns, pitch * GLYPH_ROWS).drawWithCache {
                    val step = size.height / GLYPH_ROWS
                    val dots = glyphs.flatMapIndexed { index, glyph ->
                        glyph.dots.map { (x, y) ->
                            Offset((index * (GLYPH_COLUMNS + 1) + x + 0.5f) * step, (y + 0.5f) * step)
                        }
                    }
                    onDrawBehind { drawDots(dots, ink, step * NUMBER_DOT) }
                }
            )
        }
    }

    private fun TextMeasurer.period(text: String, style: TextStyle, pixels: Float, density: Density) = measure(
        text = text,
        style = style.copy(fontSize = with(density) { pixels.toSp() }, lineHeight = TextUnit.Unspecified),
        softWrap = false,
        maxLines = 1
    )
}

/**
 * Where each dot of the time is. The digits begin at the left, and an hour of one digit leaves the room of the second
 * one at the end, so that the size does not change at ten. AM or PM is text, on the side of the digits that the language
 * has it on.
 *
 * @param periodWidth how wide the AM or PM is, compared with the size of its font. Zero without one.
 * @param position of the time between the first column and the last one.
 */
internal class TimeGrid(
    time: String,
    dayPeriod: IntRange,
    periodWidth: Float,
    width: Float,
    height: Float,
    position: ContentPosition = ContentPosition.Left
) {
    private val glyphs = timeGlyphs(if (dayPeriod.isEmpty()) time else time.removeRange(dayPeriod))
    private val isPeriodFirst = !dayPeriod.isEmpty() && time.indexOfFirst(Char::isDigit) > dayPeriod.first

    /** With an empty column on the side of the digits. */
    private val periodColumns = if (periodWidth == 0f) 0f else periodWidth * PERIOD_SIZE + 1

    /** From one dot to the next. */
    val pitch = minOf(width / (TIME_COLUMNS + ceil(periodColumns)), height / GLYPH_ROWS).coerceAtLeast(1f)
    val columns = floor(width / pitch + ROUNDING).toInt()

    /** What the digits leave goes first to the rows below them, and only then to one above. */
    val rows = floor(height / pitch + ROUNDING).coerceAtMost(TALLEST_GRID.toFloat()).toInt()
    private val above = (rows - GLYPH_ROWS - ROWS_BELOW).coerceAtLeast(0)
    val firstBelow = above + GLYPH_ROWS

    /** The empty columns before the time, which moves by whole dots. */
    private val before: Int = run {
        val used = glyphs.sumOf { it.columns + 1 } - 1 + ceil(periodColumns).toInt()
        val left = (columns - used).coerceAtLeast(0)
        when (position) {
            ContentPosition.Left -> 0
            ContentPosition.Center -> left / 2
            ContentPosition.Right -> left
        }
    }

    private val digitsStart = before + if (isPeriodFirst) ceil(periodColumns).toInt() else 0
    private val digits: Set<Pair<Int, Int>>
    private val digitsEnd: Int

    init {
        var start = digitsStart
        digits = glyphs.flatMap { glyph ->
            glyph.dots.map { (x, y) -> start + x to above + y }.also { start += glyph.columns + 1 }
        }.toSet()
        digitsEnd = start - 1
    }

    val periodColumn = if (isPeriodFirst) before else digitsEnd + 1

    fun isBright(column: Int, row: Int) = column to row in digits

    /** Whether the AM or PM is over this dot. */
    fun isPeriod(column: Int, row: Int) = periodColumns > 0 &&
        column in periodColumn until periodColumn + ceil(periodColumns - 1).toInt() &&
        row in firstBelow - ceil(PERIOD_SIZE).toInt() + 1 until firstBelow
}

/** The hour, a mark and the minutes, whatever else the language writes. Digits of every script count. */
private fun timeGlyphs(time: String): List<Glyph> {
    val numbers = Regex("[0-9]+").findAll(time.map(::latinDigit).joinToString("")).toList()
    val mark = if (numbers.size > 1 && time.substring(numbers[0].range.last + 1, numbers[1].range.first) == ".") {
        LowMark
    } else {
        Colon
    }
    return numbers.flatMapIndexed { index, number ->
        listOfNotNull(mark.takeIf { index > 0 }) + number.value.mapNotNull(::glyphOf)
    }
}

private fun latinDigit(char: Char): Char = Character.digit(char, 10).let { if (it < 0) char else Char('0'.code + it) }

/** @param dots the column and the row of each one. */
internal class Glyph(val dots: List<Pair<Int, Int>>, val columns: Int)

internal fun glyph(vararg rows: String) = Glyph(
    dots = rows.flatMapIndexed { y, row -> row.indices.filter { row[it] == '#' }.map { it to y } },
    columns = rows.first().length
)

/** Null for what has no form in dots. */
internal fun glyphOf(char: Char): Glyph? = Glyphs[latinDigit(char)]

private val Glyphs = mapOf(
    '0' to glyph(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    '1' to glyph("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to glyph(".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"),
    '3' to glyph(".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###."),
    '4' to glyph("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to glyph("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to glyph("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
    '7' to glyph("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to glyph(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to glyph(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
    '%' to glyph("##..#", "##.#.", "...#.", "..#..", ".#...", ".#.##", "#..##")
)
private val Colon = glyph(".", ".", "#", ".", "#", ".", ".")
private val LowMark = glyph(".", ".", ".", ".", ".", ".", "#")

internal const val GLYPH_COLUMNS = 5
internal const val GLYPH_ROWS = 7

/** Of the time: four digits, the mark, one column between them and one at the end. */
private const val TIME_COLUMNS = 26
private const val ROWS_BELOW = 3

/** With one row above the digits. */
private const val TALLEST_GRID = GLYPH_ROWS + ROWS_BELOW + 1

/** So that a grid with exactly the room it needs does not lose a dot. */
private const val ROUNDING = 0.001f

// How wide the dots are, compared with the distance between them.
internal const val LARGE_DOT = 0.9f
private const val NUMBER_DOT = 0.92f
internal const val SMALL_DOT = 0.183f

/** How much wider they are in each row below the digits. */
internal const val GROWTH = 0.064f

/** The font of AM and PM, compared with the distance between the dots. */
private const val PERIOD_SIZE = 2.2f
