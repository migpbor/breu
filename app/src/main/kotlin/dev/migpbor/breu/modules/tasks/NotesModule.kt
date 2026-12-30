package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalOpenScreen
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.mattersNow

/** The notes from the newest to the oldest. Empty also while they cannot be read. */
internal val DataResult<List<Note>>.newestFirst: List<Note>
    get() = (this as? DataResult.Ok)?.value.orEmpty().sortedByDescending { it.id }

/**
 * The latest notes, as many as fit, with a line that begins one. A tap on a note opens the [NotesScreen], which also has
 * the ones that do not fit here.
 */
class NotesModule(tasks: TasksSource) : BreuModule {
    override val id = "notes"
    override val name = R.string.notes
    override val description = R.string.notes_description
    override val settings = emptyList<Setting<*>>()

    /** The smallest one has the title, the line for a new note and one note. */
    override val sizes = ModuleSizes(minimum = ModuleSize(10), default = ModuleSize(15))
    override val permissions = emptySet<String>()

    private val shown = LastKnown(tasks.notes)

    override val screen: ModuleScreen = NotesScreen(tasks, shown)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val notes = shown.value() ?: return ModuleSummary.NameOnly
        if (notes == DataResult.Invalid) return ModuleSummary.Line(stringResource(R.string.notes_unreadable))
        val newest = notes.newestFirst
        val latest = newest.firstOrNull() ?: return ModuleSummary.Line(stringResource(R.string.no_notes_closed))
        val headline = latest.name()
        return ModuleSummary.Line(pluralStringResource(R.plurals.notes_and_latest, newest.size, newest.size, headline))
    }

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse? {
        val notes = shown.value() ?: return null
        val texts = rememberTextMeasurer()
        val density = LocalDensity.current
        val type = BreuTheme.typography
        val touch = LocalMinimumInteractiveComponentSize.current
        val theme = BreuTheme.themeSpacing
        return remember(notes, texts, density, type, touch, theme) {
            NotesHeight(notes.newestFirst, texts, density, type, touch, theme)
        }
    }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val notes = shown.value()
        val open = LocalOpenScreen.current
        val menu = LocalPressMenu.current
        val newest = remember(notes) { notes?.newestFirst.orEmpty() }
        Column(modifier.fillMaxHeight()) {
            TitleWithAction(
                title = stringResource(R.string.notes),
                action = stringResource(R.string.all_notes).takeIf { newest.isNotEmpty() },
                actionLabel = null,
                onAction = { open(NotesStep(NotesStepKind.All).toText()) }
            )
            NewNoteLine(onOpen = { open(NotesStep(NotesStepKind.New).toText()) }, onMenu = menu::open)
            when {
                // Its place stays empty only until the first read.
                notes == null -> Unit

                notes == DataResult.Invalid -> TasksLine(stringResource(R.string.notes_unreadable))

                newest.isEmpty() -> TasksLine(stringResource(R.string.no_notes))

                else -> WholeItems(
                    items = newest,
                    key = { it.id },
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(top = BreuTheme.spacing.small)
                ) { note ->
                    NoteRow(
                        note = note,
                        onOpen = { open(NotesStep(NotesStepKind.Note, note.id).toText()) },
                        onMenu = menu::open
                    )
                }
            }
        }
    }
}

/** Looks as the field of the tasks, but a note needs a whole screen, so a tap opens one. */
@Composable
private fun NewNoteLine(onOpen: () -> Unit, onMenu: () -> Unit) = Column(
    // Marked as in the tasks: it is where something new begins.
    Modifier.mattersNow(MattersNow.Next)
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.open_menu),
                    onLongClick = onMenu,
                    onClick = onOpen
                )
                .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                .padding(vertical = BreuTheme.spacing.small),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.new_note),
            style = BreuTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    BreuDivider()
}

/** Keeps as many notes as it shows, and can give what they leave empty. */
private class NotesHeight(
    private val newest: List<Note>,
    private val texts: TextMeasurer,
    private val density: Density,
    private val type: BreuTypography,
    private val touch: Dp,
    private val theme: Spacing
) : HeightUse {
    override fun least(place: IntSize, spacing: Spacing): Int = with(density) {
        fun aboveNotes(spacing: Spacing): Int {
            val title = maxOf(TitleHeight.roundToPx(), type.sharedPageTitle.lineHeight.roundToPx())
            val line = maxOf(touch.roundToPx(), type.body.lineHeight.roundToPx() + spacing.small.roundToPx() * 2)
            return theme.small.roundToPx() + title + spacing.medium.roundToPx() + line + theme.line.roundToPx() +
                spacing.small.roundToPx()
        }

        fun row(textHeight: Int, spacing: Spacing): Int =
            maxOf((touch + spacing.extraRow(theme)).roundToPx(), textHeight + spacing.small.roundToPx() * 2)

        val width = Constraints(maxWidth = place.width)
        var room = place.height - aboveNotes(theme)
        val shown = newest.asSequence()
            .map { note ->
                val beginning = note.beginning
                val below = if (beginning.isEmpty()) {
                    0
                } else {
                    texts.measure(
                        beginning,
                        type.bodySmall,
                        TextOverflow.Ellipsis,
                        maxLines = FIRST_LINES,
                        constraints = width
                    )
                        .size.height
                }
                // Any text on one line is as tall as this one.
                val done = if (note.checklist.isEmpty()) {
                    0
                } else {
                    texts.measure(
                        "0",
                        type.detail,
                        maxLines = 1
                    ).size.height
                }
                texts.measure(note.headline.orEmpty(), type.body, maxLines = 1).size.height + below + done
            }
            .takeWhile { text ->
                room -= row(text, theme)
                room >= 0
            }
            .toList()
            // The first one is always there, also when it is cut. A line about the notes is no taller.
            .ifEmpty { listOf(0) }
        aboveNotes(spacing) + shown.sumOf { row(it, spacing) }
    }
}
