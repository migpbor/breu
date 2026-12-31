package dev.migpbor.breu.modules.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Saves
import dev.migpbor.breu.core.module.rememberSaves
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.settings.ScreenTopLine
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ColorPolicy

/**
 * One task with everything that it has, the lists, and the finished tasks. Every choice is saved at once.
 *
 * Its steps are texts of a [TasksStep], and the page says which one is the first.
 */
internal class TasksScreen(private val tasks: TasksSource, private val shown: LastKnown<TasksNow>) : ModuleScreen {
    /** Each step has its own. */
    @Composable
    override fun title(about: String): String? = null

    @Composable
    override fun Content(about: String, settings: ModuleSettings, onClose: () -> Unit, modifier: Modifier) {
        val current = shown.value()
        val saves = rememberSaves()
        var steps by rememberSaveable { mutableStateOf(listOf(about)) }
        // What is typed in a step, and where it is scrolled to, waits there while a later one is open.
        val states = rememberSaveableStateHolder()
        val back = {
            if (steps.size == 1) {
                onClose()
            } else {
                states.removeState(steps.last())
                steps = steps.dropLast(1)
            }
        }
        BackHandler(enabled = steps.size > 1, onBack = back)
        if (current == null || current.tasks == DataResult.Invalid) {
            ScreenColumn {
                ScreenTopLine(stringResource(R.string.back), onClose)
                if (current != null) Note(stringResource(R.string.tasks_unreadable))
            }
            return
        }
        // Without the ones about something that was deleted, here or anywhere else.
        val there = steps.filter { TasksStep.of(it)?.isThere(current) == true }
        LaunchedEffect(there) {
            (steps - there.toSet()).forEach(states::removeState)
            if (there.isEmpty()) onClose() else steps = there
        }
        val step = there.lastOrNull() ?: return
        states.SaveableStateProvider(step) {
            Step(
                step = TasksStep.of(step) ?: return@SaveableStateProvider,
                current = current,
                settings = settings,
                saves = saves,
                onOpen = { steps = steps + it.toText() },
                onBack = back,
                onNewList = { new, name ->
                    back()
                    val left = steps
                    saves.start(
                        // With the name, unless the user is somewhere else by now.
                        onFailed = { if (steps == left) steps = left + new.copy(typed = name).toText() }
                    ) { tasks.addList(name, forTask = new.id.takeIf { it != 0L }) != null }
                }
            )
        }
    }

    /** @param onNewList ends the step of a new list, which gets the name. */
    @Composable
    private fun Step(
        step: TasksStep,
        current: TasksNow,
        settings: ModuleSettings,
        saves: Saves,
        onOpen: (TasksStep) -> Unit,
        onBack: () -> Unit,
        onNewList: (TasksStep, name: String) -> Unit
    ) {
        val task = current.task(step.id)
        val list = current.list(step.id)
        val changeTask = { change: (Task) -> Task -> saves.start { tasks.changeTask(step.id, change) } }
        val changeList = { id: Long, change: (TaskList) -> TaskList -> saves.start { tasks.changeList(id, change) } }
        // In gray they cannot be told apart, so there is no color to choose.
        val policy = listPolicy(settings)
        val choosesColor = settings[TasksModule.listColor]
        when (step.kind) {
            StepKind.Task -> if (task != null) {
                TaskStep(task, current, policy, choosesColor, saves.failed, changeTask, changeList, onOpen, onBack)
            }

            StepKind.Date -> if (task != null) {
                DateStep(
                    chosen = task.date,
                    current = current,
                    onChoose = { date ->
                        changeTask { it.copy(date = date) }
                        onBack()
                    },
                    onBack = onBack
                )
            }

            StepKind.Time -> if (task != null) {
                TimeStep(task.time, current, saves.failed, { change ->
                    changeTask { it.copy(time = change(it.time)) }
                }, onBack)
            }

            StepKind.DeleteTask -> if (task != null) {
                Question(
                    title = stringResource(R.string.delete_question, task.title),
                    note = stringResource(R.string.delete_task_note),
                    answer = stringResource(R.string.delete_task),
                    saveFailed = saves.failed,
                    // The step goes away with the task.
                    onAnswer = { saves.start { tasks.deleteTask(step.id) } },
                    onCancel = onBack
                )
            }

            StepKind.Lists -> ListsStep(current, policy, saves.failed, onOpen, onBack)

            StepKind.OneList -> if (list != null) {
                ListStep(list, policy, choosesColor, saves.failed, changeList, onOpen, onBack)
            }

            StepKind.NewList -> NewListStep(step.typed, saves.failed, { onNewList(step, it) }, onBack)

            StepKind.DeleteList -> if (list != null) {
                DeleteListQuestion(
                    list = list,
                    count = current.of(list).inOrder.size,
                    saveFailed = saves.failed,
                    onDelete = { saves.start { tasks.deleteList(step.id) } },
                    onCancel = onBack
                )
            }

            StepKind.Finished -> FinishedStep(
                current = current,
                list = current.chosenList(settings),
                colorPolicy = policy,
                saveFailed = saves.failed,
                onTurn = { turned -> saves.start { tasks.changeTask(turned.id) { it.copy(isDone = !turned.isDone) } } },
                onOpen = { onOpen(TasksStep(StepKind.Task, it.id)) },
                onBack = onBack
            )
        }
    }
}

/** Screen readers say it as soon as it is there. */
@Composable
internal fun SaveFailed(failed: Boolean) = Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
    if (failed) Note(stringResource(R.string.save_failed))
}

/** Asks before something is deleted. */
@Composable
internal fun Question(
    title: String,
    note: String,
    answer: String,
    saveFailed: Boolean,
    onAnswer: () -> Unit,
    onCancel: () -> Unit
) = ScreenColumn {
    ScreenTitle(title)
    Text(text = note, style = BreuTheme.typography.body)
    Column {
        SaveFailed(saveFailed)
        BreuButton(onClick = onAnswer) { Text(answer) }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/**
 * Every finished task, or the ones of the [list] that the module shows. It can be long, because they stay until the user
 * deletes them.
 */
@Composable
private fun FinishedStep(
    current: TasksNow,
    list: TaskList?,
    colorPolicy: ColorPolicy,
    saveFailed: Boolean,
    onTurn: (Task) -> Unit,
    onOpen: (Task) -> Unit,
    onBack: () -> Unit
) {
    // Still here after a tap, so that a wrong one can be undone.
    var reopened by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val visible = remember(current, list, reopened) {
        current.of(list).newestFirst.filter { it.isDone || it.id in reopened }
    }
    val dates = rememberTaskDates(current)
    LazyColumn(contentPadding = PaddingValues(vertical = BreuTheme.spacing.large)) {
        item {
            Column(Modifier.padding(bottom = BreuTheme.spacing.large)) {
                ScreenHeader(stringResource(R.string.finished_tasks), stringResource(R.string.back), onBack)
                if (list != null) Note(list.name)
                SaveFailed(saveFailed)
                if (visible.isEmpty()) Note(stringResource(R.string.no_finished_tasks))
            }
        }
        items(visible, key = { it.id }) { task ->
            TaskRow(
                task = task,
                current = current,
                dates = dates,
                colorPolicy = colorPolicy,
                onTurn = {
                    if (task.isDone) reopened = reopened - task.id + task.id
                    onTurn(task)
                },
                onOpen = { onOpen(task) },
                onMenu = null
            )
        }
    }
}
