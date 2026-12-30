package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil

/** Letters in the fonts of the theme, larger near the finger, with the chosen one in a block. */
internal object TextLetters : LettersVariant {
    override val id = "text"

    @Composable
    override fun InFocus(letter: String, besideLeftEdge: Boolean, modifier: Modifier) = Text(
        text = letter,
        style = BreuTheme.typography.initial,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
    )

    @Composable
    override fun AtTheEdge(
        place: LettersPlace,
        openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
        modifier: Modifier,
        chosen: Modifier
    ) = BoxWithConstraints(modifier) {
        val top = (maxHeight - place.spacing * place.letters.size) / 2
        OverSlats(openSlat) { Column(place, Modifier.absoluteOffset(y = top).fillMaxWidth()) }
        val size =
            with(LocalDensity.current) { BreuTheme.typography.indexLetter.lineHeight.toDp() } +
                BreuTheme.themeSpacing.medium
        val lowest = (maxHeight - size).coerceAtLeast(0.dp)
        IndexLetter(
            letter = place.letters[place.chosen],
            modifier =
                Modifier
                    .align(place.side)
                    .fromEdge(maxOf(BlockFromEdge, place.reach + BreuTheme.themeSpacing.small), place.right)
                    .absoluteOffset(
                        y = (top + place.spacing * (place.chosen + 0.5f) - size / 2).coerceIn(0.dp, lowest)
                    )
                    .size(size)
                    .then(chosen)
        )
    }

    /**
     * As many of the letters as can be read, without the chosen one. The two on each side of it are larger and further
     * from the edge.
     */
    @Composable
    private fun Column(place: LettersPlace, modifier: Modifier) = Box(modifier) {
        val style = BreuTheme.typography.caption
        val colors = MaterialTheme.colorScheme
        val spacing = place.spacing
        val line = with(LocalDensity.current) { style.lineHeight.toDp() }
        val step = ceil(line / spacing).toInt().coerceAtLeast(1)
        for (index in place.letters.indices) {
            val away = abs(index - place.chosen)
            if (away == 0 || away % step != 0) continue
            val near = NearLetters.getOrNull(away / step - 1)
            Text(
                text = place.letters[index],
                // The capitals of the larger ones are still lower than a line of the others.
                style = if (near == null) style else style.copy(fontSize = style.fontSize * near.scale),
                color = if (near == null) colors.onSurfaceVariant else colors.onBackground,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier
                        .align(place.side)
                        .absoluteOffset(y = spacing * index + (spacing - line) / 2)
                        .fromEdge(near?.fromEdge ?: BreuTheme.themeSpacing.medium, place.right)
            )
        }
    }

    /** How a letter beside the chosen one is drawn, the closest one first. */
    private class NearLetter(val scale: Float, val fromEdge: Dp)

    private val NearLetters =
        listOf(NearLetter(scale = 1.5f, fromEdge = 42.dp), NearLetter(scale = 1.3f, fromEdge = 28.dp))
    private val BlockFromEdge = 80.dp
}

/**
 * The letter in focus made of dots, over a grid of small ones, and the letters near the finger in circles that shrink
 * away from it, with the measures of docs/design/reticula/letters.
 */
internal object DotLetters : LettersVariant {
    override val id = "dots"

    /**
     * On the side where the circles do not come. One without a form in dots, of another script, is text in the same
     * place.
     */
    @Composable
    override fun InFocus(letter: String, besideLeftEdge: Boolean, modifier: Modifier) = BoxWithConstraints(
        modifier,
        contentAlignment = if (besideLeftEdge) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft
    ) {
        val pitch = minOf(LargestPitch, maxWidth / GRID_COLUMNS, maxHeight / (GRID_ROWS * LEAST_SHARE))
        val place = Modifier.size(pitch * GRID_COLUMNS, pitch * GRID_ROWS)
        val glyph = letterGlyphOf(letter)
        if (glyph == null) {
            Box(place, contentAlignment = Alignment.CenterStart) {
                TextLetters.InFocus(letter, besideLeftEdge, Modifier)
            }
            return@BoxWithConstraints
        }
        val bright = MaterialTheme.colorScheme.onBackground
        val faint = MaterialTheme.colorScheme.outlineVariant
        Spacer(
            place.drawWithCache {
                val step = size.height / GRID_ROWS
                val ofLetter = glyph.dots.map { (column, row) -> column to row + 1 }.toSet()
                fun centers(rows: IntRange) = rows.flatMap { row -> (0 until GRID_COLUMNS).map { it to row } }
                    .filter { it !in ofLetter }
                    .map { (column, row) -> Offset((column + 0.5f) * step, (row + 0.5f) * step) }

                val dots = ofLetter.map { (column, row) -> Offset((column + 0.5f) * step, (row + 0.5f) * step) }
                val firstBelow = GLYPH_ROWS + 1
                val behind = centers(0 until firstBelow)
                val below = (firstBelow until GRID_ROWS).map { centers(it..it) }
                onDrawBehind {
                    drawDots(behind, faint, step * SMALL_DOT)
                    below.forEachIndexed { index, row ->
                        drawDots(row, faint, step * (SMALL_DOT + (index + 1) * GROWTH))
                    }
                    drawDots(dots, bright, step * LARGE_DOT)
                }
            }
        )
    }

    @Composable
    override fun AtTheEdge(
        place: LettersPlace,
        openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
        modifier: Modifier,
        chosen: Modifier
    ) = BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val colors = MaterialTheme.colorScheme
        val far = BreuTheme.typography.caption
        val line = with(density) { far.lineHeight.toDp() }
        val circles = LetterCircles(place, maxHeight, line, density.textScale())
        for (letter in circles.far) {
            Text(
                text = place.letters[letter.index],
                style = far,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier =
                    Modifier
                        .align(place.side)
                        .absoluteOffset(y = letter.center - line / 2)
                        .width(FarFromEdge * 2)
            )
        }
        for (circle in circles.near) {
            val isChosen = circle.index == place.chosen
            val fromEdge = if (isChosen) {
                maxOf(circle.fromEdge, place.reach + BreuTheme.themeSpacing.small)
            } else {
                circle.fromEdge
            }
            Box(
                modifier =
                    Modifier
                        .align(place.side)
                        .fromEdge(fromEdge, place.right)
                        .absoluteOffset(y = circle.center - circle.size / 2)
                        .size(circle.size)
                        .background(if (circle.isBright) colors.onBackground else colors.onSurfaceVariant, CircleShape)
                        .then(if (isChosen) chosen else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = place.letters[circle.index],
                    // It follows the circle, which is already larger with large text.
                    style =
                        BreuTheme.typography.label.copy(
                            fontSize = with(density) { (circle.size / 2).toSp() },
                            lineHeight = TextUnit.Unspecified
                        ),
                    color = colors.background,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    /** From one dot to the next, and how many there are. */
    private val LargestPitch = 14.dp
    private const val GRID_COLUMNS = 13
    private const val GRID_ROWS = GLYPH_ROWS + 3

    /** On a low screen the grid takes one part of this many, and the list has the others. */
    private const val LEAST_SHARE = 3

    /** The middle of the small letters. */
    private val FarFromEdge = 24.dp
}

/**
 * Where the letters go around the finger: the chosen one and up to three on each side in circles, and the others beyond
 * them, a little closer together than where the finger finds them when there is no room for more. Everything stays in the
 * [height], so near the first and the last letter the circles are a little further in than the finger.
 *
 * @param line how tall a small letter is. With little room some are left out.
 * @param textScale how much larger than usual the text is.
 */
internal class LetterCircles(place: LettersPlace, height: Dp, line: Dp, textScale: Float) {
    /** Distances are from the top. */
    class Circle(val index: Int, val center: Dp, val size: Dp, val fromEdge: Dp, val isBright: Boolean)

    class Small(val index: Int, val center: Dp)

    val near: List<Circle>
    val far: List<Small>

    init {
        val scale = minOf(textScale.coerceIn(1f, LARGEST_SCALE), height * MOST_OF_HEIGHT / (Beside.last().end * 2))
        val above = place.chosen
        val below = place.letters.lastIndex - place.chosen

        fun ofCircles(count: Int) = (Beside.getOrNull(minOf(count, Beside.size) - 1)?.end ?: (ChosenSize / 2)) * scale

        fun others(count: Int) = (count - Beside.size).coerceAtLeast(0)
        val free = (height - ofCircles(above) - ofCircles(below)).coerceAtLeast(0.dp)
        val tight = minOf(line, place.spacing, free / (others(above) + others(below)).coerceAtLeast(1))
        val finger =
            (height - place.spacing * place.letters.size) / 2 + place.spacing * (place.chosen + 0.5f)
        val center = maxOf(
            ofCircles(above) + tight * others(above),
            minOf(finger, height - ofCircles(below) - tight * others(below))
        )
        near = buildList {
            Beside.forEachIndexed { index, circle ->
                for (way in listOf(-1, 1)) {
                    val letter = place.chosen + way * (index + 1)
                    if (letter !in place.letters.indices) continue
                    val from = center + circle.away * scale * way.toFloat()
                    add(Circle(letter, from, circle.size * scale, circle.fromEdge * scale, isBright = index == 0))
                }
            }
            // The last one, so that it is over the others.
            add(Circle(place.chosen, center, ChosenSize * scale, ChosenFromEdge * scale, isBright = true))
        }
        far = listOf(-1 to above, 1 to below).flatMap { (way, count) ->
            val others = others(count)
            if (others == 0) return@flatMap emptyList()
            val room = if (way < 0) center - ofCircles(count) else height - center - ofCircles(count)
            val pitch = minOf(place.spacing, room / others)
            if (pitch <= 0.dp) return@flatMap emptyList()
            // A letter for each group of them that is as tall as a line.
            val step = ceil(line / pitch - ROUNDING).toInt().coerceAtLeast(1)
            List(others / step) { group ->
                Small(
                    index = place.chosen + way * (Beside.size + 1 + group * step + (step - 1) / 2),
                    center = center + (ofCircles(count) + pitch * step * (group + 0.5f)) * way.toFloat()
                )
            }
        }
    }

    /** One beside the chosen one: how far its middle is from it, and how far the circle is from the edge of the screen. */
    private class Neighbor(val away: Dp, val size: Dp, val fromEdge: Dp) {
        val end = away + size / 2
    }

    private companion object {
        val ChosenSize = 68.dp
        val ChosenFromEdge = 76.dp
        val Beside = listOf(
            Neighbor(away = 55.dp, size = 40.dp, fromEdge = 58.dp),
            Neighbor(away = 92.dp, size = 26.dp, fromEdge = 36.dp),
            Neighbor(away = 119.dp, size = 18.dp, fromEdge = 22.dp)
        )

        /** Larger ones would cover the names of the list. */
        const val LARGEST_SCALE = 1.3f

        /** Of the circles, on a low screen. */
        const val MOST_OF_HEIGHT = 0.6f
        const val ROUNDING = 0.001f
    }
}

private val LettersPlace.side
    get() = if (right) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft

private fun Modifier.fromEdge(distance: Dp, right: Boolean) =
    if (right) absolutePadding(right = distance) else absolutePadding(left = distance)

/** Null for what has no form in dots. */
internal fun letterGlyphOf(letter: String): Glyph? = letter.singleOrNull()?.let(LetterGlyphs::get)

/** As in docs/design/reticula/letters. Letters have no accents here. */
private val LetterGlyphs = mapOf(
    '#' to glyph(".#.#.", ".#.#.", "#####", ".#.#.", "#####", ".#.#.", ".#.#."),
    'A' to glyph(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'B' to glyph("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
    'C' to glyph(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
    'D' to glyph("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
    'E' to glyph("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
    'F' to glyph("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
    'G' to glyph(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."),
    'H' to glyph("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'I' to glyph(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
    'J' to glyph("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
    'K' to glyph("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
    'L' to glyph("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
    'M' to glyph("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
    'N' to glyph("#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"),
    'O' to glyph(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'P' to glyph("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
    'Q' to glyph(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
    'R' to glyph("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
    'S' to glyph(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
    'T' to glyph("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
    'U' to glyph("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'V' to glyph("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
    'W' to glyph("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"),
    'X' to glyph("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
    'Y' to glyph("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
    'Z' to glyph("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####")
)
