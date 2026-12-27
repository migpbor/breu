package dev.migpbor.breu.preview

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import dev.migpbor.breu.R
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** Why a book does not open, in one line. */
enum class OpenProblem(@param:StringRes val text: Int) {
    KoreaderMissing(R.string.book_open_koreader_missing),
    BookNotShared(R.string.book_open_not_shared)
}

/** A chosen folder that Breu cannot use now, and why. */
data class FolderProblem(val folder: String, @param:StringRes val text: Int)

/**
 * Chooses the folders and opens one of their EPUBs in KOReader. [books] is null until folders are chosen and read.
 *
 * @param current the book that KOReader opened last, with all that Breu read about it.
 */
@Composable
internal fun BookOpenScreen(
    books: DataResult<List<BookFile>>?,
    problem: OpenProblem?,
    folderProblems: List<FolderProblem> = emptyList(),
    current: KoreaderBook? = null,
    onPickFolder: () -> Unit,
    onOpen: (BookFile) -> Unit,
    onOpenCurrent: (KoreaderBook) -> Unit = {}
) = Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.large),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium)
    ) {
        Text(text = stringResource(R.string.book_open_title), style = BreuTheme.typography.pageTitle)
        if (problem != null) QuietLine(stringResource(problem.text))
        folderProblems.forEach {
            QuietLine(stringResource(R.string.folder_problem, it.folder, stringResource(it.text)))
        }
        TapRow(stringResource(R.string.book_open_pick_folder), BreuTheme.typography.label, onPickFolder)
        if (current != null) {
            TapRow(stringResource(R.string.book_open_current, current.title), BreuTheme.typography.body) {
                onOpenCurrent(current)
            }
            current.author?.let { QuietLine(it) }
            val cover = if (current.cover == null) R.string.book_open_no_cover else R.string.book_open_cover
            QuietLine(stringResource(cover))
            QuietLine(progressText(current.progress))
        }
        when (books) {
            null -> Unit

            is DataResult.Ok ->
                if (books.value.isEmpty()) {
                    QuietLine(stringResource(R.string.book_open_no_books))
                } else {
                    books.value.forEach { TapRow(it.name, BreuTheme.typography.body) { onOpen(it) } }
                }

            DataResult.Missing, DataResult.Invalid -> QuietLine(stringResource(R.string.book_open_folder_unreadable))
        }
    }
}

@Composable
private fun progressText(progress: BookProgress): String = when (progress) {
    is BookProgress.Known -> {
        val status = when (progress.status) {
            BookStatus.Reading -> R.string.book_open_reading
            BookStatus.OnHold -> R.string.book_open_on_hold
            BookStatus.Finished -> R.string.book_open_finished
        }
        stringResource(R.string.book_open_progress, 100 * (progress.fraction ?: 0.0), stringResource(status))
    }

    BookProgress.NotSaved -> stringResource(R.string.book_open_progress_not_saved)

    BookProgress.InCentralFolder -> stringResource(R.string.book_open_progress_central)

    BookProgress.Unreadable -> stringResource(R.string.book_open_progress_unreadable)
}

@Composable
private fun QuietLine(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
private fun TapRow(text: String, style: TextStyle, onClick: () -> Unit) = Box(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize(),
    contentAlignment = Alignment.CenterStart
) {
    Text(text = text, style = style)
}
