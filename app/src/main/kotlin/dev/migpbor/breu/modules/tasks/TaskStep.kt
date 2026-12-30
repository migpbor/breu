package dev.migpbor.breu.modules.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.GivesWhatIsTyped
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenTopLine
import dev.migpbor.breu.ui.settings.choice
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuChip
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow
import java.time.LocalDate

/** One task, as in docs/design/calendar/task. */
@Composable
internal fun TaskStep(
    task: Task,
    current: TasksNow,
    colorPolicy: ColorPolicy,
    choosesColor: Boolean,
    saveFailed: Boolean,
    onChange: ((Task) -> Task) -> Unit,
    onChangeList: (id: Long, (TaskList) -> TaskList) -> Unit,
    onOpen: (TasksStep) -> Unit,
    onBack: () -> Unit
) = ScreenColumn {
    ScreenTopLine(
        back = stringResource(R.string.back),
        onBack = onBack,
        onDelete = { onOpen(TasksStep(StepKind.DeleteTask, task.id)) }
    )
    Column {
        TaskTitle(
            task = task,
            onTurn = { onChange { it.copy(isDone = !task.isDone) } },
            onType = { title -> onChange { it.copy(title = title) } }
        )
        SaveFailed(saveFailed)
    }
    DateChoice(
        chosen = task.date,
        current = current,
        // A time alone says nothing, so it goes with the date.
        onChoose = { date -> onChange { it.copy(date = date, time = if (date == null) null else it.time) } },
        onOther = { onOpen(TasksStep(StepKind.Date, task.id)) }
    )
    if (task.date != null) {
        Group(stringResource(R.string.task_time)) {
            val time = task.time?.let(rememberTaskDates(current)::of)
            Chip(
                label = time ?: stringResource(R.string.choose_time),
                chosen = time != null,
                onChoose = { onOpen(TasksStep(StepKind.Time, task.id)) }
            )
            Chip(stringResource(R.string.no_time), time == null, { onChange { it.copy(time = null) } })
        }
    }
    Group(stringResource(R.string.task_list)) {
        for (list in current.lists) {
            Chip(
                label = list.name,
                chosen = list.id == task.listId,
                onChoose = { onChange { it.copy(listId = list.id) } },
                listColor = list.color,
                colorPolicy = colorPolicy
            )
        }
        if (current.lists.isNotEmpty()) {
            Chip(stringResource(R.string.no_list), task.listId == null, { onChange { it.copy(listId = null) } })
        }
        Chip(stringResource(R.string.new_list), chosen = null, { onOpen(TasksStep(StepKind.NewList, task.id)) })
    }
    val list = current.list(task.listId)
    if (list != null && choosesColor) {
        ColorChoice(list, colorPolicy) { color -> onChangeList(list.id) { it.copy(color = color) } }
    }
    if (current.lists.isNotEmpty()) {
        OpenEntry(
            label = stringResource(R.string.change_task_lists),
            value = null,
            onClick = { onOpen(TasksStep(StepKind.Lists)) }
        )
    }
}

/**
 * The checkbox and the title, which the user changes in its place. An empty one is not saved.
 *
 * @param onType gets the new title after each letter.
 */
@Composable
private fun TaskTitle(task: Task, onTurn: () -> Unit, onType: (String) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().mattersNow(MattersNow.Focus)
) {
    val style = BreuTheme.typography.itemTitle
    val firstLine = with(LocalDensity.current) { style.lineHeight.toDp() }
    val done = stringResource(R.string.task_done)
    Box(
        modifier =
            Modifier
                .choice(task.isDone, CheckboxKind.OnOff, onTurn)
                .semantics { contentDescription = done }
                .heightIn(min = firstLine)
                .padding(end = TitleGap),
        contentAlignment = Alignment.Center
    ) {
        BreuCheckbox(task.isDone, CheckboxKind.OnOff)
    }
    val typed = rememberTextFieldState(task.title)
    GivesWhatIsTyped(typed) { text -> text.trim().takeIf { it.isNotEmpty() }?.let(onType) }
    val colors = MaterialTheme.colorScheme
    val name = stringResource(R.string.task_title)
    val focus = LocalFocusManager.current
    BasicTextField(
        state = typed,
        modifier = Modifier.weight(1f).semantics { contentDescription = name },
        inputTransformation = OneParagraph,
        textStyle =
            style.copy(
                color = if (task.isDone) colors.onSurfaceVariant else colors.onBackground,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else null
            ),
        cursorBrush = SolidColor(colors.onBackground),
        keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        onKeyboardAction = { focus.clearFocus() },
        decorator = { field ->
            Box {
                if (typed.text.isEmpty()) Text(task.title, style = style, color = colors.onSurfaceVariant)
                field()
            }
        }
    )
}

/** A long title goes on in the next line, but Enter does not begin one. */
internal object OneParagraph : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (index in length - 1 downTo 0) {
            if (charAt(index) == '\n') replace(index, index + 1, " ")
        }
    }
}

@Composable
private fun DateChoice(chosen: LocalDate?, current: TasksNow, onChoose: (LocalDate?) -> Unit, onOther: () -> Unit) =
    Group(stringResource(R.string.task_date)) {
        val today = current.now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val other = chosen?.takeIf { it != today && it != tomorrow }
        Chip(stringResource(R.string.date_today), chosen == today, { onChoose(today) })
        Chip(stringResource(R.string.date_tomorrow), chosen == tomorrow, { onChoose(tomorrow) })
        val dates = rememberTaskDates(current)
        Chip(
            label = other?.let { dates.short(it, today) } ?: stringResource(R.string.other_date),
            chosen = other != null,
            onChoose = onOther
        )
        Chip(stringResource(R.string.no_date), chosen == null, { onChoose(null) })
    }

/** The choices of one thing, beside each other, on as many lines as they need. */
@Composable
internal fun Group(title: String, choices: @Composable () -> Unit) = Column {
    GroupTitle(title)
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = BreuTheme.spacing.extraSmall).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)
    ) { choices() }
}

/** @param chosen null for something to do, which is no choice. */
@Composable
internal fun Chip(
    label: String,
    chosen: Boolean?,
    onChoose: () -> Unit,
    listColor: ListColor? = null,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) = BreuChip(
    label = label,
    chosen = chosen == true,
    modifier =
        if (chosen == null) {
            Modifier.clickable(role = Role.Button, onClick = onChoose)
        } else {
            Modifier.choice(chosen, CheckboxKind.OneOfSeveral, onChoose)
        },
    listColor = listColor,
    colorPolicy = colorPolicy
)

/** As in docs/design/calendar/task. */
internal val TitleGap = 14.dp
