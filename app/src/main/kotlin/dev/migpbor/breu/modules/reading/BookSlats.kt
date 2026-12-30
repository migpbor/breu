package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.core.nav.followsScroll
import dev.migpbor.breu.core.nav.rememberScrollFocus
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.library.LibraryBook
import dev.migpbor.breu.ui.theme.BreuCover
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuSlat
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ClosedSlatText
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.WideLine
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.insidePageEdges
import dev.migpbor.breu.ui.theme.lineBelow
import dev.migpbor.breu.ui.theme.textScale
import dev.migpbor.breu.ui.theme.toPageEdges

// The lists of books in a theme of slats, as in docs/design/persiana.

/**
 * The library with one line for each book, and the one in focus open. The name of a section is between two slats, in the
 * colors of the page.
 *
 * @param view each one starts at the top.
 */
@Composable
internal fun BookSlats(groups: List<BookGroup>, view: String, covers: Covers, onOpen: (LibraryBook) -> Unit) {
    val lines = remember(groups) { groups.lines() }
    val headings = remember(groups, lines) { lines.headingsOf(groups) }
    key(view) {
        val scroll = rememberLazyListState()
        val focus = rememberScrollFocus(scroll, headings)
        LazyColumn(
            modifier = Modifier.followsScroll(focus).toPageEdges(),
            state = scroll,
            contentPadding = PaddingValues(bottom = BreuTheme.spacing.medium)
        ) {
            groups.forEachIndexed { place, group ->
                val heading = group.heading as? BookHeading.Section
                if (heading != null) {
                    item(key = group.id, contentType = BookHeading::class) {
                        val space = BreuTheme.spacing
                        SectionHeading(
                            heading,
                            Modifier.lineBelow().insidePageEdges().padding(top = space.medium, bottom = space.small)
                        )
                    }
                }
                // Without the headings before it, which are never in focus.
                val first = lines[place] - if (heading == null) 0 else place
                itemsIndexed(group.books, key = { _, book -> group.keyOf(book) }) { index, book ->
                    val open = focus.isOn(first + index)
                    BreuSlat(open, Modifier.opensBook { onOpen(book) }) {
                        if (open) OpenBook(book, covers) else ClosedBook(book)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosedBook(book: LibraryBook) {
    val known = book.progress as? BookProgress.Known
    val note = noteOf(book.progress)
    val spoken = known?.let { progressText(it) } ?: note
    ClosedSlatText(
        line = WideLine(book.title, known?.let { shortProgressText(it) } ?: note),
        modifier = Modifier.semantics { text = AnnotatedString(listOfNotNull(book.title, spoken).joinToString()) }
    )
}

@Composable
private fun OpenBook(book: LibraryBook, covers: Covers) = Row(
    modifier = Modifier.padding(vertical = BreuTheme.spacing.medium),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
) {
    Cover(book, covers, titled = true, Modifier.size(width = OpenCoverHeight * COVER_RATIO, height = OpenCoverHeight))
    Column(
        modifier = Modifier.weight(1f).heightIn(min = OpenCoverHeight),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = book.title,
                style = BreuTheme.typography.bookTitle,
                modifier = Modifier.compactLines(BreuTheme.typography.bookTitle),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            book.author?.let { SmallText(it, maxLines = 1) }
        }
        val known = book.progress as? BookProgress.Known
        val note = noteOf(book.progress)
        val short = known?.let { shortProgressText(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
            if (short != null) {
                val spoken = progressText(known).orEmpty()
                Text(
                    text = short,
                    style = BreuTheme.typography.bookProgress,
                    modifier = Modifier
                        .alignByBaseline()
                        .compactLines(BreuTheme.typography.bookProgress)
                        .clearAndSetSemantics { text = AnnotatedString(spoken) }
                )
            }
            if (note != null && note != short) {
                // The number says it too.
                val quiet = if (short == null) Modifier else Modifier.clearAndSetSemantics {}
                SmallText(note, Modifier.alignByBaseline().then(quiet), maxLines = 1)
            }
        }
    }
}

/**
 * The recent books below the name of the module, as many as fit.
 *
 * @param covers how to show the covers, or null for only the texts, as the user chose.
 */
@Composable
internal fun RecentBooksSlat(
    books: List<KoreaderBook>,
    covers: ColorPolicy?,
    onOpen: (KoreaderBook) -> Unit,
    modifier: Modifier = Modifier
) = Column(modifier) {
    Text(
        text = stringResource(R.string.recent_books),
        style = BreuTheme.typography.sectionTitle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // The page already says the name of the open module.
        modifier = Modifier.clearAndSetSemantics {}.padding(vertical = BreuTheme.spacing.small)
    )
    if (books.haveProgressElsewhere()) {
        SmallText(
            stringResource(R.string.progress_in_central_folder),
            Modifier.padding(bottom = BreuTheme.spacing.small)
        )
    }
    WholeItems(books, key = { it.uri.toString() }) { book ->
        Column {
            BreuDivider()
            RecentBook(book, covers, Modifier.opens { onOpen(book) })
        }
    }
}

/** Of a [RecentBooksSlat], which is as tall as the books that it shows. */
@Composable
internal fun rememberRecentSlatHeight(books: List<KoreaderBook>, hasCovers: Boolean): HeightUse {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val type = BreuTheme.typography
    val theme = BreuTheme.themeSpacing
    val elsewhere = stringResource(R.string.progress_in_central_folder).takeIf { books.haveProgressElsewhere() }
    return remember(books.size, hasCovers, elsewhere, measurer, density, type, theme) {
        object : HeightUse {
            private fun tall(text: String, style: TextStyle, width: Int = Int.MAX_VALUE) =
                measurer.measure(text, style, constraints = Constraints(maxWidth = width)).size.height

            private fun above(width: Int, spacing: Spacing) = with(density) {
                tall("0", type.sectionTitle) + 2 * spacing.small.roundToPx() +
                    (elsewhere?.let { tall(it, type.bodySmall, width) + spacing.small.roundToPx() } ?: 0)
            }

            private fun each(spacing: Spacing) = with(density) {
                val texts = tall("0", type.articleTitle) + tall("0", type.bodySmall)
                val content = if (hasCovers) maxOf(texts, SmallCoverHeight.roundToPx()) else texts
                val least = recentBookHeight(hasCovers, textScale(), spacing.extraRow(theme)).roundToPx()
                maxOf(least, content + 2 * spacing.small.roundToPx()) + theme.line.roundToPx()
            }

            private fun shownIn(place: IntSize) =
                ((place.height - above(place.width, theme)) / each(theme)).coerceIn(1, books.size.coerceAtLeast(1))

            override fun least(place: IntSize, spacing: Spacing) =
                above(place.width, spacing) + shownIn(place) * each(spacing)

            override fun used(place: IntSize) = minOf(least(place, theme), place.height)
        }
    }
}

private fun recentBookHeight(hasCovers: Boolean, textScale: Float, extra: Dp): Dp =
    RecentBookHeight * (if (hasCovers) 1f else textScale) + extra

@Composable
private fun RecentBook(book: KoreaderBook, covers: ColorPolicy?, modifier: Modifier) = Row(
    modifier =
        modifier
            .fillMaxWidth()
            .heightIn(
                min = recentBookHeight(
                    hasCovers = covers != null,
                    textScale = LocalDensity.current.textScale(),
                    extra = BreuTheme.spacing.extraRow(BreuTheme.themeSpacing)
                )
            )
            .padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    if (covers != null) {
        Box(Modifier.size(SmallCoverHeight * COVER_RATIO, SmallCoverHeight), contentAlignment = Alignment.Center) {
            if (book.cover == null) {
                BreuCover(null, Modifier.matchParentSize())
            } else {
                BreuCover(book.cover, colorPolicy = covers)
            }
        }
    }
    Column(Modifier.weight(1f)) {
        val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
        Text(
            text = title,
            style = BreuTheme.typography.articleTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (subtitle == null) Modifier else Modifier.spokenAs(book.title)
        )
        val unreadable = stringResource(R.string.progress_unreadable).takeIf {
            book.progress == BookProgress.Unreadable
        }
        (unreadable ?: book.author)?.let { SmallText(it, maxLines = 1) }
    }
    val known = book.progress as? BookProgress.Known ?: return@Row
    val spoken = progressText(known).orEmpty()
    shortProgressText(known)?.let {
        Text(
            text = it,
            style = BreuTheme.typography.filter,
            modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) }
        )
    }
}

private val OpenCoverHeight = 114.dp
private val SmallCoverHeight = 54.dp
private val RecentBookHeight = 72.dp
