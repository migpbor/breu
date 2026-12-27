package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LocalEditPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.Spacing

/** The book that KOReader opened last. A tap opens it there, where the reader left it. */
class CurrentBookModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = "current_book"
    override val name = R.string.current_book
    override val description = R.string.current_book_description
    override val settings = listOf(coverColor)
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(6))

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

    private val states = readingStates(koreader, folders, books.current)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) = ReadingContent(
        states = states,
        koreader = koreader,
        nothingText = R.string.no_current_book,
        unreadableText = R.string.current_book_unreadable,
        modifier = modifier
    ) { book, onOpen ->
        Book(
            book = book,
            colorPolicy = coverPolicy(inColor = settings[coverColor]),
            onOpen = { onOpen(book) },
            modifier = modifier
        )
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.cover_color, default = true, batteryImpact = true)
    }
}

/** The text comes first, and the cover takes the height that is left. */
@Composable
private fun Book(book: KoreaderBook, colorPolicy: ColorPolicy, onOpen: () -> Unit, modifier: Modifier = Modifier) =
    BoxWithConstraints(
        modifier.combinedClickable(
            onClickLabel = stringResource(R.string.open_in_koreader),
            role = Role.Button,
            onLongClickLabel = stringResource(R.string.edit_page),
            // The book fills most of the page, whose long press it must not take.
            onLongClick = LocalEditPage.current,
            onClick = onOpen
        )
    ) {
        val titleLines = with(LocalDensity.current) {
            val rest = BreuTheme.typography.body.lineHeight.toDp() * 2 + Spacing.small * 5 + Spacing.extraSmall
            ((maxHeight - rest) / BreuTheme.typography.bookTitle.lineHeight.toDp()).toInt().coerceIn(1, 3)
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.small),
            verticalArrangement = Arrangement.spacedBy(Spacing.small)
        ) {
            book.cover?.let { cover ->
                CoverImage(
                    cover = cover,
                    colorPolicy = colorPolicy,
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .padding(bottom = Spacing.small)
                            .sizeIn(maxWidth = CoverWidth, maxHeight = CoverHeight)
                )
            }
            Text(
                text = book.title,
                style = BreuTheme.typography.bookTitle,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis
            )
            book.author?.let {
                Text(
                    text = it,
                    style = BreuTheme.typography.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (titleLines < 3) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Progress(book.progress)
        }
    }

@Composable
private fun Progress(progress: BookProgress) = when (progress) {
    is BookProgress.Known -> KnownProgress(progress)

    // Nothing is wrong: the book was just opened for the first time.
    BookProgress.NotSaved -> Unit

    BookProgress.InCentralFolder -> SmallText(stringResource(R.string.progress_in_central_folder))

    BookProgress.Unreadable -> SmallText(stringResource(R.string.progress_unreadable))
}

@Composable
private fun KnownProgress(progress: BookProgress.Known) {
    if (progress.fraction != null && progress.status != BookStatus.Finished) ProgressLine(progress.fraction.toFloat())
    progressText(progress)?.let { SmallText(it) }
}

@Composable
private fun ProgressLine(fraction: Float) = Box(
    Modifier
        .fillMaxWidth()
        .height(Spacing.extraSmall)
        .background(MaterialTheme.colorScheme.surfaceVariant)
) {
    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface))
}

/** On a phone with three pixels per dp, exactly the largest size that the book cache keeps. */
private val CoverWidth = 160.dp
private val CoverHeight = 240.dp
