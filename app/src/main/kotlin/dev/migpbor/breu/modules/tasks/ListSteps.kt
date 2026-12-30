package dev.migpbor.breu.modules.tasks

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.choice
import dev.migpbor.breu.ui.theme.BreuListBar
import dev.migpbor.breu.ui.theme.BreuListColor
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ColorPolicy

/** Every list, with how many open tasks it has. */
@Composable
internal fun ListsStep(
    current: TasksNow,
    colorPolicy: ColorPolicy,
    saveFailed: Boolean,
    onOpen: (TasksStep) -> Unit,
    onBack: () -> Unit
) = ScreenColumn {
    ScreenHeader(stringResource(R.string.task_lists), stringResource(R.string.back), onBack)
    Column {
        SaveFailed(saveFailed)
        for (list in current.lists) {
            val open = current.of(list).open.size
            Row(
                horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BreuListBar(list.color, colorPolicy = colorPolicy)
                OpenEntry(
                    label = list.name,
                    value =
                        if (open == 0) {
                            stringResource(R.string.no_open_tasks)
                        } else {
                            pluralStringResource(R.plurals.open_tasks, open, open)
                        },
                    onClick = { onOpen(TasksStep(StepKind.OneList, list.id)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Entry(stringResource(R.string.new_list), { onOpen(TasksStep(StepKind.NewList)) }, strong = true)
    }
}

/** The name and the color of one list, and the way to delete it. An empty name is not saved. */
@Composable
internal fun ListStep(
    list: TaskList,
    colorPolicy: ColorPolicy,
    choosesColor: Boolean,
    saveFailed: Boolean,
    onChange: (id: Long, (TaskList) -> TaskList) -> Unit,
    onOpen: (TasksStep) -> Unit,
    onBack: () -> Unit
) = ScreenColumn {
    ScreenHeader(
        title = list.name,
        back = stringResource(R.string.back),
        onBack = onBack,
        maxLines = 2,
        onDelete = { onOpen(TasksStep(StepKind.DeleteList, list.id)) }
    )
    Column {
        GroupTitle(stringResource(R.string.list_name))
        NameField(
            name = list.name,
            automaticName = list.name,
            description = stringResource(R.string.list_name),
            startsFocused = false,
            onRename = { typed ->
                val name = typed.trim()
                if (name.isNotEmpty()) onChange(list.id) { it.copy(name = name) }
            },
            onDone = onBack
        )
        SaveFailed(saveFailed)
    }
    if (choosesColor) {
        ColorChoice(list, colorPolicy) { color -> onChange(list.id) { it.copy(color = color) } }
    }
}

/**
 * The name of a new list, with the keyboard ready. Nothing is made before the user is done.
 *
 * @param name what the field begins with.
 * @param onAdd gets the name, which is never empty.
 */
@Composable
internal fun NewListStep(name: String, saveFailed: Boolean, onAdd: (String) -> Unit, onBack: () -> Unit) =
    ScreenColumn {
        val typed = rememberTextFieldState(name)
        val done = {
            val written = typed.text.trim().toString()
            if (written.isEmpty()) onBack() else onAdd(written)
        }
        ScreenHeader(stringResource(R.string.new_list), stringResource(R.string.back), onBack, onDone = done)
        Column {
            NameField(
                name = name,
                automaticName = stringResource(R.string.list_name),
                description = stringResource(R.string.list_name),
                startsFocused = true,
                onRename = {},
                onDone = done,
                state = typed
            )
            SaveFailed(saveFailed)
        }
    }

/** @param count how many tasks the list has, also the finished ones. */
@Composable
internal fun DeleteListQuestion(
    list: TaskList,
    count: Int,
    saveFailed: Boolean,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) = Question(
    title = stringResource(R.string.delete_question, list.name),
    note =
        if (count == 0) {
            stringResource(R.string.delete_empty_list_note)
        } else {
            pluralStringResource(R.plurals.delete_list_note, count, count)
        },
    answer = stringResource(R.string.delete_list),
    saveFailed = saveFailed,
    onAnswer = onDelete,
    onCancel = onCancel
)

/** The colors as bars, and gray as a word, as in docs/design/calendar/task. */
@Composable
internal fun ColorChoice(list: TaskList, colorPolicy: ColorPolicy, onChoose: (ListColor) -> Unit) = Column {
    GroupTitle(stringResource(R.string.color_of_list, list.name))
    FlowRow(Modifier.fillMaxWidth().selectableGroup()) {
        ListColor.entries.forEach { color ->
            val name = stringResource(color.label)
            val chosen = color == list.color
            val choice = Modifier.choice(chosen, CheckboxKind.OneOfSeveral, { onChoose(color) })
            if (color == ListColor.Gray) {
                Box(
                    modifier = choice.heightIn(min = ColorHeight).padding(horizontal = BreuTheme.spacing.small),
                    contentAlignment = Alignment.Center
                ) {
                    val colors = MaterialTheme.colorScheme
                    Text(
                        text = name,
                        style = if (chosen) BreuTheme.typography.label else BreuTheme.typography.bodySmall,
                        color = if (chosen) colors.onBackground else colors.onSurfaceVariant
                    )
                }
            } else {
                BreuListColor(color, chosen, choice.semantics { contentDescription = name }, colorPolicy)
            }
        }
    }
}

@get:StringRes
private val ListColor.label: Int
    get() = when (this) {
        ListColor.Blue -> R.string.list_blue
        ListColor.Green -> R.string.list_green
        ListColor.Purple -> R.string.list_purple
        ListColor.Orange -> R.string.list_orange
        ListColor.Red -> R.string.list_red
        ListColor.Yellow -> R.string.list_yellow
        ListColor.Gray -> R.string.list_gray
    }

/** As in docs/design/calendar/task. */
private val ColorHeight = 44.dp
