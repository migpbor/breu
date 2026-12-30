package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dev.migpbor.breu.R
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.extraRow

/** The title, or the first line of a note without one. Null when nothing is written in it. */
internal val Note.headline: String?
    get() = (sequenceOf(title) + text.lineSequence()).find { it.isNotBlank() }?.trim()?.take(MOST_LETTERS)

/** The first lines after the [headline], without the empty ones. */
internal val Note.beginning: String
    get() = text.lineSequence()
        .filter { it.isNotBlank() }
        .drop(if (title.isBlank()) 1 else 0)
        .take(FIRST_LINES)
        .joinToString("\n") { it.trim().take(MOST_LETTERS) }

/** The [Note.headline], or what is said in its place. */
@Composable
internal fun Note.name(): String =
    headline ?: stringResource(if (checklist.isEmpty()) R.string.empty_note else R.string.checklist)

/** How many items are done. Null for a note without a checklist. */
@Composable
internal fun Note.done(): String? = if (checklist.isEmpty()) {
    null
} else {
    pluralStringResource(R.plurals.checklist_done, checklist.size, checklist.count { it.isDone }, checklist.size)
}

/**
 * The title and the first lines of a note, and how much of its checklist is done. A tap opens it.
 *
 * @param onMenu opens the menu of the page, or null where there is none.
 */
@Composable
internal fun NoteRow(note: Note, onOpen: () -> Unit, onMenu: (() -> Unit)?) = Column(
    modifier =
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_note),
                // The notes fill the module, whose long press they must not take.
                onLongClickLabel = if (onMenu == null) null else stringResource(R.string.open_menu),
                onLongClick = onMenu,
                onClick = onOpen
            )
            .heightIn(
                min = LocalMinimumInteractiveComponentSize.current + BreuTheme.spacing.extraRow(BreuTheme.themeSpacing)
            )
            .padding(vertical = BreuTheme.spacing.small),
    verticalArrangement = Arrangement.Center
) {
    Text(
        text = note.name(),
        style = BreuTheme.typography.body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    val beginning = note.beginning
    if (beginning.isNotEmpty()) {
        Text(
            text = beginning,
            style = BreuTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = FIRST_LINES,
            overflow = TextOverflow.Ellipsis
        )
    }
    note.done()?.let { done ->
        Text(
            text = done,
            style = BreuTheme.typography.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** How many lines of its text a note shows outside its screen. */
internal const val FIRST_LINES = 2

/** More than fits in the lines of a row, so that a long paragraph is not measured whole. */
private const val MOST_LETTERS = 300
