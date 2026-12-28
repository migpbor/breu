package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.coverOutline

/** The last books opened in KOReader, without the current one. A tap opens one there, where the reader left it. */
class RecentBooksModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = "recent_books"
    override val name = R.string.recent_books
    override val description = R.string.recent_books_description
    override val settings = listOf(count, coverColor)
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(5))

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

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
            Books(recent, coverPolicy(inColor = settings[coverColor]), onOpen, modifier)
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

@Composable
private fun Books(
    books: List<KoreaderBook>,
    colorPolicy: ColorPolicy,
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
    WholeItems(books, key = { it.uri.toString() }) { book -> BookRow(book, colorPolicy, onOpen = { onOpen(book) }) }
}

@Composable
private fun BookRow(book: KoreaderBook, colorPolicy: ColorPolicy, onOpen: () -> Unit) = Row(
    modifier =
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = stringResource(R.string.open_in_koreader),
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.open_menu),
                // The books fill much of the page, whose long press they must not take.
                onLongClick = LocalPressMenu.current::open,
                onClick = onOpen
            )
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
