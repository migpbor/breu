package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// The days of a month, with the sizes of docs/design/calendar/month-marks, docs/design/persiana/day and
// docs/design/reticula/day. Their colors are those of what is around them, so they also work inside an open slat.

/** Today is in a solid block. The selected day has a thin line on its left. */
internal object LineCalendarDay : CalendarDayVariant {
    override val id = "line"
    override val monthBeyond = PageMargins(left = 4.dp, right = 16.dp)
    override val monthCellHeight = 46.dp

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        NumberAndMarks(
            day = day,
            marks = marks,
            modifier = modifier.heightIn(min = monthCellHeight).drawBehind {
                // It ends as far above the next week as the one of the drawing.
                if (day.isSelected) drawBar(bright, 0.dp, 1.dp, 3.dp.toPx(), size.height - 6.dp.toPx())
            }
        )
    }
}

/** Today is in a solid block. The selected day has a line above it, as wide as the day. */
internal object SlatCalendarDay : CalendarDayVariant {
    override val id = "slat"
    override val monthBeyond = PageMargins(left = 4.dp, right = 2.dp)
    override val monthCellHeight = 47.dp
    override val leastBesideNumber = 22.dp

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        NumberAndMarks(
            day = day,
            marks = marks,
            modifier = modifier.heightIn(min = monthCellHeight).drawBehind {
                if (day.isSelected) drawBar(bright, 0.dp, 1.dp, size.width - 1.dp.toPx(), 2.dp.toPx())
            }.padding(top = 4.dp)
        )
    }
}

/** A dot that is larger the more items the day has, above the number, with a ring around the one of the selected day. */
internal object DotsCalendarDay : CalendarDayVariant {
    override val id = "dots"
    override val monthCellHeight = 62.dp
    override val leastBesideNumber = 26.dp
    override val isCentered = true

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        val dot = marks.firstOrNull() ?: MaterialTheme.colorScheme.outlineVariant
        Layout(
            modifier = modifier.fillMaxWidth().heightIn(min = monthCellHeight),
            content = {
                Spacer(
                    Modifier.drawBehind {
                        // The ring is wider than the day, as in the drawing. In a smaller day everything is smaller.
                        val whole = DotHeight.toPx()
                        // The place is in whole pixels, and the dot is not.
                        val height = if (size.height > whole - 1) whole else size.height
                        val scale = minOf(size.width / CellWidth.toPx(), height / whole, 1f)
                        val middle = Offset(size.width / 2, height / 2)
                        val radius = dotSize(day.items.size).toPx() * scale / 2
                        drawCircle(dot, radius, middle)
                        if (day.isSelected) {
                            val line = RingLine.toPx()
                            val ring = radius + RingGap.toPx() * scale + line / 2
                            drawCircle(bright, ring, middle, style = Stroke(line))
                        }
                    }
                )
                DayNumber(day, dayInk(day), if (day.isToday) TextDecoration.Underline else null)
            }
        ) { (dots, number), constraints ->
            val text = number.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val above = (constraints.maxHeight - text.height).coerceIn(0, DotHeight.roundToPx())
            val area = dots.measure(Constraints.fixed(constraints.maxWidth, above))
            layout(constraints.maxWidth, constraints.constrainHeight(above + text.height)) {
                area.place(0, 0)
                text.place(((constraints.maxWidth - text.width) / 2f).roundToInt(), above)
            }
        }
    }

    internal fun dotSize(items: Int): Dp = when (items) {
        0 -> 5.dp
        1 -> 12.dp
        2 -> 20.dp
        3 -> 28.dp
        else -> 38.dp
    }

    private val CellWidth = 44.dp
    private val DotHeight = 44.dp
    private val RingGap = 4.dp
    private val RingLine = 2.dp
}

/** The number, and below it one small segment for each of the [marks]. */
@Composable
private fun NumberAndMarks(day: CalendarDay, marks: List<Color>, modifier: Modifier) = Column(
    modifier = modifier.fillMaxWidth().absolutePadding(left = 2.dp),
    horizontalAlignment = AbsoluteAlignment.Left
) {
    val ink = dayInk(day)
    val block = if (day.isToday) Modifier.background(ink, BreuTheme.shapes.other) else Modifier
    Box(block.sizeIn(minWidth = 20.dp, minHeight = 18.dp).padding(horizontal = 3.dp)) {
        DayNumber(day, if (day.isToday) MaterialTheme.colorScheme.background else ink)
    }
    if (marks.isNotEmpty()) {
        Spacer(
            Modifier
                .absolutePadding(left = 3.dp, top = 4.dp)
                .size(width = 10.dp * marks.size - 2.dp, height = 4.dp)
                .drawBehind {
                    marks.forEachIndexed { index, color ->
                        drawBar(color, 10.dp * index, 0.dp, 8.dp.toPx(), size.height)
                    }
                }
        )
    }
}

@Composable
private fun DayNumber(day: CalendarDay, color: Color, decoration: TextDecoration? = null) = Text(
    text = day.date.dayOfMonth.toString(),
    style = if (day.isToday || day.isSelected) BreuTheme.typography.strongDetail else BreuTheme.typography.detail,
    color = color,
    textDecoration = decoration,
    maxLines = 1,
    softWrap = false
)

@Composable
private fun dayInk(day: CalendarDay): Color {
    val colors = MaterialTheme.colorScheme
    return remember(colors, day.isInOtherMonth) { if (day.isInOtherMonth) colors.dimmedText() else colors.onBackground }
}

/** Fainter than the muted text, which is too close to the bright one to tell a day of another month by itself. */
internal fun ColorScheme.dimmedText(): Color = outline.seenOn(background, TEXT_CONTRAST)

/** On whole pixels, so that every edge is sharp. */
private fun DrawScope.drawBar(color: Color, left: Dp, top: Dp, width: Float, height: Float) = drawRect(
    color = color,
    topLeft = Offset(left.toPx().roundToInt().toFloat(), top.toPx().roundToInt().toFloat()),
    size = Size(width.roundToInt().toFloat(), height.roundToInt().toFloat())
)
