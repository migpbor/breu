package dev.migpbor.breu.modules.reading

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.LocalEditPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.CurrentBook
import dev.migpbor.breu.data.koreader.CurrentBookSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The book that KOReader opened last. A tap opens it there, where the reader left it. */
class CurrentBookModule(
    private val folders: FoldersSource,
    private val currentBook: CurrentBookSource,
    private val koreader: KoreaderApp
) : BreuModule {
    override val id = "current_book"
    override val name = R.string.current_book
    override val description = R.string.current_book_description
    override val settings = listOf(coverColor)

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        // Null until the book is read. Reads again each time the launcher comes back on screen.
        val state by remember { states() }.collectAsStateWithLifecycle(initialValue = null)
        // What went wrong with a tap, until the next read.
        var refused by remember(state) { mutableStateOf<State?>(null) }
        when (val current = refused ?: state) {
            null -> Unit

            State.NoKoreader -> QuietLine(stringResource(R.string.koreader_missing), modifier)

            State.NoFolders -> SetupLine(stringResource(R.string.no_reading_folders), modifier)

            State.NoBook -> QuietLine(stringResource(R.string.no_current_book), modifier)

            // Often a folder that Breu lost its access to, and the setup tells which one.
            State.Unreadable -> SetupLine(stringResource(R.string.current_book_unreadable), modifier)

            is State.Ready -> Book(
                book = current.book,
                colorPolicy = if (settings[coverColor]) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet()),
                onOpen = { refused = open(current.book) },
                modifier = modifier
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun states(): Flow<State> = flow {
        if (!koreader.isInstalled()) {
            emit(State.NoKoreader)
        } else {
            emitAll(
                folders.chosen.flatMapLatest { chosen ->
                    if (chosen == DataResult.Missing) flowOf(State.NoFolders) else currentBook.book.map(::stateOf)
                }
            )
        }
    }

    private fun stateOf(book: DataResult<CurrentBook>) = when (book) {
        is DataResult.Ok -> State.Ready(book.value)
        DataResult.Missing -> State.NoBook
        DataResult.Invalid -> State.Unreadable
    }

    /** Null when KOReader opens. */
    private fun open(book: CurrentBook): State? = when (koreader.open(book.uri, book.type)) {
        is DataResult.Ok -> null
        DataResult.Missing -> State.NoKoreader
        DataResult.Invalid -> State.Unreadable
    }

    private sealed interface State {
        data object NoKoreader : State

        data object NoFolders : State

        /** KOReader opened none yet, or the last one is not in the chosen folders. */
        data object NoBook : State

        data object Unreadable : State

        /** Not a data class, so that each read counts as a new one. */
        class Ready(val book: CurrentBook) : State
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.cover_color, default = true, batteryImpact = true)
    }
}

@Composable
private fun Book(book: CurrentBook, colorPolicy: ColorPolicy, onOpen: () -> Unit, modifier: Modifier = Modifier) =
    Column(
        modifier =
            modifier
                .combinedClickable(
                    onClickLabel = stringResource(R.string.open_in_koreader),
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.edit_page),
                    // The book fills most of the page, whose long press it must not take.
                    onLongClick = LocalEditPage.current,
                    onClick = onOpen
                )
                // Large text on a low screen may not fit.
                .verticalScroll(rememberScrollState())
                .padding(vertical = Spacing.small),
        verticalArrangement = Arrangement.spacedBy(Spacing.small)
    ) {
        book.cover?.let { cover ->
            Image(
                bitmap = remember(cover) { cover.asImageBitmap() },
                contentDescription = null,
                colorFilter = colorPolicy.imageFilter(ColorContent.BookCover),
                modifier =
                    Modifier
                        .padding(bottom = Spacing.small)
                        .sizeIn(maxWidth = CoverWidth, maxHeight = CoverHeight)
                        .aspectRatio(cover.width / cover.height.toFloat())
                        // Separates a cover as dark or as light as the page.
                        .border(Spacing.line, MaterialTheme.colorScheme.outlineVariant)
            )
        }
        Text(
            text = book.title,
            style = BreuTheme.typography.bookTitle,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        book.author?.let {
            Text(
                text = it,
                style = BreuTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Progress(book.progress)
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
    // Rounded as KOReader does.
    val percentage = progress.fraction?.let { (it * 100).roundToInt() }
    val text = when (progress.status) {
        BookStatus.Finished -> stringResource(R.string.book_finished)

        BookStatus.OnHold ->
            percentage?.let { stringResource(R.string.book_progress_on_hold, it) }
                ?: stringResource(R.string.book_on_hold)

        BookStatus.Reading -> percentage?.let { stringResource(R.string.book_progress, it) }
    }
    if (progress.fraction != null && progress.status != BookStatus.Finished) ProgressLine(progress.fraction.toFloat())
    text?.let { SmallText(it) }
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

@Composable
private fun QuietLine(text: String, modifier: Modifier = Modifier) =
    SmallText(text, modifier.padding(vertical = Spacing.small))

@Composable
private fun SmallText(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier
)

/** On a phone with three pixels per dp, exactly the largest size that the book cache keeps. */
private val CoverWidth = 160.dp
private val CoverHeight = 240.dp
