package dev.migpbor.breu.modules.reading

import androidx.annotation.StringRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalStartSetup
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.ui.theme.BreuButtonLabel
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.coverOutline
import dev.migpbor.breu.ui.theme.fullProgressIsOutside
import dev.migpbor.breu.ui.theme.textScale

/** The book that KOReader opened last. A tap opens it there, where the reader left it. */
class CurrentBookModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = "current_book"
    override val name = R.string.current_book
    override val description = R.string.current_book_description
    override val settings = listOf(coverColor)
    override val sizes = ModuleSizes(minimum = ModuleSize(2), default = ModuleSize(3))
    override val asksToStartOpen = true

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

    private val states = LastKnown(readingStates(koreader, folders, books.current))
    private val summaries = LastKnown(readingStates(koreader, folders, books.currentSummary))

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = ReadingContent(
        states = states,
        koreader = koreader,
        nothingText = R.string.no_current_book,
        unreadableText = R.string.current_book_unreadable,
        modifier = modifier,
        notReady = { koreaderInstalled -> NoBookYet(koreaderInstalled, modifier) }
    ) { book, onOpen ->
        Book(
            book = book,
            colorPolicy = coverPolicy(inColor = settings[coverColor]),
            onOpen = { onOpen(book) },
            modifier = modifier
        )
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = readingSummary(
        states = summaries,
        nothingText = R.string.no_current_book,
        unreadableText = R.string.current_book_unreadable
    ) { book ->
        when (val progress = book.progress) {
            // Before the title, because the end of a line that is too long is not shown.
            is BookProgress.Known -> progressText(progress)?.let { joined(it, book.title) } ?: book.title

            BookProgress.NotSaved -> book.title

            BookProgress.InCentralFolder ->
                joined(book.title, stringResource(R.string.progress_in_central_folder))

            BookProgress.Unreadable -> joined(book.title, stringResource(R.string.progress_unreadable))
        }
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.cover_color, default = true, batteryImpact = true)
    }
}

@Composable
private fun joined(first: String, second: String) = stringResource(R.string.current_book_summary, first, second)

/** The cover is as tall as the module, up to a limit, and the text beside it is as tall as the cover. */
@Composable
private fun Book(book: KoreaderBook, colorPolicy: ColorPolicy, onOpen: () -> Unit, modifier: Modifier = Modifier) =
    BoxWithConstraints(
        modifier
            .combinedClickable(
                onClickLabel = stringResource(R.string.open_in_koreader),
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.open_menu),
                // The book fills much of the page, whose long press it must not take.
                onLongClick = LocalPressMenu.current::open,
                onClick = onOpen
            ).padding(vertical = BreuTheme.spacing.small)
    ) {
        val coverSize = book.cover?.let { coverSize(it.width / it.height.toFloat()) }
        // A long line about the progress needs the place of the author when there are only a few lines.
        val compact = maxHeight < CompactHeight * LocalDensity.current.textScale()
        val explained = book.progress == BookProgress.InCentralFolder || book.progress == BookProgress.Unreadable
        Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
            if (book.cover != null && coverSize != null) {
                CoverImage(book.cover, colorPolicy, Modifier.width(coverSize.width))
            }
            Column(
                modifier = Modifier.weight(1f).heightIn(min = coverSize?.height ?: 0.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)
                ) {
                    // Takes the height that the rest leaves.
                    Title(book.title, Modifier.weight(1f, fill = false))
                    book.author?.takeUnless {
                        compact && explained
                    }?.let { SmallText(it, maxLines = if (compact) 1 else 2) }
                }
                Progress(book.progress, compact)
            }
        }
    }

/** The place of the book before there can be one. While only the folders are missing, all of it chooses them. */
@Composable
private fun NoBookYet(koreaderInstalled: Boolean, modifier: Modifier = Modifier) = BoxWithConstraints(
    if (koreaderInstalled) {
        modifier.combinedClickable(
            role = Role.Button,
            onLongClickLabel = stringResource(R.string.open_menu),
            onLongClick = LocalPressMenu.current::open,
            onClick = LocalStartSetup.current
        )
    } else {
        modifier
    }.padding(vertical = BreuTheme.spacing.small)
) {
    val coverSize = coverSize(CoverWidth / CoverHeight)
    Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
        Box(Modifier.size(coverSize).coverOutline())
        Column(
            modifier = Modifier.weight(1f).heightIn(min = coverSize.height),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Title(stringResource(R.string.no_book_yet), Modifier.weight(1f, fill = false))
            if (koreaderInstalled) {
                BreuButtonLabel(stringResource(R.string.choose_reading_folders))
            } else {
                SmallText(stringResource(R.string.koreader_missing))
            }
        }
    }
}

/** The largest size for a cover of this shape that leaves room for the text, which with large text needs more. */
@Composable
private fun BoxWithConstraintsScope.coverSize(widthToHeight: Float): DpSize {
    val textWidth = TextWidth * LocalDensity.current.textScale()
    val width = minOf(
        (maxWidth - BreuTheme.spacing.medium - textWidth).coerceIn(BreuTheme.spacing.extraLarge, CoverWidth),
        minOf(maxHeight, CoverHeight) * widthToHeight
    )
    return DpSize(width, width / widthToHeight)
}

@Composable
private fun Title(title: String, modifier: Modifier) {
    val large = BreuTheme.typography.bookTitle
    val small = BreuTheme.typography.articleTitle
    Text(
        text = title,
        // In proportion to the letters, because their size may change.
        style = large.copy(lineHeight = (large.lineHeight.value / large.fontSize.value).em),
        maxLines = TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        autoSize = remember(large, small) { WholeTitle(large.fontSize, small.fontSize) },
        modifier = modifier
    )
}

/** The [large] size when it shows the whole title without breaking a word, or else the [small] one. */
private data class WholeTitle(val large: TextUnit, val small: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val layout = performLayout(constraints, text, large)
        val fits = !layout.hasVisualOverflow && layout.multiParagraph.minIntrinsicWidth <= constraints.maxWidth
        return if (fits) large else small
    }
}

@Composable
private fun Progress(progress: BookProgress, compact: Boolean) = when (progress) {
    is BookProgress.Known -> KnownProgress(progress, compact, Modifier.padding(top = BreuTheme.spacing.small))

    // Nothing is wrong: the book was just opened for the first time.
    BookProgress.NotSaved -> Unit

    BookProgress.InCentralFolder -> Explanation(R.string.progress_in_central_folder)

    BookProgress.Unreadable -> Explanation(R.string.progress_unreadable)
}

@Composable
private fun Explanation(@StringRes text: Int) =
    SmallText(stringResource(text), Modifier.padding(top = BreuTheme.spacing.small))

/**
 * The drawing has the text below it, or beside it when [compact], which leaves the title one more line. Only the text
 * takes room when the theme draws the progress outside the module.
 */
@Composable
private fun KnownProgress(progress: BookProgress.Known, compact: Boolean, modifier: Modifier) {
    val text = progressText(progress)
    if (fullProgressIsOutside) {
        Box(if (text == null) Modifier else modifier) {
            BookProgressDrawing(progress, ProgressSize.Full)
            text?.let { SmallText(it) }
        }
    } else if (compact) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // No taller than a line of text, so that the title keeps its room.
            val line = with(LocalDensity.current) { BreuTheme.typography.bodySmall.lineHeight.toDp() }
            BookProgressDrawing(progress, ProgressSize.Full, Modifier.weight(1f).heightIn(max = line))
            text?.let { SmallText(it) }
        }
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)) {
            BookProgressDrawing(progress, ProgressSize.Full)
            text?.let { SmallText(it) }
        }
    }
}

/** On a phone with three pixels per dp, exactly the largest size that the book cache keeps. */
private val CoverWidth = 160.dp
private val CoverHeight = 240.dp

/** What the text beside a cover needs at least, in text of the usual size. */
private val TextWidth = 120.dp

/** Below this height, in text of the usual size, there is one line for the author, or none. */
private val CompactHeight = 120.dp
private const val TITLE_LINES = 4
