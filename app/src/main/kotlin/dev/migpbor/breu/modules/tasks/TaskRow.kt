package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuListBar
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.turnsCheckbox

/** @param spoken the same for screen readers, with the whole name of the month. */
private class TaskDate(val shown: String, val spoken: String, val isLate: Boolean)

@Composable
internal fun rememberTaskDates(current: TasksNow): TaskDates {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, current.is24Hour) { TaskDates(locale, current.is24Hour) }
}

/** Null for a task without a date. A finished one is not late any more. */
@Composable
private fun taskDate(task: Task, current: TasksNow, dates: TaskDates): TaskDate? {
    val date = task.date ?: return null
    val today = current.now.toLocalDate()
    val isLate = !task.isDone && task.isLate(current.now)
    val time = task.time?.let(dates::of)
    val todayText = stringResource(R.string.task_today)
    val late = stringResource(R.string.task_late)
    fun text(day: String): String {
        // What is late today says since when, and there is no room for more.
        val parts = if (isLate && date == today) listOf(late, time) else listOf(late.takeIf { isLate }, day, time)
        return parts.filterNotNull().joinToString()
    }
    return TaskDate(
        shown = text(if (date == today) todayText else dates.short(date, today)),
        spoken = text(if (date == today) todayText else dates.full(date, today)),
        isLate = isLate
    )
}

/**
 * A tap on the checkbox turns it, and one on the rest opens the task. Screen readers find both, and each has the title.
 *
 * @param onMenu opens the menu of the page, or null where there is none.
 */
@Composable
internal fun TaskRow(
    task: Task,
    current: TasksNow,
    dates: TaskDates,
    colorPolicy: ColorPolicy,
    onTurn: () -> Unit,
    onOpen: () -> Unit,
    onMenu: (() -> Unit)?
) {
    val space = BreuTheme.themeSpacing
    val date = taskDate(task, current, dates)
    val gap = space.small + space.extraSmall
    // The tasks fill the module, whose long press they must not take.
    val menuLabel = if (onMenu == null) null else stringResource(R.string.open_menu)
    val height = RowHeight + BreuTheme.spacing.extraRow(space)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val colors = MaterialTheme.colorScheme
        Row(
            modifier =
                Modifier
                    .turnsCheckbox(
                        checked = task.isDone,
                        onClickLabel =
                            stringResource(if (task.isDone) R.string.reopen_task else R.string.finish_task),
                        onLongClickLabel = menuLabel,
                        onLongClick = onMenu,
                        onClick = onTurn
                    )
                    .semantics { contentDescription = task.title }
                    .heightIn(min = height)
                    .padding(end = gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BreuListBar(current.colors[task.listId], colorPolicy = colorPolicy)
            BreuCheckbox(task.isDone, CheckboxKind.OnOff)
        }
        // The date is at the end of the line, or below a title that leaves it no room.
        FlowRow(
            modifier =
                Modifier
                    .weight(1f)
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.change_task),
                        onLongClickLabel = menuLabel,
                        onLongClick = onMenu,
                        onClick = onOpen
                    )
                    .heightIn(min = height)
                    .padding(vertical = space.extraSmall),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = task.title,
                style = BreuTheme.typography.body,
                color = if (task.isDone) colors.onSurfaceVariant else colors.onBackground,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = space.small)
            )
            if (date != null) {
                Text(
                    text = date.shown,
                    style = if (date.isLate) BreuTheme.typography.strongDetail else BreuTheme.typography.detail,
                    color = if (date.isLate) colors.onBackground else colors.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(date.spoken) }
                )
            }
        }
    }
}

/** As in docs/design/calendar/tasks. */
internal val RowHeight = 44.dp
