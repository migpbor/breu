package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// The days of a month, with the sizes of docs/design/calendar/month-marks, docs/design/persiana/day and
// docs/design/reticula/day, and the days of a week, with the sizes of docs/design/calendar/week. Their colors are those of
// what is around them, so they also work inside an open slat.

/** Today is in a solid block. The selected day has a thin line on its left. */
internal object LineCalendarDay : CalendarDayVariant {
    override val id = "line"
    override val monthBeyond = PageMargins(left = 4.dp, right = 16.dp)
    override val monthCellHeight = 46.dp

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        NumberAndItems(
            day = day,
            marks = marks,
            titles = titles,
            modifier = modifier.heightIn(min = monthCellHeight).drawBehind {
                // It ends as far above the next week as the one of the drawing, or beside the last of low titles.
                val end = if (titles != null && !titles.countIsBelow) 1.dp else 6.dp
                if (day.isSelected) drawBar(bright, 0.dp, 1.dp, 3.dp.toPx(), size.height - end.toPx())
            }
        )
    }

    /** As in the drawing, today has no block while it is selected: its bold number is enough beside the bright line. */
    @Composable
    override fun WeekCell(
        day: CalendarDay,
        letter: String,
        width: Dp,
        marks: @Composable () -> List<Color>,
        modifier: Modifier
    ) {
        val colors = MaterialTheme.colorScheme
        val line = if (day.isSelected) colors.onBackground else colors.outlineVariant
        val thickness = if (day.isSelected) 3.dp else 1.dp
        WeekDay(
            day = day,
            letter = letter,
            marks = marks(),
            inBlock = day.isToday && !day.isSelected,
            width = width,
            left = 9.dp..12.dp,
            modifier = modifier.drawBehind { drawBar(line, 4.dp, 0.dp, thickness.toPx(), size.height) }
        )
    }
}

/** Today is in a solid block. The selected day has a line above it, as wide as the day. */
internal object SlatCalendarDay : CalendarDayVariant {
    override val id = "slat"
    override val monthBeyond = PageMargins(left = 4.dp, right = 2.dp)
    override val monthCellHeight = 47.dp
    override val leastBesideNumber = 22.dp
    override val aboveTitledNumber = 4.dp

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        NumberAndItems(
            day = day,
            marks = marks,
            titles = titles,
            modifier = modifier.heightIn(min = monthCellHeight).drawBehind {
                if (day.isSelected) drawBar(bright, 0.dp, 1.dp, size.width - 1.dp.toPx(), 2.dp.toPx())
            }.padding(top = aboveTitledNumber)
        )
    }

    /** So that the text of the first slat is in line with the page, and the row ends as far from it on both sides. */
    override val weekBeyond = PageMargins(left = 8.dp, right = 8.dp)

    /** Each day is an upright slat with a line beside it. The selected one is open, in inverted colors. */
    @Composable
    override fun WeekCell(
        day: CalendarDay,
        letter: String,
        width: Dp,
        marks: @Composable () -> List<Color>,
        modifier: Modifier
    ) = InvertedColors(inverted = day.isSelected) {
        val ground = MaterialTheme.colorScheme.background
        val line = BreuTheme.separator
        val thickness = BreuTheme.themeSpacing.line
        WeekDay(
            day = day,
            letter = letter,
            marks = marks(),
            inBlock = day.isToday,
            width = width,
            left = 4.dp..8.dp,
            modifier = modifier.drawBehind {
                if (day.isSelected) {
                    drawRect(ground)
                } else {
                    drawBar(line, size.width.toDp() - thickness, 0.dp, thickness.toPx(), size.height)
                }
            }
        )
    }
}

/**
 * A dot that is larger the more items the day has, above the number, with a ring around the one of the selected day. Titles
 * take the place of the dot, and the ring is then around the number.
 */
internal object DotsCalendarDay : CalendarDayVariant {
    override val id = "dots"
    override val monthCellHeight = 62.dp
    override val leastBesideNumber = 26.dp
    override val isCentered = true

    /** So that the letters of the week are in line with the page. */
    override val titledMonthBeyond = PageMargins(left = 4.dp, right = 0.dp)

    @Composable
    override fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier) {
        val bright = MaterialTheme.colorScheme.onBackground
        if (titles != null) {
            val ring = if (day.isSelected) {
                Modifier.border(
                    TitledRingLine,
                    bright,
                    BreuTheme.shapes.button
                )
            } else {
                Modifier
            }
            return NumberAndItems(day, marks, titles, modifier) {
                NumberPlace(ring) {
                    DayNumber(day, dayInk(day), if (day.isToday) TextDecoration.Underline else null)
                }
            }
        }
        val dot = marks.firstOrNull() ?: MaterialTheme.colorScheme.outlineVariant
        Layout(
            modifier = modifier.fillMaxWidth().heightIn(min = monthCellHeight),
            content = {
                Spacer(Modifier.drawBehind { drawDay(day, dot, bright) })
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

    /** The same dot as in a month, with more room around it, so that the ring never reaches the letter or the number. */
    @Composable
    override fun WeekCell(
        day: CalendarDay,
        letter: String,
        width: Dp,
        marks: @Composable () -> List<Color>,
        modifier: Modifier
    ) {
        val bright = MaterialTheme.colorScheme.onBackground
        val dot = marks().firstOrNull() ?: MaterialTheme.colorScheme.outlineVariant
        val number = weekNumberIn(width - 2.dp)
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            WeekLetter(letter)
            Spacer(
                Modifier
                    .padding(vertical = AroundWeekDot)
                    .fillMaxWidth()
                    .height(DotHeight)
                    .drawBehind { drawDay(day, dot, bright) }
            )
            WeekNumber(day, dayInk(day), number, if (day.isToday) TextDecoration.Underline else null)
        }
    }

    /** The [dot] of the [day], and the ring around the one of the selected day. */
    private fun DrawScope.drawDay(day: CalendarDay, dot: Color, bright: Color) {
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
    private val TitledRingLine = 1.dp
    private val AroundWeekDot = 4.dp
}

/** The [number], and below it the [titles], or else one small segment for each of the [marks]. */
@Composable
private fun NumberAndItems(
    day: CalendarDay,
    marks: List<Color>,
    titles: DayBlocks?,
    modifier: Modifier,
    number: @Composable () -> Unit = { NumberInBlock(day) }
) = Column(
    modifier = modifier.fillMaxWidth().absolutePadding(left = NumberLeft),
    horizontalAlignment = AbsoluteAlignment.Left
) {
    if (titles == null) {
        number()
        if (marks.isNotEmpty()) Marks(marks)
    } else {
        val hidden = titles.hidden
        Row(verticalAlignment = Alignment.CenterVertically) {
            number()
            if (hidden > 0 && !titles.countIsBelow) HiddenItems(hidden, isBelow = false, Modifier.weight(1f))
        }
        titles.blocks.forEach { BlockOfDay(it) }
        if (hidden > 0 && titles.countIsBelow) HiddenItems(hidden, isBelow = true)
    }
}

/** The one of today is in a solid block. */
@Composable
private fun NumberInBlock(day: CalendarDay) {
    val ink = dayInk(day)
    NumberPlace(if (day.isToday) Modifier.background(ink, BreuTheme.shapes.other) else Modifier) {
        DayNumber(day, if (day.isToday) MaterialTheme.colorScheme.background else ink)
    }
}

@Composable
private fun NumberPlace(modifier: Modifier, number: @Composable () -> Unit) =
    Box(modifier.sizeIn(minWidth = 20.dp, minHeight = NumberHeight).padding(horizontal = NumberPadding)) { number() }

/**
 * A day of a week: the [letter], the number and the [marks], which keep their room when there is none.
 *
 * @param inBlock whether the number is in a solid block.
 * @param left how far they are from the edge of the day. Large text takes some of it before the number gets smaller.
 */
@Composable
private fun WeekDay(
    day: CalendarDay,
    letter: String,
    marks: List<Color>,
    inBlock: Boolean,
    width: Dp,
    left: ClosedRange<Dp>,
    modifier: Modifier
) {
    // What a block has on its right.
    val room = width - NumberPadding
    val number = weekNumberIn(room - left.start)
    Column(
        modifier.fillMaxWidth().absolutePadding(
            left = (room - number.width).coerceIn(left.start, left.endInclusive),
            top = 10.dp,
            bottom = 10.dp
        )
    ) {
        WeekLetter(letter)
        val ink = dayInk(day)
        val block = if (inBlock) Modifier.blockBehind(ink) else Modifier
        Box(Modifier.padding(top = 4.dp).then(block)) {
            WeekNumber(day, if (inBlock) MaterialTheme.colorScheme.background else ink, number)
        }
        Box(Modifier.height(12.dp)) { if (marks.isNotEmpty()) Marks(marks, left = 0.dp, top = 8.dp) }
    }
}

/** A solid block that is wider than what it is behind, which stays in line with what is above and below it. */
@Composable
private fun Modifier.blockBehind(color: Color): Modifier {
    val shape = BreuTheme.shapes.other
    return drawBehind {
        val beyond = NumberPadding.toPx()
        val outline = shape.createOutline(Size(size.width + beyond * 2, size.height), layoutDirection, this)
        translate(left = -beyond) { drawOutline(outline, color) }
    }
}

@Composable
private fun WeekLetter(letter: String) = Text(
    text = letter,
    style = BreuTheme.typography.caption.copy(lineHeightStyle = WholeLine),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    softWrap = false
)

/** The size of the numbers of a week. The widest one is [width] wide. */
private class WeekNumberSize(val width: Dp, val font: TextUnit, val line: TextUnit)

/** As the theme has it, or as large as fits in [room]. The same for every day, whether its number is short or bold. */
@Composable
private fun weekNumberIn(room: Dp): WeekNumberSize {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = BreuTheme.typography.strongWeekDay
    return remember(room, measurer, density, style) {
        with(density) {
            val whole = measurer.measure(WIDEST_DAY, style, maxLines = 1).size.width.toDp()
            val scale = (room / whole).coerceAtMost(1f)

            // By pixels, because Android makes small text larger than large text.
            fun scaled(size: TextUnit) = if (scale == 1f) size else (size.toPx() * scale).toSp()
            WeekNumberSize(whole * scale, scaled(style.fontSize), scaled(style.lineHeight))
        }
    }
}

@Composable
private fun WeekNumber(day: CalendarDay, color: Color, size: WeekNumberSize, decoration: TextDecoration? = null) {
    val type = BreuTheme.typography
    Text(
        text = day.date.dayOfMonth.toString(),
        style = (if (day.isToday) type.strongWeekDay else type.weekDay)
            .copy(fontSize = size.font, lineHeight = size.line, lineHeightStyle = WholeLine),
        color = color,
        textDecoration = decoration,
        maxLines = 1,
        softWrap = false
    )
}

/** @param left from the edge of what they are in, and [top] from what is above them. */
@Composable
private fun Marks(marks: List<Color>, left: Dp = 3.dp, top: Dp = 4.dp) = Spacer(
    Modifier
        .absolutePadding(left = left, top = top)
        .size(width = 10.dp * marks.size - 2.dp, height = 4.dp)
        .drawBehind {
            marks.forEachIndexed { index, color ->
                drawBar(color, 10.dp * index, 0.dp, 8.dp.toPx(), size.height)
            }
        }
)

@Composable
private fun DayNumber(day: CalendarDay, color: Color, decoration: TextDecoration? = null) {
    val style = if (day.isToday || day.isSelected) BreuTheme.typography.strongDetail else BreuTheme.typography.detail
    Text(
        text = day.date.dayOfMonth.toString(),
        style = style,
        color = color,
        textDecoration = decoration,
        maxLines = 1,
        softWrap = false,
        autoSize = if (textIsLarge) widestDayFits(style.fontSize) else null
    )
}

/** The [largest] size, or the one in which the widest number fits, so that all numbers of a month are as large. */
@Composable
private fun widestDayFits(largest: TextUnit): TextAutoSize {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = BreuTheme.typography.strongDetail
    return remember(largest, measurer, density, style) {
        WidestDayFits(largest, measurer.measure(WIDEST_DAY, style, maxLines = 1).size.width)
    }
}

/** @property widest how wide the widest number is in the [largest] size, in pixels. */
private data class WidestDayFits(val largest: TextUnit, val widest: Int) : TextAutoSize {
    // By pixels, because Android makes small text larger than large text.
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit =
        if (widest <= constraints.maxWidth) largest else (largest.toPx() * constraints.maxWidth / widest).toSp()
}

@Composable
private fun dayInk(day: CalendarDay): Color {
    val colors = MaterialTheme.colorScheme
    return remember(colors, day.isInOtherMonth) { if (day.isInOtherMonth) colors.dimmedText() else colors.onBackground }
}

/** Fainter than the muted text, which is too close to the bright one to tell a day of another month by itself. */
internal fun ColorScheme.dimmedText(): Color = outline.seenOn(background, TEXT_CONTRAST)

private const val WIDEST_DAY = "30"

/** On whole pixels, so that every edge is sharp. */
private fun DrawScope.drawBar(color: Color, left: Dp, top: Dp, width: Float, height: Float) = drawRect(
    color = color,
    topLeft = Offset(left.toPx().roundToInt().toFloat(), top.toPx().roundToInt().toFloat()),
    size = Size(width.roundToInt().toFloat(), height.roundToInt().toFloat())
)
