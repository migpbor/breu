package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withStarted
import dev.migpbor.breu.R
import dev.migpbor.breu.core.nav.followsScroll
import dev.migpbor.breu.core.nav.rememberScrollFocus
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.library.LibraryBook
import dev.migpbor.breu.data.library.LibraryCover
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.TagFilter
import dev.migpbor.breu.ui.theme.BreuCoverInList
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuFilter
import dev.migpbor.breu.ui.theme.BreuSlatOfRow
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.CoverWork
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.filterGap
import dev.migpbor.breu.ui.theme.fitsLargeText
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.pageEdgesPadding
import dev.migpbor.breu.ui.theme.progressIsWide
import dev.migpbor.breu.ui.theme.textIsLarge
import dev.migpbor.breu.ui.theme.toPageEdges
import dev.migpbor.breu.ui.theme.withProportionalLines
import kotlin.math.roundToInt

/** Where the covers come from, whether they show color, and where a theme does what takes long. */
@Immutable
internal data class Covers(val source: LibrarySource, val colorPolicy: ColorPolicy, val work: CoverWork)

/**
 * @param filter null hides the button that organizes the books, when there is none.
 * @param onChangeView shows the books in the other view.
 */
@Composable
internal fun LibraryTitle(
    inList: Boolean,
    onChangeView: () -> Unit,
    filter: TagFilter?,
    onOrganize: () -> Unit,
    modifier: Modifier = Modifier
) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val title = stringResource(R.string.library)
    val style = BreuTheme.typography.moduleTitle
    Text(
        text = title,
        style = style,
        // In large text there may be no room for it beside the buttons.
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 4, maxFontSize = style.fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).padding(end = BreuTheme.spacing.small).semantics { heading() }
    )
    val buttonSize = LocalMinimumInteractiveComponentSize.current
    if (filter != null) {
        val texts = rememberTextMeasurer()
        val titleWidth = remember(texts, title, style) { texts.measure(title, style, maxLines = 1).size.width }
        val beside = with(LocalDensity.current) { (buttonSize + BreuTheme.spacing.small).roundToPx() }
        OrganizeButton(filter, widthBeside = titleWidth + beside, onClick = onOrganize)
    }
    val label = stringResource(if (inList) R.string.show_as_covers else R.string.show_as_list)
    Box(
        modifier =
            Modifier
                .size(buttonSize)
                .clickable(role = Role.Button, onClick = onChangeView)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.CenterEnd
    ) {
        Icon(
            painter = painterResource(if (inList) R.drawable.ic_view_covers else R.drawable.ic_view_list),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground
        )
    }
}

/** On two lines when large text needs it, because a row that scrolls would take the swipes of the page. */
@Composable
internal fun LibraryFilters(chosen: ReadingStage?, onChoose: (ReadingStage?) -> Unit) = FlowRow(
    modifier = Modifier.selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(filterGap)
) {
    BreuFilter(stringResource(R.string.library_all), chosen == null, onChoose = { onChoose(null) })
    ReadingStage.entries.forEach { stage ->
        BreuFilter(stringResource(stage.label), chosen == stage, onChoose = { onChoose(stage) })
    }
}

/** The name of a tag or of an author, and how many books are below it. */
@Composable
internal fun SectionHeading(heading: BookHeading.Section, modifier: Modifier = Modifier) = Row(
    modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
) {
    Text(
        text = heading.name ?: stringResource(heading.unnamed),
        style = BreuTheme.typography.sectionTitle,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).alignByBaseline()
    )
    SmallText(
        pluralStringResource(R.plurals.library_summary, heading.books, heading.books),
        Modifier.alignByBaseline(),
        maxLines = 1
    )
}

/** @param view each one starts at the top. */
@Composable
internal fun CoverGrid(groups: List<BookGroup>, view: String, covers: Covers, onOpen: (LibraryBook) -> Unit) =
    BoxWithConstraints {
        val narrowest = if (textIsLarge) NarrowestBookInLargeText else NarrowestBook
        val gap = BreuTheme.spacing.medium
        val columns = ((maxWidth + gap) / (narrowest + gap)).toInt().coerceAtLeast(2)
        val besideCover = with(LocalDensity.current) { besideCover.toPx() }
        val rows = remember(groups, columns) { groups.lines(columns) }
        val headings = remember(groups, rows) { rows.headingsOf(groups) }
        key(view) {
            val scroll = rememberLazyGridState()
            // Beside the covers, without the texts below them.
            val focus = rememberScrollFocus(scroll, rows.last(), headings) {
                ((it - besideCover) / COVER_RATIO).roundToInt()
            }
            val slats = modulesAreSlats
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                // The band of the row in focus is as wide as the screen.
                modifier = Modifier.followsScroll(focus).toPageEdges(),
                state = scroll,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
                contentPadding = pageEdgesPadding(top = if (slats) gap else 0.dp, bottom = gap)
            ) {
                groups.forEachIndexed { place, group ->
                    val heading = group.heading as? BookHeading.Section
                    if (heading != null) {
                        item(key = group.id, span = { GridItemSpan(maxLineSpan) }, contentType = BookHeading::class) {
                            // With the gap above it.
                            SectionHeading(
                                heading,
                                Modifier.padding(top = if (place == 0) 0.dp else BreuTheme.spacing.extraSmall)
                            )
                        }
                    }
                    itemsIndexed(group.books, key = { _, book -> group.keyOf(book) }) { index, book ->
                        val opens = Modifier.opensBook { onOpen(book) }
                        if (!slats) return@itemsIndexed BookInGrid(book, covers, opens)
                        val row = rows[place] + (if (heading == null) 0 else 1) + index / columns
                        BreuSlatOfRow(
                            // The headings up to this one are never in focus.
                            open = focus.isOn(if (heading == null) row else row - place - 1),
                            isFirst = index % columns == 0,
                            space = gap / 2,
                            height = { scroll.heightOfRow(row) }
                        ) { BookInGrid(book, covers, opens) }
                    }
                }
            }
        }
    }

/** The lines with a heading, among the lines where the [groups] begin. */
internal fun List<Int>.headingsOf(groups: List<BookGroup>): List<Int> =
    groups.indices.filter { groups[it].heading != null }.map(::get)

/** The tallest item gives the height of a row. Read while drawing. */
private fun LazyGridState.heightOfRow(row: Int): Int =
    layoutInfo.visibleItemsInfo.filter { it.row == row }.maxOfOrNull { it.size.height } ?: 0

@Composable
private fun BookInGrid(book: LibraryBook, covers: Covers, modifier: Modifier) {
    val progressBelow = progressIsWide
    val gap = if (progressBelow) BreuTheme.spacing.small else BreuTheme.spacing.extraSmall
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        val known = book.progress as? BookProgress.Known
        Box {
            Cover(
                book,
                covers,
                titled = true,
                Modifier.padding(start = besideCover).fillMaxWidth().aspectRatio(COVER_RATIO)
            )
            if (known != null && !progressBelow) {
                Box(Modifier.matchParentSize()) { BookProgressDrawing(known, ProgressSize.Beside) }
            }
        }
        if (known != null && progressBelow) BookProgressDrawing(known, ProgressSize.Compact)
        val colors = MaterialTheme.colorScheme
        val stage = book.progress.stage
        Column(Modifier.padding(start = besideCover)) {
            val spoken = known?.let { progressText(it) }
            val (title, subtitle) = remember(book.title) { book.title.splitTitle() }
            val small = BreuTheme.typography.bodySmall
            val style = if (textIsLarge) small.withProportionalLines() else small
            Text(
                text = title,
                style = style,
                color = if (stage == ReadingStage.Reading) colors.onBackground else colors.onSurfaceVariant,
                // A column is as wide with large text, which needs more lines, and no word is broken.
                maxLines = if (textIsLarge) LINES_IN_LARGE_TEXT else 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = fitsLargeText(small, mayShorten = true),
                // A column has no room for the subtitle.
                modifier = if (subtitle == null) Modifier else Modifier.spokenAs(book.title)
            )
            // The drawing shows the rest, which only screen readers need in words.
            val note = noteOf(book.progress)
            when {
                note != null -> Caption(note, spoken ?: note)
                spoken != null -> Box(Modifier.semantics { text = AnnotatedString(spoken) })
            }
        }
    }
}

/** What is unusual about the progress. */
@Composable
internal fun noteOf(progress: BookProgress): String? = when {
    progress == BookProgress.Unreadable -> stringResource(R.string.library_progress_unreadable)

    progress is BookProgress.Known && progress.stage == ReadingStage.Reading && progress.status == BookStatus.OnHold ->
        stringResource(R.string.book_on_hold)

    else -> null
}

@Composable
private fun Caption(text: String, spoken: String, align: TextAlign = TextAlign.Start) = Text(
    text = text,
    style = BreuTheme.typography.caption,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = align,
    modifier = Modifier.clearAndSetSemantics { this.text = AnnotatedString(spoken) }
)

/** @param view each one starts at the top. */
@Composable
internal fun BookList(groups: List<BookGroup>, view: String, covers: Covers, onOpen: (LibraryBook) -> Unit) {
    val headings = remember(groups) { groups.lines().headingsOf(groups) }
    key(view) {
        val scroll = rememberLazyListState()
        LazyColumn(
            modifier = Modifier.followsScroll(rememberScrollFocus(scroll, headings)),
            state = scroll,
            contentPadding = PaddingValues(bottom = BreuTheme.spacing.medium)
        ) {
            groups.forEachIndexed { place, group ->
                group.heading?.let { heading ->
                    item(key = group.id, contentType = BookHeading::class) {
                        val space = BreuTheme.spacing
                        when (heading) {
                            is BookHeading.Stage -> SmallText(
                                stringResource(heading.stage.label),
                                Modifier
                                    .semantics { heading() }
                                    .padding(top = if (place == 0) space.small else space.large, bottom = space.small)
                            )

                            is BookHeading.Section -> SectionHeading(
                                heading,
                                Modifier.padding(top = if (place == 0) 0.dp else space.large, bottom = space.small)
                            )
                        }
                    }
                }
                items(group.books, key = group::keyOf) { book ->
                    Column {
                        BreuDivider()
                        BookInList(book, covers, Modifier.opensBook { onOpen(book) })
                    }
                }
            }
        }
    }
}

@Composable
private fun BookInList(book: LibraryBook, covers: Covers, modifier: Modifier) = Row(
    modifier = modifier.fillMaxWidth().padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    val known = book.progress as? BookProgress.Known
    val note = noteOf(book.progress)
    // Large words do not fit beside the title.
    val noteBelow = textIsLarge
    Cover(book, covers, titled = false, Modifier.size(width = ListCoverWidth, height = ListCoverWidth / COVER_RATIO))
    Column(Modifier.weight(1f)) {
        Text(
            text = book.title,
            style = BreuTheme.typography.listTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        book.author?.let { SmallText(it, maxLines = 1) }
        if (noteBelow && note != null) {
            // The number beside it says the note too.
            if (known == null) Caption(note, note) else Box(Modifier.clearAndSetSemantics {}) { Caption(note, note) }
        }
    }
    if (known == null && (note == null || noteBelow)) return@Row
    val spoken = known?.let { progressText(it) } ?: note.orEmpty()
    Column(horizontalAlignment = Alignment.End) {
        val short = known?.let { shortProgressText(it) }
        // The number says it all when there is one.
        short?.let {
            Text(
                text = it,
                style = BreuTheme.typography.filter,
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) }
            )
        }
        if (note != null && note != short && !noteBelow) {
            Box(Modifier.width(NoteWidth), contentAlignment = Alignment.CenterEnd) {
                if (short == null) {
                    Caption(note, spoken, TextAlign.End)
                } else {
                    Box(Modifier.clearAndSetSemantics {}) { Caption(note, spoken, TextAlign.End) }
                }
            }
        }
    }
}

/**
 * Fills its place, cut at the sides when it has another shape, so that all covers line up. While it is read the place is
 * plain.
 *
 * @param titled whether a book without a cover has its title there.
 */
@Composable
internal fun Cover(book: LibraryBook, covers: Covers, titled: Boolean, modifier: Modifier) {
    val cover = book.cover
    BreuCoverInList(
        cover = if (cover is LibraryCover.Saved) coverImage(cover, covers.source) else null,
        title = if (titled && cover == LibraryCover.None) book.title.splitTitle().first else null,
        work = covers.work,
        modifier = modifier,
        colorPolicy = covers.colorPolicy
    )
}

/** Null until it is read, which waits until its page is on screen. */
@Composable
private fun coverImage(cover: LibraryCover.Saved, source: LibrarySource): Bitmap? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return key(cover) {
        val image by produceState(source.coverInMemory(cover), cover, source, lifecycle) {
            if (value != null) return@produceState
            lifecycle.withStarted {}
            value = source.cover(cover)
        }
        image
    }
}

internal const val COVER_RATIO = 2 / 3f

/** The progress on the left of a cover, with the gap between them, in a theme that has it there. */
private val besideCover: Dp
    @Composable
    get() = if (progressIsWide) 0.dp else 8.dp

/** With the progress. Three of them are side by side on a phone, or two with large text. */
private val NarrowestBook = 80.dp
private val NarrowestBookInLargeText = 120.dp
private const val LINES_IN_LARGE_TEXT = 3

private val ListCoverWidth = 38.dp

/** Of a note below the percentage. */
private val NoteWidth = 80.dp
