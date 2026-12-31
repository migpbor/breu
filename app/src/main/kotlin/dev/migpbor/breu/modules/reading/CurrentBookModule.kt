package dev.migpbor.breu.modules.reading

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.position
import dev.migpbor.breu.core.module.positionSetting
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.ui.theme.BreuButtonLabel
import dev.migpbor.breu.ui.theme.BreuCover
import dev.migpbor.breu.ui.theme.BreuNumber
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ContentPosition
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.WideLine
import dev.migpbor.breu.ui.theme.fullProgressIsOutside
import dev.migpbor.breu.ui.theme.inPlaceFor
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.progressIsWide
import dev.migpbor.breu.ui.theme.spacedBy
import dev.migpbor.breu.ui.theme.withProportionalLines
import kotlin.math.ceil

/** The book that KOReader opened last. A tap opens it there, where the reader left it. */
class CurrentBookModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = ModuleIds.CURRENT_BOOK
    override val name = R.string.current_book
    override val description = R.string.current_book_description
    override val settings = listOf(coverColor)
    override val position = positionSetting(key = "current_book_position")
    override val sharedSettings = listOf(position)
    override val sizes = ModuleSizes(minimum = ModuleSize(6), default = ModuleSize(12))
    override val asksToStartOpen = true
    override val growsWhenOpen = true

    @Composable
    override fun fullForm(): DpSize? {
        // An open slat already takes the height that it needs.
        if (modulesAreSlats) return null
        if (progressIsWide) return leastWideBook()
        return DpSize(FullWidth, FullHeight * BreuTheme.textScale + BreuTheme.spacing.small * 2)
    }

    @Composable
    override fun usefulHeight(settings: ModuleSettings): ((width: Int) -> Int)? {
        if (modulesAreSlats || !progressIsWide) return null
        val density = LocalDensity.current
        val spacing = BreuTheme.spacing
        val theme = BreuTheme.themeSpacing
        val textScale = BreuTheme.textScale
        return { width ->
            with(density) { ceil(tallestWideBook(width.toDp(), textScale, spacing, theme).toPx()).toInt() }
        }
    }

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse = rememberBookHeight(states.value())

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

    private val states = LastKnown(readingStates(koreader, folders, books.current, books::isCurrentOutside))
    private val summaries = LastKnown(readingStates(koreader, folders, books.currentSummary, books::isCurrentOutside))
    private val texts = ReadingTexts(
        unreadable = R.string.current_book_unreadable,
        notInFolders = R.string.current_book_outside,
        nothing = R.string.no_current_book
    )

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = ReadingContent(
        states = states,
        koreader = koreader,
        texts = texts,
        modifier = modifier,
        position = position.position(),
        notReady = { koreaderInstalled -> NoBookYet(koreaderInstalled, position.position(), modifier) }
    ) { book, onOpen ->
        Book(
            book = book,
            colorPolicy = coverPolicy(inColor = settings[coverColor]),
            position = position.position(),
            onOpen = { onOpen(book) },
            modifier = modifier
        )
    }

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.current_book_cover, coverColor, settings)

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        stringResource(if (settings[coverColor]) R.string.cover_in_color else R.string.cover_in_gray)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = readingSummary(
        states = summaries,
        texts = texts
    ) { book ->
        val progress = book.progress
        val problem = problemOf(progress)
        val text = when {
            problem != null -> joined(book.title, problem)

            // Before the title, because the end of a line that is too long is not shown.
            progress is BookProgress.Known -> progressText(progress)?.let { joined(it, book.title) } ?: book.title

            else -> book.title
        }
        val aside = problem ?: (progress as? BookProgress.Known)?.let { shortProgressText(it) }
        ModuleSummary.Line(text, wide = WideLine(book.title.splitTitle().first, aside, position = position.position()))
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.cover_color, default = true, batteryImpact = true)
    }
}

@Composable
private fun joined(first: String, second: String) = stringResource(R.string.current_book_summary, first, second)

/** The whole module opens the book. With the height for it, the book has its full form. */
@Composable
private fun Book(
    book: KoreaderBook,
    colorPolicy: ColorPolicy,
    position: ContentPosition,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) = BoxWithConstraints(
    modifier
        .combinedClickable(
            onClickLabel = stringResource(R.string.open_in_koreader),
            role = Role.Button,
            onLongClickLabel = stringResource(R.string.open_menu),
            // The book fills much of the page, whose long press it must not take.
            onLongClick = LocalPressMenu.current::open,
            onClick = onOpen
        ).then(if (wideForm) Modifier else Modifier.aroundBook())
) {
    when {
        hasRoomForSlat() -> BookSlat(book, colorPolicy, position)
        hasRoomForWideBook() -> WideBook(book, colorPolicy, position)
        wideForm -> BoxWithConstraints(Modifier.aroundBook()) { CompactBook(book, colorPolicy, position) }
        !modulesAreSlats && hasRoomForFullForm() -> FullBook(book, colorPolicy, position)
        else -> CompactBook(book, colorPolicy, position)
    }
}

/** Whether the theme has the wide form, which goes to the edges of its place. The others have space around them. */
private val wideForm: Boolean
    @Composable @ReadOnlyComposable
    get() = progressIsWide && !modulesAreSlats

@Composable
private fun Modifier.aroundBook() = padding(vertical = BreuTheme.spacing.small)

@Composable
private fun BoxWithConstraintsScope.hasRoomForFullForm() =
    maxHeight >= FullHeight * BreuTheme.textScale && maxWidth >= FullWidth

/** The cover, with the progress and the button beside it, and the texts below them at the whole width. */
@Composable
private fun BoxWithConstraintsScope.FullBook(book: KoreaderBook, colorPolicy: ColorPolicy, position: ContentPosition) {
    val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
    FullForm(
        title = title,
        details = detailsOf(book, subtitle),
        position = position,
        cover = { modifier ->
            if (book.cover == null) {
                BreuCover(null, modifier.width(FullCoverWidth))
            } else {
                Box(modifier.widthIn(max = FullCoverWidth), contentAlignment = Alignment.BottomStart) {
                    BreuCover(book.cover, colorPolicy = colorPolicy)
                }
            }
        }
    ) {
        (book.progress as? BookProgress.Known)?.let { LargeProgress(it) }
        BreuButtonLabel(stringResource(R.string.continue_reading), large = true)
    }
}

@Composable
internal fun detailsOf(book: KoreaderBook, subtitle: String?): List<Detail> = listOfNotNull(
    subtitle?.let { Detail(it, SUBTITLE_LINES) },
    // Why there is no progress says more than the author, for whom there may be no room.
    problemOf(book.progress)?.let { Detail(it, PROBLEM_LINES) } ?: book.author?.let { Detail(it, lines = 1) }
)

/** A text below the title that has at most this many [lines]. */
internal data class Detail(val text: String, val lines: Int)

/**
 * The title gets smaller before it is cut, and then the [cover] gives it some of its height.
 *
 * @param beside what is at the right of the cover, down to its bottom.
 */
@Composable
private fun BoxWithConstraintsScope.FullForm(
    title: String,
    details: List<Detail>,
    position: ContentPosition,
    cover: @Composable (Modifier) -> Unit,
    beside: @Composable () -> Unit
) {
    val measurer = rememberTextMeasurer()
    val styles = BreuTheme.typography
    val spacing = BreuTheme.spacing
    val density = LocalDensity.current
    val outside = fullProgressIsOutside
    val lowestCover = lowestCover(outside, spacing, BreuTheme.themeSpacing)
    val fit = remember(title, details, constraints, density, styles, spacing, lowestCover) {
        with(density) {
            measurer.fitTitle(
                title,
                styles,
                constraints.maxWidth,
                room = constraints.maxHeight - spacing.small.roundToPx() -
                    measurer.heightOf(details, styles, constraints.maxWidth),
                FullCoverHeight.roundToPx(),
                lowestCover.roundToPx()
            )
        }
    }
    Column(Modifier.inPlaceFor(position), horizontalAlignment = position.alignment) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
            verticalAlignment = Alignment.Bottom
        ) {
            cover(Modifier.height(with(density) { fit.coverHeight.toDp() }))
            Column(verticalArrangement = Arrangement.spacedBy(gapBesideCover(outside, spacing))) { beside() }
        }
        Text(
            text = title,
            style = fit.style,
            textAlign = position.textAlign,
            overflow = TextOverflow.Ellipsis,
            // The fonts have empty space around each text, which is most of what separates them.
            modifier = Modifier.padding(top = spacing.small).weight(1f, fill = false)
        )
        details.forEach { SmallText(it.text, maxLines = it.lines, textAlign = position.textAlign) }
    }
}

/** Between the progress and the button beside the cover. */
private fun gapBesideCover(progressIsOutside: Boolean, spacing: Spacing): Dp =
    if (progressIsOutside) spacing.medium else spacing.small

/** The least that a long title leaves of the cover, as tall as what is beside it. */
internal fun lowestCover(progressIsOutside: Boolean, spacing: Spacing, theme: Spacing): Dp {
    val looser = gapBesideCover(progressIsOutside, spacing) - gapBesideCover(progressIsOutside, theme)
    return (if (progressIsOutside) LowestCover else LowestCoverBesideDrawing) + looser.coerceAtLeast(0.dp)
}

/** Of the [details] below the title, in pixels. */
internal fun TextMeasurer.heightOf(details: List<Detail>, styles: BreuTypography, width: Int): Int = details.sumOf {
    measure(
        text = it.text,
        style = styles.bodySmall,
        overflow = TextOverflow.Ellipsis,
        maxLines = it.lines,
        constraints = Constraints(maxWidth = width)
    ).size.height
}

internal fun TextMeasurer.heightOfTitle(title: String, style: TextStyle, width: Int): Int =
    measure(title, style, constraints = Constraints(maxWidth = width)).size.height

internal class FullFit(val style: TextStyle, val coverHeight: Int)

/**
 * The largest title, down to that of an article, that leaves the cover [tallest]. When there is none, the cover gives
 * height to the title of an article, and only a title that is still too long gets smaller than that.
 */
internal fun TextMeasurer.fitTitle(
    title: String,
    styles: BreuTypography,
    width: Int,
    room: Int,
    tallest: Int,
    lowest: Int
): FullFit {
    val large = styles.bookTitle
    val fits = generateSequence(large.fontSize.value) { it - 1 }
        .takeWhile { it >= styles.listTitle.fontSize.value }
        .map { size ->
            val style = large.copy(fontSize = size.sp, lineHeight = large.lineHeight * (size / large.fontSize.value))
            val layout = measure(title, style, constraints = Constraints(maxWidth = width))
            FullFit(style, coverHeight = room - layout.size.height) to
                (layout.multiParagraph.minIntrinsicWidth <= width)
        }
        .filter { (_, wholeWords) -> wholeWords }
        .map { (fit, _) -> fit }
        .toList()
    val article = styles.articleTitle.fontSize.value
    val best = fits.firstOrNull { it.style.fontSize.value >= article && it.coverHeight >= tallest }
        ?: fits.firstOrNull { it.style.fontSize.value <= article && it.coverHeight >= lowest }
        ?: fits.lastOrNull()
        ?: FullFit(styles.listTitle, coverHeight = lowest)
    return FullFit(best.style, best.coverHeight.coerceIn(lowest, tallest))
}

/** For a [Text] with a short text on screen, whose [whole] one screen readers still say. */
internal fun Modifier.spokenAs(whole: String) = semantics { text = AnnotatedString(whole) }

/** The part after the first colon is the subtitle. */
internal fun String.splitTitle(): Pair<String, String?> {
    val title = substringBefore(':').trim()
    val subtitle = substringAfter(':', missingDelimiterValue = "").trim()
    return if (title.isEmpty() || subtitle.isEmpty()) this to null else title to subtitle
}

/** The percentage as a large number, with the drawing above it unless the theme draws that outside the module. */
@Composable
private fun LargeProgress(progress: BookProgress.Known) {
    val short = shortProgressText(progress) ?: return
    val spoken = progressText(progress).orEmpty()
    Column {
        BookProgressDrawing(progress, ProgressSize.Full, Modifier.heightIn(max = HighestDrawing))
        BreuNumber(short, spoken)
        val percentage = progress.fraction != null && progress.status == BookStatus.OnHold
        // What is read aloud for the number already says it.
        if (percentage) SmallText(stringResource(R.string.book_on_hold), Modifier.clearAndSetSemantics {})
    }
}

/** The cover is as tall as the module, up to a limit, and the text beside it is as tall as the cover. */
@Composable
private fun BoxWithConstraintsScope.CompactBook(
    book: KoreaderBook,
    colorPolicy: ColorPolicy,
    position: ContentPosition
) {
    // With other spaces the cover stays as it is, so that the texts keep their width.
    val aroundLess = (BreuTheme.themeSpacing.small - BreuTheme.spacing.small).coerceAtLeast(0.dp) * 2
    val height = maxHeight - compactGaps(BreuTheme.spacing, BreuTheme.themeSpacing) - aroundLess
    val coverSize = book.cover?.let { coverSize(it.width / it.height.toFloat(), height) }
    // A long line about the progress needs the place of the author when there are only a few lines.
    val compact = height < CompactHeight * BreuTheme.textScale
    val explained = book.progress == BookProgress.InCentralFolder || book.progress == BookProgress.Unreadable
    val author = book.author?.takeUnless { compact && explained }
    val authorLines = if (compact) 1 else 2
    val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
    val width = maxWidth - (coverSize?.let { it.width + BreuTheme.themeSpacing.medium } ?: 0.dp)
    val shownSubtitle = subtitle?.takeIf {
        hasRoomFor(it, title, author, authorLines, progressLine(book.progress), compact, width)
    }
    Row(Modifier.inPlaceFor(position), horizontalArrangement = position.spacedBy(BreuTheme.themeSpacing.medium)) {
        if (book.cover != null && coverSize != null) {
            BreuCover(book.cover, Modifier.width(coverSize.width), colorPolicy)
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = position == ContentPosition.Left)
                .heightIn(min = coverSize?.height ?: 0.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = position.alignment
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall),
                horizontalAlignment = position.alignment
            ) {
                // Takes the height that the rest leaves.
                val spoken = if (subtitle != null && shownSubtitle == null) Modifier.spokenAs(book.title) else Modifier
                Title(title, Modifier.weight(1f, fill = false).then(spoken), position.textAlign)
                shownSubtitle?.let { SmallText(it, maxLines = SUBTITLE_LINES, textAlign = position.textAlign) }
                author?.let { SmallText(it, maxLines = authorLines, textAlign = position.textAlign) }
            }
            Progress(book.progress, compact, position)
        }
    }
}

/** What [spacing] adds between the texts of a [CompactBook], at most. */
internal fun compactGaps(spacing: Spacing, theme: Spacing): Dp =
    (spacing.small - theme.small + (spacing.extraSmall - theme.extraSmall) * COMPACT_GAPS).coerceAtLeast(0.dp)

/** Why there is no progress to show, or null when nothing is wrong. */
@Composable
internal fun problemOf(progress: BookProgress): String? = when (progress) {
    BookProgress.InCentralFolder -> stringResource(R.string.progress_in_central_folder)
    BookProgress.Unreadable -> stringResource(R.string.progress_unreadable)
    is BookProgress.Known, BookProgress.NotSaved -> null
}

/** What is written below the author, or null when nothing is. */
@Composable
private fun progressLine(progress: BookProgress): String? = when (progress) {
    is BookProgress.Known -> progressText(progress)
    else -> problemOf(progress)
}

/** Whether the whole [subtitle] fits in the compact form without taking anything from the other texts. */
@Composable
private fun BoxWithConstraintsScope.hasRoomFor(
    subtitle: String,
    title: String,
    author: String?,
    authorLines: Int,
    progress: String?,
    compact: Boolean,
    width: Dp
): Boolean {
    val measurer = rememberTextMeasurer()
    val styles = BreuTheme.typography
    val spacing = BreuTheme.spacing
    val density = LocalDensity.current
    val drawing = if (fullProgressIsOutside || compact) 0.dp else HighestDrawing + spacing.extraSmall
    return remember(subtitle, title, author, progress, constraints, width, density, styles, spacing, drawing) {
        with(density) {
            val measure = { text: String, style: TextStyle, lines: Int ->
                measurer.measure(text, style, maxLines = lines, constraints = Constraints(maxWidth = width.roundToPx()))
            }
            val titleLayout = measure(title, styles.bookTitle, TITLE_LINES)
            val subtitleLayout = measure(subtitle, styles.bodySmall, SUBTITLE_LINES)
            val whole = listOf(titleLayout, subtitleLayout).none { it.hasVisualOverflow } &&
                titleLayout.multiParagraph.minIntrinsicWidth <= width.toPx()
            val authorHeight = author
                ?.let { measure(it, styles.bodySmall, authorLines).size.height + spacing.extraSmall.roundToPx() } ?: 0
            val progressHeight = progress
                ?.let { measure(it, styles.bodySmall, Int.MAX_VALUE).size.height + spacing.small.roundToPx() } ?: 0
            val needed = titleLayout.size.height + spacing.extraSmall.roundToPx() + subtitleLayout.size.height +
                authorHeight + progressHeight + drawing.roundToPx()
            whole && needed <= constraints.maxHeight
        }
    }
}

/** The place of the book before there can be one. While only the folders are missing, all of it chooses them. */
@Composable
private fun NoBookYet(koreaderInstalled: Boolean, position: ContentPosition, modifier: Modifier = Modifier) =
    BoxWithConstraints(
        if (koreaderInstalled) {
            modifier.combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.open_menu),
                onLongClick = LocalPressMenu.current::open,
                onClick = LocalStartSetup.current
            )
        } else {
            modifier
        }.then(if (wideForm) Modifier else Modifier.aroundBook())
    ) {
        if (hasRoomForSlat()) {
            NoBookSlat(koreaderInstalled, position)
            return@BoxWithConstraints
        }
        if (hasRoomForWideBook()) {
            NoWideBook(koreaderInstalled, position)
            return@BoxWithConstraints
        }
        if (wideForm) {
            BoxWithConstraints(Modifier.aroundBook()) { LowNoBook(koreaderInstalled, position) }
            return@BoxWithConstraints
        }
        if (!modulesAreSlats && hasRoomForFullForm()) {
            FullForm(
                title = stringResource(R.string.no_book_yet),
                details = if (koreaderInstalled) {
                    emptyList()
                } else {
                    listOf(Detail(stringResource(R.string.koreader_missing), PROBLEM_LINES))
                },
                position = position,
                cover = { BreuCover(null, it.width(FullCoverWidth)) }
            ) {
                if (koreaderInstalled) BreuButtonLabel(stringResource(R.string.choose_reading_folders), large = true)
            }
            return@BoxWithConstraints
        }
        LowNoBook(koreaderInstalled, position)
    }

@Composable
private fun BoxWithConstraintsScope.LowNoBook(koreaderInstalled: Boolean, position: ContentPosition) {
    val coverSize = coverSize(CoverWidth / CoverHeight, maxHeight)
    Row(Modifier.inPlaceFor(position), horizontalArrangement = position.spacedBy(BreuTheme.themeSpacing.medium)) {
        BreuCover(null, Modifier.size(coverSize))
        Column(
            modifier = Modifier
                .weight(1f, fill = position == ContentPosition.Left)
                .heightIn(min = coverSize.height),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = position.alignment
        ) {
            Title(stringResource(R.string.no_book_yet), Modifier.weight(1f, fill = false), position.textAlign)
            if (koreaderInstalled) {
                BreuButtonLabel(stringResource(R.string.choose_reading_folders))
            } else {
                SmallText(stringResource(R.string.koreader_missing), textAlign = position.textAlign)
            }
        }
    }
}

/** The largest size for a cover of this shape that leaves room for the text, which with large text needs more. */
@Composable
private fun BoxWithConstraintsScope.coverSize(widthToHeight: Float, height: Dp): DpSize {
    val textWidth = TextWidth * BreuTheme.textScale
    val width = minOf(
        (maxWidth - BreuTheme.themeSpacing.medium - textWidth).coerceIn(BreuTheme.themeSpacing.extraLarge, CoverWidth),
        minOf(height, CoverHeight) * widthToHeight
    )
    return DpSize(width, width / widthToHeight)
}

@Composable
internal fun Title(title: String, modifier: Modifier, textAlign: TextAlign = TextAlign.Unspecified) {
    val large = BreuTheme.typography.bookTitle
    val small = BreuTheme.typography.articleTitle
    val least = small.fontSize / BreuTheme.textScale.coerceAtLeast(1f)
    Text(
        text = title,
        textAlign = textAlign,
        style = large.withProportionalLines(),
        maxLines = TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        autoSize = remember(large, small, least) { WholeTitle(large.fontSize, small.fontSize, least) },
        modifier = modifier
    )
}

/**
 * The [large] size when it shows the whole title without breaking a word, or else the [small] one. When that one does not
 * show it either, large text gets smaller, down to the [least] size, which is about the one of usual text.
 */
private data class WholeTitle(val large: TextUnit, val small: TextUnit, val least: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun showsWords(size: TextUnit, whole: Boolean): Boolean {
            val layout = performLayout(constraints, text, size)
            return !(whole && layout.hasVisualOverflow) &&
                layout.multiParagraph.minIntrinsicWidth <= constraints.maxWidth
        }
        if (showsWords(large, whole = true)) return large
        if (least == small) return small
        val sizes = generateSequence(small.value) { it - 1 }.takeWhile { it > least.value }.map { it.sp } + least
        // A title that is too long in every size is shortened in the first one that breaks no word.
        return sizes.find { showsWords(it, whole = true) } ?: sizes.find { showsWords(it, whole = false) } ?: least
    }
}

@Composable
private fun Progress(progress: BookProgress, compact: Boolean, position: ContentPosition) = when (progress) {
    is BookProgress.Known -> KnownProgress(progress, compact, position, Modifier.padding(top = BreuTheme.spacing.small))

    // Nothing is wrong: the book was just opened for the first time.
    BookProgress.NotSaved -> Unit

    BookProgress.InCentralFolder -> Explanation(R.string.progress_in_central_folder, position)

    BookProgress.Unreadable -> Explanation(R.string.progress_unreadable, position)
}

@Composable
private fun Explanation(@StringRes text: Int, position: ContentPosition) =
    SmallText(stringResource(text), Modifier.padding(top = BreuTheme.spacing.small), textAlign = position.textAlign)

/**
 * The drawing has the text below it, or beside it when [compact], which leaves the title one more line. Only the text
 * takes room when the theme draws the progress outside the module.
 */
@Composable
private fun KnownProgress(
    progress: BookProgress.Known,
    compact: Boolean,
    position: ContentPosition,
    modifier: Modifier
) {
    val text = progressText(progress)
    if (fullProgressIsOutside) {
        Box(if (text == null) Modifier else modifier) {
            BookProgressDrawing(progress, ProgressSize.Full)
            text?.let { SmallText(it) }
        }
    } else if (compact) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // No taller than a line of text, so that the title keeps its room.
            val line = with(LocalDensity.current) { BreuTheme.typography.bodySmall.lineHeight.toDp() }
            BookProgressDrawing(progress, ProgressSize.Full, Modifier.weight(1f).heightIn(max = line))
            text?.let { SmallText(it) }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall),
            horizontalAlignment = position.alignment
        ) {
            BookProgressDrawing(progress, ProgressSize.Full, Modifier.heightIn(max = HighestDrawing))
            text?.let { SmallText(it) }
        }
    }
}

/** The cover of the full form. */
private val FullCoverWidth = 104.dp
internal val FullCoverHeight = 156.dp

/** As tall as what is beside it, for [lowestCover]. */
private val LowestCover = 124.dp
private val LowestCoverBesideDrawing = 138.dp
private val HighestDrawing = 24.dp

/** From this size on, the height in text of the usual size, the book has its full form. */
internal val FullHeight = 216.dp
internal val FullWidth = 260.dp
private const val SUBTITLE_LINES = 2
internal const val PROBLEM_LINES = 3

/** The gaps between the texts of a [CompactBook], in the form with the most of them. */
private const val COMPACT_GAPS = 4

/** On a phone with three pixels per dp, exactly the largest size that the book cache keeps. */
private val CoverWidth = 160.dp
private val CoverHeight = 240.dp

/** What the text beside a cover needs at least, in text of the usual size. */
private val TextWidth = 120.dp

/** Below this height, in text of the usual size, there is one line for the author, or none. */
private val CompactHeight = 120.dp
internal const val TITLE_LINES = 4
