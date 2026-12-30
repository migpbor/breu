package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row as LayoutRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

// The parts of Reticula. All the dots of a part are drawn together, and none is a composable of its own, except in the
// page indicator, which has only a few.

/**
 * One dot per 1% in the full size, in rows of a fifth as wide as the module, and one per 10% in a row or beside a cover.
 * What was not read is a small dot, as in docs/design/reticula/home.
 */
internal object DotsProgress : ProgressVariant {
    override val id = "dots"
    override val isWide = true

    @Composable
    override fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier) {
        val grid = gridOf(size)
        val filled = filledDots(fraction, finished, grid.count)
        val bright = MaterialTheme.colorScheme.onBackground
        val faint = MaterialTheme.colorScheme.outline
        Spacer(
            modifier
                .layout { measurable, constraints ->
                    val pitch = grid.pitch(constraints, grid.largest.toPx())
                    val dots = measurable.measure(
                        Constraints.fixed((grid.columns * pitch).roundToInt(), (grid.rows * pitch).roundToInt())
                    )
                    layout(constraints.constrainWidth(dots.width), constraints.constrainHeight(dots.height)) {
                        dots.place(0, 0)
                    }
                }.drawWithCache {
                    val pitch = this.size.width / grid.columns
                    val centers = List(grid.count) {
                        Offset(
                            ((it % grid.columns + 0.5f) * pitch).inPixel(),
                            ((it / grid.columns + 0.5f) * pitch).inPixel()
                        )
                    }
                    onDrawBehind {
                        // Very large text may take all the room, and then it is what says the progress.
                        if (pitch == 0f) return@onDrawBehind
                        drawDots(centers.take(filled), bright, pitch * FILLED_DOT)
                        drawDots(centers.drop(filled), faint, maxOf(pitch * EMPTY_DOT, SmallestDot.toPx()))
                    }
                }
        )
    }

    /** The middle of the pixel, so that every small dot has the same shape and color. */
    private fun Float.inPixel() = floor(this) + 0.5f

    internal fun gridOf(size: ProgressSize) = when (size) {
        ProgressSize.Full -> DotGrid(columns = 20, rows = 5, largest = 20.dp)
        ProgressSize.Compact -> DotGrid(columns = 10, rows = 1, largest = 10.dp)
        ProgressSize.Beside -> DotGrid(columns = 1, rows = 10, largest = 8.dp)
    }

    // How wide the dots are, compared with the distance between them.
    private const val FILLED_DOT = 0.72f
    private const val EMPTY_DOT = 0.2f
    private val SmallestDot = 1.5.dp
}

/** @param largest the most that there is from one dot to the next. */
internal data class DotGrid(val columns: Int, val rows: Int, val largest: Dp) {
    val count = columns * rows

    /** From one dot to the next, where all of them fit. */
    fun pitch(constraints: Constraints, largest: Float): Float {
        val inWidth = if (constraints.hasBoundedWidth) constraints.maxWidth / columns.toFloat() else largest
        val inHeight = if (constraints.hasBoundedHeight) constraints.maxHeight / rows.toFloat() else largest
        return minOf(largest, inWidth, inHeight)
    }
}

/**
 * How many of [count] dots are filled: the ones whose whole share was read. A started book has at least one, and only a
 * [finished] one has all.
 */
internal fun filledDots(fraction: Float, finished: Boolean, count: Int): Int = when {
    finished -> count

    fraction <= 0f -> 0

    // 0.57 is a little less than that as a number of the computer, and must still fill 57 of 100.
    else -> floor(fraction * count + 0.001f).toInt().coerceIn(1, count - 1)
}

internal fun DrawScope.drawDots(centers: List<Offset>, color: Color, size: Float) =
    drawPoints(centers, PointMode.Points, color, strokeWidth = size, cap = StrokeCap.Round)

/** A round outline that is filled when on. For one of several values the outline is made of dots, around a larger one. */
internal object DotCheckbox : CheckboxVariant {
    override val id = "dot"

    // Material's switch, checkbox and radio button animate.
    @Composable
    override fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier) {
        val ink = MaterialTheme.colorScheme.onBackground
        val line = BreuTheme.themeSpacing.line
        val inside = BreuTheme.themeSpacing.small
        Spacer(
            modifier.size(BreuTheme.themeSpacing.medium).drawBehind {
                when (kind) {
                    CheckboxKind.OnOff ->
                        if (checked) {
                            drawCircle(ink)
                        } else {
                            drawCircle(ink, (size.minDimension - line.toPx()) / 2, style = Stroke(line.toPx()))
                        }

                    CheckboxKind.OneOfSeveral -> {
                        val dot = (line * 2).toPx()
                        val radius = (size.minDimension - dot) / 2
                        val around = List(OUTLINE_DOTS) {
                            val angle = 2 * PI.toFloat() * it / OUTLINE_DOTS
                            center + Offset(cos(angle), sin(angle)) * radius
                        }
                        drawDots(around, ink, dot)
                        if (checked) drawCircle(ink, inside.toPx() / 2)
                    }
                }
            }
        )
    }

    private const val OUTLINE_DOTS = 10
}

internal object DotsDivider : DividerVariant {
    override val id = "dots"

    @Composable
    override fun Divider(modifier: Modifier) {
        val dots = dividerDots()
        Spacer(modifier.fillMaxWidth().height(dots.size).drawBehind { drawRow(dots, middle = size.height / 2) })
    }
}

/** A dotted divider in the middle of the gap above a module, unless it is in the first line of its page. */
internal object DotsModuleFrame : ModuleFrameVariant {
    override val id = "dots"

    @Composable
    override fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit) {
        val page = LocalPageMarks.current
        val place = LocalModulePlace.current ?: return content()
        val dots = dividerDots()
        val usual = BreuTheme.themeSpacing.medium
        val divider = Modifier.drawBehind {
            // Where the page put its lines, which only changes what is drawn.
            val told = place.gapAbove
            val gap = if (told == null) {
                val top = place.onPage?.top ?: return@drawBehind
                val pageTop = page?.content?.top ?: return@drawBehind
                usual.toPx().takeIf { top > pageTop }
            } else {
                told()?.toFloat()
            }
            if (gap != null && size.height > 0) drawRow(dots, middle = -gap / 2)
        }
        Box(divider, propagateMinConstraints = true) { content() }
    }
}

/** The dots of a divider, with the space from one to the next. */
private class DividerDots(val size: Dp, val pitch: Dp, val color: Color)

@Composable
private fun dividerDots() = DividerDots(
    size = BreuTheme.themeSpacing.line * 2,
    pitch = BreuTheme.themeSpacing.line * 2 + BreuTheme.themeSpacing.extraSmall,
    color = MaterialTheme.colorScheme.outline
)

/** From one side to the other, with gaps that are all the same. */
private fun DrawScope.drawRow(dots: DividerDots, middle: Float) {
    val dot = dots.size.toPx()
    val gaps = ((size.width - dot) / dots.pitch.toPx()).roundToInt()
    if (gaps < 1) return
    val pitch = (size.width - dot) / gaps
    drawDots(List(gaps + 1) { Offset(dot / 2 + it * pitch, middle) }, dots.color, dot)
}

/** Small dots, with the current one large and bright. The ones of the pages begin at the left margin. */
internal object DotsPageIndicator : PageIndicatorVariant {
    override val id = "dots"

    @Composable
    override fun Row(count: Int, current: Int, size: PageIndicatorSize, atLeft: Boolean, modifier: Modifier) {
        val (large, small, gap) = when (size) {
            PageIndicatorSize.Page -> Triple(14.dp, 5.dp, 12.dp)
            PageIndicatorSize.Stack -> Triple(7.dp, 3.dp, 5.dp)
        }
        val side = when {
            atLeft -> AbsoluteAlignment.Left
            size == PageIndicatorSize.Page -> Alignment.Start
            else -> Alignment.CenterHorizontally
        }
        LayoutRow(
            modifier = modifier,
            horizontalArrangement = MarksInRoom(gap, side),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(count) { index -> Dot(index == current, large, small) }
        }
    }

    @Composable
    override fun Tab(current: Boolean, modifier: Modifier) =
        Box(modifier.size(BreuTheme.themeSpacing.small), contentAlignment = Alignment.Center) {
            Dot(current, large = BreuTheme.themeSpacing.small, small = 3.dp)
        }

    @Composable
    private fun Dot(current: Boolean, large: Dp, small: Dp) {
        val colors = MaterialTheme.colorScheme
        val color = if (current) colors.onBackground else colors.outline
        Box(Modifier.size(if (current) large else small).background(color, CircleShape))
    }
}
