package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LastKnownByKey
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.coverOutline

/** The last books opened in KOReader, without the current one. A tap opens one there, where the reader left it. */
class RecentBooksModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = "recent_books"
    override val name = R.string.recent_books
    override val description = R.string.recent_books_description
    override val settings = listOf(style, count, coverColor)
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(9))

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

    /** A cover needs more height than a line. */
    override fun minimumRows(settings: ModuleSettings): Int =
        if (settings[style] == COVERS_ID) ROWS_WITH_COVERS else sizes.minimum.rows

    /** By how many books to read. */
    private val states = LastKnownByKey { count: Int -> readingStates(koreader, folders, books.recent(count)) }
    private val summaries =
        LastKnownByKey { count: Int -> readingStates(koreader, folders, books.recentSummary(count)) }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // Always a number, because only the ids of the options are valid.
        val shown = settings[count].toInt()
        ReadingContent(
            states = states[shown],
            koreader = koreader,
            nothingText = R.string.no_recent_books,
            unreadableText = R.string.recent_books_unreadable,
            modifier = modifier
        ) { recent, onOpen ->
            val covers = coverPolicy(inColor = settings[coverColor]).takeIf { settings[style] == COVERS_ID }
            Books(recent, covers, onOpen, modifier)
        }
    }

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val shown = settings[count].toInt()
        return readingSummary(
            states = summaries[shown],
            nothingText = R.string.no_recent_books,
            unreadableText = R.string.recent_books_unreadable
        ) { recent ->
            pluralStringResource(R.plurals.recent_books_summary, recent.count, recent.count, recent.latestTitle)
        }
    }

    companion object {
        private const val COMPACT_ID = "compact"
        private const val COVERS_ID = "covers"
        private const val ROWS_WITH_COVERS = 9

        /** Has battery impact because covers in color cost more on an OLED screen. */
        val style = Setting.Choice(
            key = "style",
            label = R.string.recent_books_style,
            default = COMPACT_ID,
            batteryImpact = true,
            options = listOf(
                Setting.Option(COMPACT_ID, R.string.recent_books_style_compact),
                Setting.Option(COVERS_ID, R.string.recent_books_style_covers)
            )
        )
        val count = Setting.Choice(
            key = "count",
            label = R.string.recent_books_count,
            default = "5",
            batteryImpact = false,
            options = listOf(
                Setting.Option("3", R.string.recent_books_count_3),
                Setting.Option("5", R.string.recent_books_count_5),
                Setting.Option("10", R.string.recent_books_count_10)
            )
        )

        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.covers_color, default = true, batteryImpact = true)
    }
}

/**
 * @param covers how to show the covers, or null for one line for each book. That is also all that fits in a low module.
 */
@Composable
private fun Books(
    books: List<KoreaderBook>,
    covers: ColorPolicy?,
    onOpen: (KoreaderBook) -> Unit,
    modifier: Modifier = Modifier
) = Column(modifier) {
    // Once for the whole list, because the reason is the same for every book.
    if (books.any { it.progress == BookProgress.InCentralFolder }) {
        SmallText(
            stringResource(R.string.progress_in_central_folder),
            Modifier.padding(vertical = BreuTheme.spacing.small)
        )
    }
    BoxWithConstraints {
        val key = { book: KoreaderBook -> book.uri.toString() }
        if (covers != null && maxHeight >= CoverHeight + BreuTheme.spacing.small * 2) {
            WholeItems(books, key) { book -> BookRow(book, covers, onOpen = { onOpen(book) }) }
        } else {
            val small = BreuTheme.typography.bodySmall.fontSize
            val twoLines = with(LocalDensity.current) { small.toDp() * TWO_LINES }
            val lowest = maxOf(LowestLine, twoLines)
            val shown = (maxHeight / lowest).toInt().coerceIn(1, books.size.coerceAtLeast(1))
            // In whole pixels, because rounding up would leave no room for the last book.
            val share = with(LocalDensity.current) { (constraints.maxHeight / shown).toDp() }
            val height = share.coerceIn(lowest, maxOf(lowest, LocalMinimumInteractiveComponentSize.current))
            WholeItems(books.take(shown), key) { book ->
                BookLine(book, onOpen = { onOpen(book) }, Modifier.height(height))
            }
        }
    }
}

/** The title and the percentage. The title is only smaller, and then in two lines, when it is too long for one. */
@Composable
private fun BookLine(book: KoreaderBook, onOpen: () -> Unit, modifier: Modifier) = Row(
    modifier = modifier.opens(onOpen).fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    LineTitle(book.title, Modifier.weight(1f))
    // Without the progress there is no room to say why. With covers there is.
    (book.progress as? BookProgress.Known)?.let { progress ->
        val spoken = progressText(progress).orEmpty()
        shortProgressText(progress)?.let {
            SmallText(it, Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) })
        }
    }
}

@Composable
private fun LineTitle(title: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = BreuTheme.typography
    val style = remember(title, typography, density, constraints) {
        measurer.fitLines(title, typography, constraints)
    }
    Text(text = title, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The largest size when the whole title is in one line, or else the largest of the small ones that shows all of it. */
private fun TextMeasurer.fitLines(title: String, styles: BreuTypography, constraints: Constraints): TextStyle {
    val large = styles.listTitle
    if (measure(title, large, softWrap = false).size.width <= constraints.maxWidth) return large
    val small = generateSequence(styles.bodySmall.fontSize.value) { it - 1 }
        .takeWhile { it >= styles.caption.fontSize.value }
        // In proportion to the letters, and low, so that two lines fit in the height of one row.
        .map { large.copy(fontSize = it.sp, lineHeight = LowLines) }
    return small.firstOrNull {
        val layout = measure(title, it, constraints = Constraints(maxWidth = constraints.maxWidth))
        layout.lineCount <= 2 && layout.size.height <= constraints.maxHeight
    } ?: small.first()
}

@Composable
private fun Modifier.opens(onOpen: () -> Unit) = combinedClickable(
    onClickLabel = stringResource(R.string.open_in_koreader),
    role = Role.Button,
    onLongClickLabel = stringResource(R.string.open_menu),
    // The books fill much of the page, whose long press they must not take.
    onLongClick = LocalPressMenu.current::open,
    onClick = onOpen
)

@Composable
private fun BookRow(book: KoreaderBook, colorPolicy: ColorPolicy, onOpen: () -> Unit) = Row(
    modifier =
        Modifier
            .fillMaxWidth()
            .opens(onOpen)
            .padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Cover(book.cover, colorPolicy)
    val known = book.progress as? BookProgress.Known
    // Beside a drawing, the gap below the title goes above the drawing, so that the row stays as tall as its cover.
    val belowTitle = if (known == null) BreuTheme.spacing.extraSmall else 0.dp
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(belowTitle)) {
        Text(
            text = book.title,
            style = BreuTheme.typography.articleTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)) {
            // On one line when both fit, so that a row is as tall as its cover and more books fit.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)
            ) {
                book.author?.let { SmallText(it, Modifier.padding(end = BreuTheme.spacing.small), maxLines = 1) }
                when (book.progress) {
                    is BookProgress.Known -> progressText(book.progress)?.let { SmallText(it) }

                    // The list says it once.
                    BookProgress.InCentralFolder -> Unit

                    // Nothing is wrong: KOReader saves it later.
                    BookProgress.NotSaved -> Unit

                    BookProgress.Unreadable -> SmallText(stringResource(R.string.progress_unreadable))
                }
            }
            known?.let { BookProgressDrawing(it, ProgressSize.Compact) }
        }
    }
}

/** Always takes the same space, so that the titles line up. A book without a cover has an empty outline. */
@Composable
private fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy) =
    Box(modifier = Modifier.size(width = CoverWidth, height = CoverHeight), contentAlignment = Alignment.Center) {
        if (cover == null) {
            Box(Modifier.matchParentSize().coverOutline())
        } else {
            CoverImage(cover, colorPolicy)
        }
    }

private val CoverWidth = 56.dp
private val CoverHeight = 84.dp

/** Of a book in one line, in text of the usual size. */
private val LowestLine = 36.dp

private val LowLines = 1.2.em

/** The height of two lines of a title, compared with the size of its font. */
private const val TWO_LINES = 2.5f
