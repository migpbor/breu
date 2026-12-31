package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R

// The titles inside the days of a month, with the sizes of docs/design/calendar/month-titles. They look the same in every
// theme, which only draws the number above them.

/**
 * How the days of a month show the titles of their items, from the form that needs the most room to the one that needs
 * the least. All the days of a month have the same one.
 *
 * @property most how many titles a day has.
 * @property countIsBelow whether the number of the other items is below the titles, or else beside the one of the day.
 */
enum class DayTitles(internal val most: Int, internal val countIsBelow: Boolean) {
    /** As in the drawing. */
    Whole(most = 2, countIsBelow = true),
    Low(most = 2, countIsBelow = false),
    Lowest(most = 1, countIsBelow = false)
}

/**
 * One title. That of an event is on a block in [color], which already lets it be read. That of a task has a bar in
 * [color] beside it, already seen on the background.
 */
@Immutable
data class DayBlock(val title: String, val color: Color, val kind: CalendarItemKind = CalendarItemKind.Event)

/** What a day shows below its number, in place of the marks. @property hidden how many items have no title there. */
@Immutable
data class DayBlocks(val blocks: List<DayBlock>, val hidden: Int, val countIsBelow: Boolean)

/** This color behind a white title. One that is too light gets darker, and one like the [background] is still seen. */
internal fun Color.behindTitle(background: Color): Color = seenOn(background).seenOn(TitleColor, TEXT_CONTRAST)

@Composable
internal fun blocksOf(day: CalendarDay, titles: DayTitles, colorPolicy: ColorPolicy): DayBlocks {
    val colors = MaterialTheme.colorScheme
    return remember(day.items, titles, colorPolicy, colors.background, colors.outline) {
        val blocks = day.items.take(titles.most).map { item ->
            val color = item.color?.let { colorPolicy.flatColor(ColorContent.CalendarItem, it) } ?: colors.outline
            val isEvent = item.kind == CalendarItemKind.Event
            val seen = if (isEvent) color.behindTitle(colors.background) else color.seenOn(colors.background)
            DayBlock(item.title, seen, item.kind)
        }
        DayBlocks(blocks, hidden = day.items.size - blocks.size, countIsBelow = titles.countIsBelow)
    }
}

/** Whether days that are [width] wide have room for a few letters of each title, and for the number of other items. */
@Composable
fun calendarTitlesFit(titles: DayTitles, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = BreuTheme.typography
    val count = stringResource(R.string.more_events_short, 9)
    return remember(titles, width, measurer, density, type, count) {
        with(density) {
            fun widthOf(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1).size.width.toDp()
            val title = width - TitlesLeft - TitlesRight - TitlePadding
            val beside = width - NumberLeft - NumberPadding * 2 - widthOf("30", type.strongDetail) - TitlesRight
            title >= type.dayTitle.fontSize.toDp() * LEAST_TITLE &&
                (titles.countIsBelow || beside >= widthOf(count, type.dayTitle))
        }
    }
}

/** How tall a day with [titles] is at least and at most, below [aboveNumber]. */
@Composable
internal fun titledDayHeights(titles: DayTitles, aboveNumber: Dp): ClosedRange<Dp> = with(LocalDensity.current) {
    val type = BreuTheme.typography
    val line = type.dayTitle.lineHeight.toDp()
    val number = maxOf(NumberHeight, type.detail.lineHeight.toDp())
    val least = aboveNumber + number + (TitleGap + line) * titles.most + if (titles.countIsBelow) line else 0.dp
    least..maxOf(least, TitledDayHeight)
}

/**
 * The first letters of an item, cut at the end of its place: the list of the day has the whole title. An event is a filled
 * block, a task has only a bar on its side, and a finished one is struck through, so they differ without their color.
 */
@Composable
internal fun BlockOfDay(block: DayBlock) {
    val isEvent = block.kind == CalendarItemKind.Event
    val isFinished = block.kind == CalendarItemKind.FinishedTask
    val colors = MaterialTheme.colorScheme
    Text(
        text = block.title,
        style = BreuTheme.typography.dayTitle.copy(lineHeightStyle = WholeLine),
        color = when {
            isEvent -> TitleColor
            isFinished -> remember(colors) { colors.dimmedText() }
            else -> colors.onBackground
        },
        textDecoration = if (isFinished) TextDecoration.LineThrough else null,
        maxLines = 1,
        softWrap = false,
        modifier =
            Modifier
                .absolutePadding(left = TitlesLeft - NumberLeft, top = TitleGap, right = TitlesRight)
                .fillMaxWidth()
                // Square in every theme, as in the drawing: a rounded one would cut the first letter.
                .drawBehind {
                    drawRect(block.color, size = if (isEvent) size else size.copy(width = TaskBar.toPx()))
                }
                .clipToBounds()
                .absolutePadding(left = if (isEvent) TitlePadding else TaskBar + TaskTitleGap)
    )
}

/** How many items of the day have no title. Beside the number of the day, a long one gets smaller to fit. */
@Composable
internal fun HiddenItems(count: Int, isBelow: Boolean, modifier: Modifier = Modifier) {
    val style = BreuTheme.typography.dayTitle.copy(lineHeightStyle = WholeLine)
    Text(
        text = stringResource(R.string.more_events_short, count),
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        autoSize = if (isBelow) null else TextAutoSize.StepBased(style.fontSize * SMALLEST_COUNT, style.fontSize),
        textAlign = if (isBelow) TextAlign.Left else TextAlign.Right,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.absolutePadding(left = if (isBelow) TitlesLeft - NumberLeft else 0.dp, right = TitlesRight)
    )
}

private val TitleColor = Color.White

/** Without this, Android leaves out what the line has above and below its letters, and the block is lower. */
internal val WholeLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** From the edge of the day to its number, or to the block around the one of today. */
internal val NumberLeft = 2.dp
internal val NumberPadding = 3.dp
internal val NumberHeight = 18.dp

/** From the edges of the day to the titles, with the room up to the next day. */
private val TitlesLeft = 5.dp
private val TitlesRight = 3.dp
private val TitlePadding = 3.dp
private val TitleGap = 1.dp
private val TaskBar = 3.dp
private val TaskTitleGap = 2.dp
private val TitledDayHeight = 62.dp

/** How wide the place of a title is at least, in sizes of its text. About four letters fit. */
private const val LEAST_TITLE = 2
private const val SMALLEST_COUNT = 0.6f
