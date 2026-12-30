package dev.migpbor.breu.modules.tasks

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.PageField
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.endsAboveKeyboard
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuListBar
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.turnsCheckbox
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** The open tasks, with a field to add one. A tap finishes one, and it stays there until the page is left. */
class TasksModule(private val tasks: TasksSource, clock: ClockSource) : BreuModule {
    /** Already in layouts from before the module existed. */
    override val id = "tasks"
    override val name = R.string.tasks
    override val description = R.string.tasks_description
    override val settings = listOf(listColor)

    /** The smallest one has the title, the field and one task. */
    override val sizes = ModuleSizes(minimum = ModuleSize(9), default = ModuleSize(15))
    override val permissions = emptySet<String>()

    /** The day and what is late change with the messages of the system about the time, as the clock does. */
    private val shown = LastKnown(combine(tasks.tasks, tasks.lists, clock.time, ::TasksNow))

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.task_lists_color, listColor, settings)

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        stringResource(if (settings[listColor]) R.string.task_lists_in_color else R.string.task_lists_in_gray)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val current = shown.value() ?: return ModuleSummary.NameOnly
        if (current.tasks == DataResult.Invalid) return ModuleSummary.Line(stringResource(R.string.tasks_unreadable))
        val open = current.open
        val today = open.count { it.date == current.now.toLocalDate() }
        return ModuleSummary.Line(
            when {
                today > 0 -> pluralStringResource(R.plurals.tasks_for_today, today, today)
                open.isNotEmpty() -> pluralStringResource(R.plurals.open_tasks, open.size, open.size)
                else -> stringResource(R.string.no_open_tasks)
            }
        )
    }

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse? {
        val count = shown.value()?.open?.size ?: return null
        val density = LocalDensity.current
        val type = BreuTheme.typography
        val touch = LocalMinimumInteractiveComponentSize.current
        val theme = BreuTheme.themeSpacing
        return remember(count, density, type, touch, theme) { TasksHeight(count, density, type, touch, theme) }
    }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val current = shown.value()
        val scope = rememberCoroutineScope()
        // What waits for a save, to show how it ended. The save itself goes on without it.
        val waiting = remember(scope) { SupervisorJob(scope.coroutineContext.job) }
        // What was finished here. It is still on screen, so that a wrong tap can be undone.
        var finished by rememberSaveable { mutableStateOf(emptyList<Long>()) }
        var saveFailed by remember { mutableStateOf(false) }
        var added by remember { mutableStateOf<Long?>(null) }
        // Before the page is left too, which stays composed beside the one that is open.
        LifecycleResumeEffect(waiting) {
            onPauseOrDispose {
                waiting.cancelChildren()
                added = null
            }
        }
        val activity = LocalActivity.current
        LifecycleStartEffect(activity) {
            onStopOrDispose {
                // Turning the phone does not leave the page.
                if (activity?.isChangingConfigurations != true) finished = emptyList()
                saveFailed = false
            }
        }
        Column(modifier.fillMaxHeight()) {
            Text(
                text = stringResource(R.string.tasks),
                style = BreuTheme.typography.sharedPageTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .padding(top = BreuTheme.themeSpacing.small, bottom = BreuTheme.spacing.medium)
                        .heightIn(min = TitleHeight)
                        .semantics { heading() }
            )
            NewTask(
                onAdd = { title, onFailed ->
                    // At once, so that the order is the one of the taps and leaving the page loses nothing.
                    scope.launch(waiting, CoroutineStart.UNDISPATCHED) {
                        added = tasks.add(Task(title))
                        saveFailed = added == null
                        if (saveFailed) onFailed()
                    }
                }
            )
            if (saveFailed) TasksLine(stringResource(R.string.save_failed))
            when {
                // Its place stays empty only until the first read.
                current == null -> Unit

                current.tasks == DataResult.Invalid -> TasksLine(stringResource(R.string.tasks_unreadable))

                else -> {
                    val visible = remember(current, finished) {
                        current.inOrder.filter { !it.isDone || it.id in finished }
                    }
                    if (visible.isEmpty()) TasksLine(stringResource(R.string.no_tasks))
                    TaskList(
                        visible = visible,
                        current = current,
                        colorPolicy =
                            if (settings[listColor]) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet()),
                        added = added,
                        onShown = { added = null },
                        onTurn = { task ->
                            if (!task.isDone) finished = finished - task.id + task.id
                            scope.launch(waiting, CoroutineStart.UNDISPATCHED) {
                                saveFailed = !tasks.change(task.copy(isDone = !task.isDone))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    companion object {
        /** Has battery impact because color costs more on an OLED screen. */
        val listColor =
            Setting.Toggle(key = "list_color", label = R.string.show_task_lists_color, true, batteryImpact = true)
    }
}

/** @param onAdd gets the title, and what to do when it could not be saved. */
@Composable
private fun NewTask(onAdd: (title: String, onFailed: () -> Unit) -> Unit) {
    val hint = stringResource(R.string.new_task)
    val focus = LocalFocusManager.current
    val typed = rememberTextFieldState()
    // Marked also at rest, as in the drawing: it is where something new begins.
    PageField(atRest = MattersNow.Next) {
        NameField(
            name = "",
            automaticName = hint,
            description = hint,
            startsFocused = false,
            onRename = {},
            onDone = {
                val title = typed.text.trim().toString()
                if (title.isEmpty()) {
                    focus.clearFocus()
                } else {
                    // The keyboard stays for the next one.
                    typed.clearText()
                    onAdd(title) { if (typed.text.isEmpty()) typed.setTextAndPlaceCursorAtEnd(title) }
                }
            },
            state = typed
        )
    }
}

/**
 * The [visible] tasks, which scroll by themselves when there are more than fit.
 *
 * @param added the id of the task that was just added, which must be in sight, until [onShown].
 * @param onTurn finishes an open task and opens a finished one.
 */
@Composable
private fun TaskList(
    visible: List<Task>,
    current: TasksNow,
    colorPolicy: ColorPolicy,
    added: Long?,
    onShown: () -> Unit,
    onTurn: (Task) -> Unit,
    modifier: Modifier
) {
    val scroll = rememberLazyListState()
    // A short list leaves the swipe up to the page.
    val scrolls by remember(scroll) { derivedStateOf { scroll.canScrollForward || scroll.canScrollBackward } }
    LaunchedEffect(added, visible) {
        val index = visible.indexOfFirst { it.id == added }
        if (index < 0) return@LaunchedEffect
        scroll.scrollToItem(index)
        onShown()
    }
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(locale, current.is24Hour) { TaskDates(locale, current.is24Hour) }
    LazyColumn(
        state = scroll,
        userScrollEnabled = scrolls,
        modifier = modifier.endsAboveKeyboard().padding(top = BreuTheme.spacing.small)
    ) {
        items(visible, key = { it.id }) { task ->
            TaskRow(
                task = task,
                date = taskDate(task, current, dates),
                color = current.colors[task.listId],
                colorPolicy = colorPolicy,
                onTurn = { onTurn(task) }
            )
        }
    }
}

/** @param spoken the same for screen readers, with the whole name of the month. */
private class TaskDate(val shown: String, val spoken: String, val isLate: Boolean)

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

/** Screen readers read it as one checkbox, with the title and the date. */
@Composable
private fun TaskRow(task: Task, date: TaskDate?, color: ListColor?, colorPolicy: ColorPolicy, onTurn: () -> Unit) {
    val space = BreuTheme.themeSpacing
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .turnsCheckbox(
                    checked = task.isDone,
                    onClickLabel = stringResource(if (task.isDone) R.string.reopen_task else R.string.finish_task),
                    onLongClickLabel = stringResource(R.string.open_menu),
                    // The tasks fill the module, whose long press they must not take.
                    onLongClick = LocalPressMenu.current::open,
                    onClick = onTurn
                )
                .heightIn(min = RowHeight + BreuTheme.spacing.extraRow(space))
                .padding(vertical = space.extraSmall),
        horizontalArrangement = Arrangement.spacedBy(space.small + space.extraSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val colors = MaterialTheme.colorScheme
        BreuListBar(color, colorPolicy = colorPolicy)
        BreuCheckbox(task.isDone, CheckboxKind.OnOff)
        // The date is at the end of the line, or below a title that leaves it no room.
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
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

@Composable
private fun TasksLine(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = BreuTheme.spacing.small)
)

/** A list that scrolls can give what it leaves empty, and keeps as many lines as it shows. */
private class TasksHeight(
    private val count: Int,
    private val density: Density,
    private val type: BreuTypography,
    private val touch: Dp,
    private val theme: Spacing
) : HeightUse {
    override fun least(place: IntSize, spacing: Spacing): Int = with(density) {
        fun aboveList(spacing: Spacing): Dp {
            val title = maxOf(TitleHeight, type.sharedPageTitle.lineHeight.toDp())
            val field = maxOf(touch, type.body.lineHeight.toDp() + spacing.small * 2) + theme.line
            return theme.small + title + spacing.medium + field + spacing.small
        }

        fun row(spacing: Spacing): Dp =
            maxOf(RowHeight + spacing.extraRow(theme), type.body.lineHeight.toDp() + theme.extraSmall * 2)
        val lines = ((place.height.toDp() - aboveList(theme)) / row(theme)).toInt().coerceIn(1, maxOf(count, 1))
        ceil((aboveList(spacing) + row(spacing) * lines).toPx()).toInt()
    }
}

/** As in docs/design/calendar/tasks. */
private val TitleHeight = 44.dp
private val RowHeight = 44.dp
