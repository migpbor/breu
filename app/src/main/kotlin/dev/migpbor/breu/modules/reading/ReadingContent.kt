package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextOverflow
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalSetupAsked
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.ui.theme.BreuProgress
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorContent
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.bookProgressText
import dev.migpbor.breu.ui.theme.coverOutline
import dev.migpbor.breu.ui.theme.shortBookProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** What a module that shows books of KOReader has to show, or why it has nothing. */
internal sealed interface ReadingState<out T> {
    data object NoKoreader : ReadingState<Nothing>

    data object NoFolders : ReadingState<Nothing>

    /** KOReader opened no such book yet, or it is gone. */
    data object NoBook : ReadingState<Nothing>

    /** There is none in the chosen folders, so it is about them. */
    data object NotInFolders : ReadingState<Nothing>

    data object Unreadable : ReadingState<Nothing>

    /** Not a data class, so that each read counts as a new one. */
    class Ready<T>(val value: T) : ReadingState<T>
}

/**
 * What a module says for the states that are not of KOReader or of a missing choice of folders. A tap on every line but
 * [nothing] leads to the folders.
 */
internal class ReadingTexts(
    @param:StringRes val unreadable: Int,
    @param:StringRes val notInFolders: Int,
    @param:StringRes val nothing: Int = notInFolders
)

/** @param isOutside whether the folders are why there is no book. Asked only when there is none. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> readingStates(
    koreader: KoreaderApp,
    folders: FoldersSource,
    books: Flow<DataResult<T>>,
    isOutside: suspend () -> Boolean
): Flow<ReadingState<T>> = flow {
    if (!koreader.isInstalled()) {
        emit(ReadingState.NoKoreader)
    } else {
        emitAll(
            folders.chosen.flatMapLatest { chosen ->
                if (chosen == DataResult.Missing) {
                    flowOf(ReadingState.NoFolders)
                } else {
                    books.map {
                        if (it == DataResult.Missing &&
                            isOutside()
                        ) {
                            ReadingState.NotInFolders
                        } else {
                            it.toState()
                        }
                    }
                }
            }
        )
    }
}

private fun <T> DataResult<T>.toState(): ReadingState<T> = when (this) {
    is DataResult.Ok -> ReadingState.Ready(value)
    DataResult.Missing -> ReadingState.NoBook
    DataResult.Invalid -> ReadingState.Unreadable
}

/**
 * Draws what [states] has with [ready], which gets the function that opens a book in KOReader, or one quiet line.
 * [modifier] is for the line only.
 *
 * Every reading module lacks KOReader or the folders at the same time, so only the first one on the page says so.
 *
 * @param frame is around whatever is shown, and gone with a module that hides itself.
 * @param notReady replaces the line about either of them. It gets whether KOReader is installed.
 */
@Composable
internal fun <T> ReadingContent(
    states: LastKnown<ReadingState<T>>,
    koreader: KoreaderApp,
    texts: ReadingTexts,
    modifier: Modifier = Modifier,
    frame: @Composable (content: @Composable () -> Unit) -> Unit = { it() },
    notReady: @Composable (koreaderInstalled: Boolean) -> Unit = { installed ->
        if (installed) {
            SetupLine(stringResource(R.string.no_reading_folders), modifier)
        } else {
            QuietLine(stringResource(R.string.koreader_missing), modifier)
        }
    },
    ready: @Composable (value: T, onOpen: (KoreaderBook) -> Unit) -> Unit
) {
    // Null until the books are read. Reads again each time the module comes back on screen.
    val state = states.value()
    // What went wrong with a tap, until the next read.
    var refused by remember(state) { mutableStateOf<ReadingState<T>?>(null) }
    val current = refused ?: state
    val lacksSetup = current == ReadingState.NoKoreader || current == ReadingState.NoFolders
    if (refused == null && lacksSetup && LocalSetupAsked.current) return
    frame {
        Shown(current, koreader, texts, modifier, notReady, { refused = it }, ready)
    }
}

/** @param onRefused a tap on a book went wrong in this way, or null when it did not. */
@Composable
private fun <T> Shown(
    state: ReadingState<T>?,
    koreader: KoreaderApp,
    texts: ReadingTexts,
    modifier: Modifier,
    notReady: @Composable (koreaderInstalled: Boolean) -> Unit,
    onRefused: (ReadingState<T>?) -> Unit,
    ready: @Composable (value: T, onOpen: (KoreaderBook) -> Unit) -> Unit
) {
    when (state) {
        null -> Loading(modifier)

        ReadingState.NoKoreader -> notReady(false)

        ReadingState.NoFolders -> notReady(true)

        ReadingState.NoBook -> QuietLine(stringResource(texts.nothing), modifier)

        ReadingState.NotInFolders -> SetupLine(stringResource(texts.notInFolders), modifier)

        // Often a folder that Breu lost its access to, and the setup tells which one.
        ReadingState.Unreadable -> SetupLine(stringResource(texts.unreadable), modifier)

        is ReadingState.Ready -> ready(state.value) { book ->
            onRefused(
                when (koreader.open(book.uri, book.type)) {
                    is DataResult.Ok -> null
                    DataResult.Missing -> ReadingState.NoKoreader
                    DataResult.Invalid -> ReadingState.Unreadable
                }
            )
        }
    }
}

/** The closed line for the same [states] as in [ReadingContent], or what [ready] says about the books. */
@Composable
internal fun <T> readingSummary(
    states: LastKnown<ReadingState<T>>,
    texts: ReadingTexts,
    ready: @Composable (T) -> ModuleSummary.Line
): ModuleSummary {
    // Null until the books are read. Reads again each time the module comes back on screen.
    val state = states.value()
    val asked = LocalSetupAsked.current
    return when (val current = state) {
        null -> ModuleSummary.NameOnly

        ReadingState.NoKoreader ->
            if (asked) ModuleSummary.Hidden else ModuleSummary.Line(stringResource(R.string.koreader_missing))

        ReadingState.NoFolders ->
            if (asked) ModuleSummary.Hidden else ModuleSummary.Line(stringResource(R.string.no_reading_folders))

        ReadingState.NoBook -> ModuleSummary.Line(stringResource(texts.nothing))

        ReadingState.NotInFolders -> ModuleSummary.Line(stringResource(texts.notInFolders))

        ReadingState.Unreadable -> ModuleSummary.Line(stringResource(texts.unreadable))

        is ReadingState.Ready -> ready(current.value)
    }
}

@Composable
internal fun coverPolicy(inColor: Boolean): ColorPolicy =
    if (inColor) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet())

@Composable
internal fun CoverImage(cover: Bitmap, colorPolicy: ColorPolicy, modifier: Modifier = Modifier) = Image(
    bitmap = remember(cover) { cover.asImageBitmap() },
    contentDescription = null,
    colorFilter = colorPolicy.imageFilter(ColorContent.BookCover),
    modifier =
        modifier
            .aspectRatio(cover.width / cover.height.toFloat())
            .coverOutline()
)

/** Null when there is nothing to say yet. */
@Composable
internal fun progressText(progress: BookProgress.Known): String? = bookProgressText(
    fraction = progress.fraction,
    finished = progress.status == BookStatus.Finished,
    onHold = progress.status == BookStatus.OnHold
)

/** Only the number, where [progressText] has no room. */
@Composable
internal fun shortProgressText(progress: BookProgress.Known): String? = shortBookProgress(
    fraction = progress.fraction,
    finished = progress.status == BookStatus.Finished,
    onHold = progress.status == BookStatus.OnHold
)

/** Nothing for a book whose progress is not known. Its [progressText] must be beside it, and is what is read aloud. */
@Composable
internal fun BookProgressDrawing(progress: BookProgress.Known, size: ProgressSize, modifier: Modifier = Modifier) {
    val finished = progress.status == BookStatus.Finished
    val fraction = progress.fraction ?: if (finished) 1.0 else return
    BreuProgress(fraction, finished, size, modifier, description = null)
}

@Composable
private fun QuietLine(text: String, modifier: Modifier = Modifier) =
    SmallText(text, modifier.padding(vertical = BreuTheme.spacing.small))

@Composable
internal fun SmallText(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier
)
