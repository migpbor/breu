package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.ui.theme.BreuButtonLabel
import dev.migpbor.breu.ui.theme.BreuCover
import dev.migpbor.breu.ui.theme.BreuNumber
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.inPlaceFor
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.numbersAreDrawn
import dev.migpbor.breu.ui.theme.spacedBy
import dev.migpbor.breu.ui.theme.textScale
import kotlin.math.roundToInt

// The current book in a theme of slats, as in docs/design/persiana/home: the cover with every text beside it, then the
// progress and the button, both as wide as the content of the page.

/** Whether the theme has slats and there is room for this form. A lower one has the compact form of every theme. */
@Composable
internal fun BoxWithConstraintsScope.hasRoomForSlat() = modulesAreSlats && maxWidth >= SlatWidth &&
    maxHeight >= lowestSlat(LocalDensity.current.textScale(), BreuTheme.spacing, BreuTheme.themeSpacing)

/** @param theme the spacing that the measures of the drawing have. */
private fun lowestSlat(textScale: Float, spacing: Spacing, theme: Spacing): Dp {
    fun gaps(spacing: Spacing) = SlatRoom(spacing, hasDrawing = true, hasButton = true).run { above + below }
    return LowestSlatHeight * textScale + (gaps(spacing) - gaps(theme)).coerceAtLeast(0.dp)
}

/** What is above and below the cover. With the space of the slat and of the module, the 20 dp and 32 dp of the drawing. */
private class SlatRoom(spacing: Spacing, hasDrawing: Boolean, hasButton: Boolean) {
    val between = spacing.medium + spacing.extraSmall
    val above = spacing.extraSmall
    val below = (if (hasButton) between + SlatButton else 0.dp) + (if (hasDrawing) between + SlatDrawing else 0.dp)
    private val mostAtBottom = spacing.medium

    fun forCover(height: Dp) = height - above - below

    /** As tall as the texts beside the cover, in a place of this [height]. */
    fun texts(height: Dp, textScale: Float) =
        (SlatCoverHeight * textScale).coerceIn(LowestCover, maxOf(LowestCover, forCover(height)))

    fun atBottom(height: Dp, textScale: Float) =
        (forCover(height) - texts(height, textScale)).coerceIn(0.dp, mostAtBottom)
}

/** How the form uses its place, or null where it is too small for it. */
internal class SlatHeight(
    width: Dp,
    private val height: Dp,
    private val textScale: Float,
    private val theme: Spacing,
    private val hasDrawing: Boolean,
    private val hasButton: Boolean
) {
    val fits = width >= SlatWidth && height >= lowestSlat(textScale, theme, theme)
    private val room = SlatRoom(theme, hasDrawing, hasButton)
    private val texts = room.texts(height, textScale)

    val used get() = room.above + texts + room.below + room.atBottom(height, textScale)

    fun least(spacing: Spacing): Dp = SlatRoom(spacing, hasDrawing, hasButton)
        .run { maxOf(above + texts + below, lowestSlat(textScale, spacing, theme)) }
}

@Composable
internal fun BoxWithConstraintsScope.BookSlat(book: KoreaderBook, colorPolicy: ColorPolicy, position: ContentPosition) {
    val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
    val problem = problemOf(book.progress)
    val known = book.progress as? BookProgress.Known
    SlatForm(
        title = title,
        position = position,
        whole = book.title,
        subtitle = subtitle,
        // Why there is no progress says more than the author.
        detail = problem ?: book.author,
        detailLines = if (problem == null) 1 else PROBLEM_LINES,
        progress = known?.let { shortProgressText(it) },
        spokenProgress = known?.let { progressText(it) },
        onHold = known?.status == BookStatus.OnHold && known.fraction != null,
        cover = { modifier ->
            if (book.cover == null) {
                BreuCover(null, modifier.width(SlatCoverWidth))
            } else {
                Box(modifier.widthIn(max = SlatCoverWidth)) { BreuCover(book.cover, colorPolicy = colorPolicy) }
            }
        },
        drawing = known?.takeIf { it.hasDrawing }
            ?.let { { BookProgressDrawing(it, ProgressSize.Full, Modifier.heightIn(max = SlatDrawing)) } },
        button = stringResource(R.string.continue_reading)
    )
}

internal val BookProgress.Known.hasDrawing: Boolean
    get() = fraction != null || status == BookStatus.Finished

/** The place of the book before there can be one. */
@Composable
internal fun BoxWithConstraintsScope.NoBookSlat(koreaderInstalled: Boolean, position: ContentPosition) = SlatForm(
    title = stringResource(R.string.no_book_yet),
    position = position,
    detail = if (koreaderInstalled) null else stringResource(R.string.koreader_missing),
    detailLines = PROBLEM_LINES,
    cover = { BreuCover(null, it.width(SlatCoverWidth)) },
    button = if (koreaderInstalled) stringResource(R.string.choose_reading_folders) else null
)

/**
 * Only as tall as its content. With less room than that the cover gets lower, and with large text it is as tall as the
 * texts beside it need, as far as there is room.
 *
 * @param whole what screen readers say for the [title] when there is no room for the [subtitle].
 */
@Composable
private fun BoxWithConstraintsScope.SlatForm(
    title: String,
    position: ContentPosition,
    detail: String?,
    detailLines: Int,
    cover: @Composable (Modifier) -> Unit,
    button: String?,
    whole: String = title,
    subtitle: String? = null,
    progress: String? = null,
    spokenProgress: String? = null,
    onHold: Boolean = false,
    drawing: (@Composable () -> Unit)? = null
) {
    val spacing = BreuTheme.spacing
    val room = SlatRoom(spacing, hasDrawing = drawing != null, hasButton = button != null)
    val between = room.between
    val beside = BreuTheme.themeSpacing.run { medium + extraSmall }
    val textScale = LocalDensity.current.textScale()
    val height = room.texts(maxHeight, textScale)
    val width = maxWidth - SlatCoverWidth - beside
    val shownSubtitle = subtitle?.takeIf {
        fitsBeside(listOfNotNull(it, detail), title, hasProgress = progress != null, width, height)
    }
    Column(Modifier.padding(top = room.above, bottom = room.atBottom(maxHeight, textScale))) {
        Row(Modifier.inPlaceFor(position), horizontalArrangement = position.spacedBy(beside)) {
            cover(Modifier.height(minOf(height, SlatCoverHeight)))
            Column(
                modifier = Modifier.weight(1f, fill = position == ContentPosition.Left).height(height),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = position.alignment
            ) {
                Column(Modifier.weight(1f, fill = false), horizontalAlignment = position.alignment) {
                    val spoken = if (subtitle != null && shownSubtitle == null) Modifier.spokenAs(whole) else Modifier
                    Title(
                        title,
                        Modifier
                            .weight(1f, fill = false)
                            .compactLines(BreuTheme.typography.bookTitle)
                            .then(spoken),
                        position.textAlign
                    )
                    shownSubtitle?.let { SmallText(it, maxLines = 1, textAlign = position.textAlign) }
                    detail?.let { SmallText(it, maxLines = detailLines, textAlign = position.textAlign) }
                }
                if (progress != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small)) {
                        val compact = if (numbersAreDrawn) {
                            Modifier
                        } else {
                            Modifier.alignByBaseline().compactLines(BreuTheme.typography.bookProgress)
                        }
                        BreuNumber(progress, spokenProgress.orEmpty(), compact)
                        if (onHold) {
                            // What is read aloud for the number already says it.
                            val quiet = Modifier.alignByBaseline().clearAndSetSemantics {}
                            SmallText(stringResource(R.string.book_on_hold), quiet, maxLines = 1)
                        }
                    }
                }
            }
        }
        drawing?.let { Box(Modifier.padding(top = between)) { it() } }
        button?.let {
            Box(Modifier.padding(top = between), contentAlignment = Alignment.Center) {
                BreuButtonLabel(it, Modifier.fillMaxWidth().heightIn(min = SlatButton), large = true)
            }
        }
    }
}

/**
 * Each line only as tall as the [style] says. Literata takes more than that above its first line and below its last one,
 * which a slat has no height for.
 */
@Composable
internal fun Modifier.compactLines(style: TextStyle): Modifier {
    val extra = extraHeight(style)
    return layout { measurable, constraints ->
        val tallest = if (constraints.hasBoundedHeight) constraints.maxHeight + extra else constraints.maxHeight
        val text = measurable.measure(constraints.copy(minHeight = 0, maxHeight = tallest))
        layout(text.width, constraints.constrainHeight(text.height - extra)) { text.place(0, -extra / 2) }
    }
}

@Composable
private fun extraHeight(style: TextStyle): Int {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, density) {
        // In proportion to the letters, as in the title, because Android makes large sizes grow less than small ones.
        val line = with(density) { style.fontSize.toPx() } * style.lineHeight.value / style.fontSize.value
        (measurer.measure("0", style).size.height - line.roundToInt()).coerceAtLeast(0)
    }
}

/** Whether these [details] fit below the [title], each in one line, without making the title smaller than it can be. */
@Composable
private fun fitsBeside(details: List<String>, title: String, hasProgress: Boolean, width: Dp, height: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val styles = BreuTheme.typography
    val extra = extraHeight(styles.bookTitle)
    return remember(details, title, hasProgress, width, height, density, styles) {
        with(density) {
            fun tall(text: String, style: TextStyle) =
                measurer.measure(text, style, constraints = Constraints(maxWidth = width.roundToPx()))

            val texts = details.map { tall(it, styles.bodySmall) }
            val number = if (hasProgress) styles.bookProgress.lineHeight.roundToPx() else 0
            texts.all { it.lineCount == 1 } &&
                tall(title, styles.articleTitle).size.height - extra + texts.sumOf { it.size.height } + number <=
                height.roundToPx()
        }
    }
}

private val SlatCoverWidth = 92.dp
private val SlatCoverHeight = 138.dp
private val SlatDrawing = 62.dp
private val SlatButton = 48.dp

/** What the texts beside the cover need at least, in text of the usual size. */
private val LowestCover = 104.dp

/** The lowest cover with the drawing and the button below it. */
private val LowestSlatHeight = 264.dp
private val SlatWidth = 260.dp
