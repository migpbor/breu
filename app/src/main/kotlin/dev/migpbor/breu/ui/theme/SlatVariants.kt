package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// The parts of Persiana, with the sizes of docs/design/persiana/home.html. Each is made of bars that are thin or thick,
// like closed and open slats, so the thickness says the state also without the grays. All the bars of a part are drawn
// together. Their colors are those of the slat around them, so they also work inside the open one.

/** One line per 10%, thick from the first one down to the part that was read. In a list they stand in one row. */
internal object SlatsProgress : ProgressVariant {
    override val id = "slats"

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) {
        val thick = filledDots(fraction, finished, LINES)
        val spacing = BreuTheme.themeSpacing
        val inks = inks()
        when (size) {
            ProgressSize.Full -> Spacer(
                modifier.fillMaxWidth().height(FullStack).drawBehind {
                    drawStack(thick, spacing.extraSmall, spacing.line, inks)
                }
            )

            ProgressSize.Beside -> Spacer(
                modifier.width(spacing.extraSmall).fillMaxHeight().drawBehind {
                    drawStack(thick, spacing.extraSmall, spacing.line, inks)
                }
            )

            ProgressSize.Compact -> Spacer(
                modifier.fillMaxWidth().height(spacing.extraSmall).drawBehind {
                    drawRow(LINES, gap = spacing.extraSmall, spacing.extraSmall, spacing.line, inks) { it < thick }
                }
            )
        }
    }

    /**
     * From the top to the bottom, with gaps that are all the same. In a low place the lines get thinner, but the thick
     * ones stay at least twice as thick as the others.
     */
    private fun DrawScope.drawStack(thick: Int, thickest: Dp, thinnest: Dp, inks: Inks) {
        // The same for every fraction: as if all of them were thick, with a gap of one pixel at least.
        val most = (size.height.toInt() - (LINES - 1)) / LINES
        val low = (size.height / FullStack.toPx()).coerceAtMost(1f)
        val ofThick = minOf((thickest.toPx() * low).roundToInt().coerceAtLeast(2), most)
        // Very large text may take all the room, and then it is what says the progress.
        if (ofThick < 2) return
        val ofThin = thinnest.toPx().roundToInt().coerceIn(1, ofThick / 2)
        val gap = (size.height - thick * ofThick - (LINES - thick) * ofThin) / (LINES - 1)
        var top = 0f
        repeat(LINES) { index ->
            val height = if (index < thick) ofThick else ofThin
            drawRect(
                color = if (index < thick) inks.bright else inks.faint,
                topLeft = Offset(0f, top.roundToInt().toFloat()),
                size = Size(size.width, height.toFloat())
            )
            top += height + gap
        }
    }

    private const val LINES = 10
    private val FullStack = 62.dp
}

/** A thin bar that becomes a solid one when on. For one of several values the bar stands up. */
internal object BarCheckbox : CheckboxVariant {
    override val id = "bar"

    // Material's switch, checkbox and radio button animate.
    @Composable
    override fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier) {
        val ink = MaterialTheme.colorScheme.onBackground
        val thickness = if (checked) BreuTheme.themeSpacing.small else BreuTheme.themeSpacing.line * 2
        Spacer(
            modifier.size(BreuTheme.themeSpacing.medium).drawBehind {
                val across = thickness.toPx().roundToInt().toFloat()
                val bar = when (kind) {
                    CheckboxKind.OnOff -> Size(size.width, across)
                    CheckboxKind.OneOfSeveral -> Size(across, size.height)
                }
                val start = Offset(middle(size.width, bar.width), middle(size.height, bar.height))
                drawRect(ink, start, bar)
            }
        )
    }
}

/** Thin bars, with the current one thick. Those of the pages take the whole width. */
internal object BarsPageIndicator : PageIndicatorVariant {
    override val id = "bars"

    @Composable
    override fun Row(count: Int, current: Int, size: PageIndicatorSize, atLeft: Boolean, modifier: Modifier) {
        val spacing = BreuTheme.themeSpacing
        val inks = inks()
        when (size) {
            PageIndicatorSize.Page -> Spacer(
                modifier.fillMaxWidth().height(CurrentPage).drawBehind {
                    drawRow(count, PageGap, CurrentPage, spacing.line * 2, inks) { it == current }
                }
            )

            // As wide as the module, they would look like its progress, or like the edge of its slat.
            PageIndicatorSize.Stack -> Spacer(
                modifier.fillMaxWidth().height(spacing.small).drawBehind {
                    val gap = spacing.extraSmall
                    val width = (spacing.large * count + gap * (count - 1)).toPx()
                    drawRow(count, gap, spacing.extraSmall, spacing.line, inks, width) { it == current }
                }
            )
        }
    }

    /** As wide as the tab, so that the tabs have the same bars as the pages. */
    @Composable
    override fun Tab(current: Boolean, modifier: Modifier) {
        val spacing = BreuTheme.themeSpacing
        val inks = inks()
        Spacer(
            modifier.fillMaxWidth().height(spacing.small).drawBehind {
                drawRow(count = 1, gap = 0.dp, spacing.small, spacing.line * 2, inks) { current }
            }
        )
    }

    private val CurrentPage = 14.dp
    private val PageGap = 6.dp
}

/** Of the thick bars and of the thin ones. */
private class Inks(val bright: Color, val faint: Color)

@Composable
private fun inks() = with(MaterialTheme.colorScheme) { Inks(bright = onBackground, faint = outlineVariant) }

/** On a whole pixel, so that every edge is sharp. */
private fun middle(room: Float, taken: Float) = ((room - taken) / 2).roundToInt().toFloat()

/**
 * Bars side by side in the middle, all of the same length. When there are many, the gaps are never longer than the bars.
 *
 * @param width of all of them together.
 */
private fun DrawScope.drawRow(
    count: Int,
    gap: Dp,
    thick: Dp,
    thin: Dp,
    inks: Inks,
    width: Float = size.width,
    isThick: (Int) -> Boolean
) {
    val room = width.coerceAtMost(size.width)
    val left = (size.width - room) / 2
    val between = minOf(gap.toPx(), room / (2 * count - 1))
    val pitch = (room + between) / count
    repeat(count) { index ->
        val height = (if (isThick(index)) thick else thin).toPx().roundToInt().toFloat()
        val start = (left + index * pitch).roundToInt().toFloat()
        val end = (left + (index + 1) * pitch - between).roundToInt()
        drawRect(
            color = if (isThick(index)) inks.bright else inks.faint,
            topLeft = Offset(start, middle(size.height, height)),
            size = Size(end - start, height)
        )
    }
}
