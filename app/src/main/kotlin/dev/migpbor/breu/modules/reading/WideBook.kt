package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LocalMarksAbove
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.ui.theme.BreuButtonLabel
import dev.migpbor.breu.ui.theme.BreuCover
import dev.migpbor.breu.ui.theme.BreuNumber
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.progressIsWide
import dev.migpbor.breu.ui.theme.textScale

// The form of the current book in a theme whose full progress is as wide as the module, with the sizes of
// docs/design/reticula/home: everything else is beside the cover, and the progress is below both.

/** The least space for this form, whatever the width of the page is. */
@Composable
internal fun leastWideBook() =
    DpSize(LeastWidth, LeastTexts * LocalDensity.current.textScale() + BreuTheme.spacing.medium + TallestProgress)

/** The tallest that this form gets in this [width]. */
internal fun tallestWideBook(width: Dp, textScale: Float, spacing: Spacing): Dp =
    WideCoverHeight * textScale + spacing.medium + progressHeight(width)

@Composable
@ReadOnlyComposable
internal fun BoxWithConstraintsScope.hasRoomForWideBook(): Boolean =
    progressIsWide && !modulesAreSlats && maxWidth >= LeastWidth &&
        maxHeight - belowMarks() - BreuTheme.spacing.medium - progressHeight(maxWidth) >=
        LeastTexts * LocalDensity.current.textScale()

@Composable
internal fun BoxWithConstraintsScope.WideBook(book: KoreaderBook, colorPolicy: ColorPolicy) {
    val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
    val problem = problemOf(book.progress)
    val known = book.progress as? BookProgress.Known
    WideForm(
        title = title,
        whole = book.title,
        subtitle = subtitle,
        // Why there is no progress says more than the author.
        detail = problem ?: book.author,
        detailLines = if (problem == null) 1 else PROBLEM_LINES,
        cover = book.cover,
        colorPolicy = colorPolicy,
        button = stringResource(R.string.continue_reading),
        progress = known
    )
}

/** The place of the book before there can be one. */
@Composable
internal fun BoxWithConstraintsScope.NoWideBook(koreaderInstalled: Boolean) {
    val title = stringResource(R.string.no_book_yet)
    WideForm(
        title = title,
        whole = title,
        subtitle = null,
        detail = if (koreaderInstalled) null else stringResource(R.string.koreader_missing),
        detailLines = PROBLEM_LINES,
        cover = null,
        colorPolicy = BreuTheme.colorPolicy,
        button = if (koreaderInstalled) stringResource(R.string.choose_reading_folders) else null,
        progress = null
    )
}

/** The cover begins at the top of its place, except below the marks of a stack. */
@Composable
@ReadOnlyComposable
private fun belowMarks(): Dp = if (LocalMarksAbove.current) BreuTheme.spacing.small else 0.dp

@Composable
private fun BoxWithConstraintsScope.WideForm(
    title: String,
    whole: String,
    subtitle: String?,
    detail: String?,
    detailLines: Int,
    cover: Bitmap?,
    colorPolicy: ColorPolicy,
    button: String?,
    progress: BookProgress.Known?
) {
    val number = progress?.let { shortProgressText(it) }
    val spacing = BreuTheme.spacing
    val room = maxHeight - belowMarks() - spacing.medium - progressHeight(maxWidth)
    // Large text needs more height than the cover has.
    val height = minOf(room, WideCoverHeight * LocalDensity.current.textScale())
    val tallestCover = minOf(height, WideCoverHeight)
    val coverSize = if (cover == null) {
        DpSize(WideCoverWidth, tallestCover)
    } else {
        val ratio = cover.width / cover.height.toFloat()
        minOf(WideCoverWidth, tallestCover * ratio).let { DpSize(it, it / ratio) }
    }
    val texts = wideTexts(
        title = title,
        subtitle = subtitle,
        detail = detail,
        detailLines = detailLines,
        width = maxWidth - coverSize.width - spacing.medium,
        height = height - (if (button == null) 0.dp else WideButton + spacing.extraSmall) -
            if (number == null) 0.dp else numberHeight() + spacing.extraSmall
    )
    Column(Modifier.padding(top = belowMarks()), verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
            BreuCover(cover, Modifier.size(coverSize), colorPolicy)
            Column(Modifier.weight(1f).height(height), verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f, fill = false)) {
                    Text(
                        text = title,
                        style = texts.title,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (subtitle != null && !texts.hasSubtitle) Modifier.spokenAs(whole) else Modifier)
                    )
                    subtitle?.takeIf { texts.hasSubtitle }?.let { SmallText(it, maxLines = WIDE_SUBTITLE_LINES) }
                    detail?.let { SmallText(it, Modifier.padding(top = spacing.extraSmall), maxLines = detailLines) }
                }
                if (number != null) WideNumber(number, progress)
                button?.let { BreuButtonLabel(it, large = true, height = WideButton) }
            }
        }
        progress?.let { BookProgressDrawing(it, ProgressSize.Full) }
    }
}

@Composable
private fun WideNumber(number: String, progress: BookProgress.Known) = Row(
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
    verticalAlignment = Alignment.Bottom
) {
    BreuNumber(number, spoken = progressText(progress).orEmpty())
    if (progress.fraction != null && progress.status == BookStatus.OnHold) {
        // What is read aloud for the number already says it.
        SmallText(stringResource(R.string.book_on_hold), Modifier.clearAndSetSemantics {}, maxLines = 1)
    }
}

private class WideTexts(val title: TextStyle, val hasSubtitle: Boolean)

/** The title gets smaller before the subtitle goes, and then smaller again before it is cut. */
@Composable
private fun wideTexts(
    title: String,
    subtitle: String?,
    detail: String?,
    detailLines: Int,
    width: Dp,
    height: Dp
): WideTexts {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val styles = BreuTheme.typography
    val gap = BreuTheme.spacing.extraSmall
    return remember(title, subtitle, detail, detailLines, width, height, density, styles, gap) {
        with(density) {
            val room = Constraints(maxWidth = width.roundToPx().coerceAtLeast(0))
            fun heightOf(text: String, lines: Int) =
                measurer.measure(text, styles.bodySmall, TextOverflow.Ellipsis, maxLines = lines, constraints = room)
                    .size.height
            val left = height.roundToPx() -
                (detail?.let { heightOf(it, detailLines) + gap.roundToPx() } ?: 0)
            val article = styles.articleTitle.fontSize.value
            val withSubtitle = subtitle?.let {
                val rest = left - heightOf(it, WIDE_SUBTITLE_LINES)
                titleStyles(styles, smallest = article).firstOrNull { measurer.fits(title, it, room, rest) }
            }
            if (withSubtitle != null) {
                WideTexts(withSubtitle, hasSubtitle = true)
            } else {
                val sizes = titleStyles(styles, smallest = styles.listTitle.fontSize.value)
                // A custom theme may have smaller titles of books than of lists, and then there is no size to try.
                val style = sizes.firstOrNull { measurer.fits(title, it, room, left) }
                    ?: sizes.lastOrNull()
                    ?: styles.listTitle
                WideTexts(style, hasSubtitle = false)
            }
        }
    }
}

/** From the largest to the smallest, with lines in proportion to the letters. */
private fun titleStyles(styles: BreuTypography, smallest: Float): Sequence<TextStyle> {
    val large = styles.bookTitle
    return generateSequence(large.fontSize.value) { it - 1 }
        .takeWhile { it >= smallest }
        .map { large.copy(fontSize = it.sp, lineHeight = large.lineHeight * (it / large.fontSize.value)) }
}

private fun TextMeasurer.fits(title: String, style: TextStyle, room: Constraints, height: Int): Boolean {
    val layout = measure(title, style, constraints = room)
    return layout.size.height <= height && layout.multiParagraph.minIntrinsicWidth <= room.maxWidth
}

@Composable
@ReadOnlyComposable
private fun numberHeight(): Dp = with(LocalDensity.current) { BreuTheme.typography.bookProgress.lineHeight.toDp() }

/** Its dots are as far from each other in both directions, and there are 20 by 5. */
private fun progressHeight(width: Dp): Dp = minOf(width / 4, TallestProgress)

private val WideCoverWidth = 116.dp
private val WideCoverHeight = 174.dp

private val WideButton = 44.dp

private val TallestProgress = 100.dp

/** What the texts beside the cover need at least, in text of the usual size. */
private val LeastTexts = 146.dp
private val LeastWidth = 260.dp
private const val WIDE_SUBTITLE_LINES = 2
