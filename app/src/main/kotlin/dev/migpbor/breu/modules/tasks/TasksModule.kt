package dev.migpbor.breu.modules.tasks

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ChoiceOnPage
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LocalChangeSettings
import dev.migpbor.breu.core.module.LocalOpenScreen
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.PageField
import dev.migpbor.breu.core.module.PagePanel
import dev.migpbor.breu.core.module.PanelOptions
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.core.module.endsAboveKeyboard
import dev.migpbor.breu.core.module.leavesRoom
import dev.migpbor.breu.core.module.rememberSaves
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.LARGE_TEXT
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.fitsLargeText
import dev.migpbor.breu.ui.theme.scaleIn
import dev.migpbor.breu.ui.theme.textIsLarge
import dev.migpbor.breu.ui.theme.withProportionalLines
import kotlin.math.ceil
import kotlinx.coroutines.flow.combine

/**
 * The open tasks of every list or of one, with a field to add one. One that is finished stays there until the page is
 * left. A tap on a task opens the [TasksScreen]. Only the reminders need permissions, and the rest works without them.
 */
class TasksModule(private val tasks: TasksSource, clock: ClockSource, reminders: ReminderPermissions) : BreuModule {
    /** Already in layouts from before the module existed. */
    override val id = ModuleIds.TASKS
    override val name = R.string.tasks
    override val description = R.string.tasks_description
    override val settings = listOf(listColor)

    /** The smallest one has the title, the field and one task. */
    override val sizes = ModuleSizes(minimum = ModuleSize(9), default = ModuleSize(15))
    override val permissions = setOf(ReminderPermissions.NOTIFICATIONS)

    /** The day and what is late change with the messages of the system about the time, as the clock does. */
    private val shown = LastKnown(combine(tasks.tasks, tasks.lists, clock.time, ::TasksNow))

    /** Read again whenever the module comes on screen, because the user can change them in the settings of Android. */
    private val missing = LastKnown(reminders.allMissing)

    override val setup: ModuleSetup = RemindersSetup(reminders, missing)

    override val screen: ModuleScreen = TasksScreen(tasks, shown)

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.task_lists_color, listColor, settings)

    @Composable
    override fun nameOf(settings: ModuleSettings): String? =
        shown.value()?.chosenList(settings)?.let { stringResource(R.string.tasks_of_list, it.name) }

    @Composable
    override fun valueOf(settings: ModuleSettings): String = shown.value()?.chosenList(settings)?.name
        ?: stringResource(if (settings[listColor]) R.string.task_lists_in_color else R.string.task_lists_in_gray)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val current = shown.value()?.let { it.of(it.chosenList(settings)) } ?: return ModuleSummary.NameOnly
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
        val everything = shown.value() ?: return null
        val count = everything.of(everything.chosenList(settings)).open.size
        val line = reminderLine(everything)
        val texts = rememberTextMeasurer()
        val density = LocalDensity.current
        val type = BreuTheme.typography
        val touch = LocalMinimumInteractiveComponentSize.current
        val theme = BreuTheme.themeSpacing
        return remember(count, line, texts, density, type, touch, theme) {
            TasksHeight(count, line, texts, density, type, touch, theme)
        }
    }

    /** Null when the reminders work, or when no open task has one. */
    @Composable
    private fun reminderLine(everything: TasksNow): String? = missing.value()?.lineOnPage
        ?.takeIf { everything.open.any { it.date != null && it.time != null } }
        ?.let { stringResource(it) }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val everything = shown.value()
        val list = everything?.chosenList(settings)
        val current = remember(everything, list) { everything?.of(list) }
        val change = LocalChangeSettings.current
        val open = LocalOpenScreen.current
        val saves = rememberSaves()
        // What was finished here. It is still on screen, so that a wrong tap can be undone.
        var finished by rememberSaveable { mutableStateOf(emptyList<Long>()) }
        var added by remember { mutableStateOf<Long?>(null) }
        var choosing by remember { mutableStateOf(false) }
        var titlePlace by remember { mutableStateOf(IntRect.Zero) }
        LifecycleResumeEffect(Unit) { onPauseOrDispose { added = null } }
        val activity = LocalActivity.current
        LifecycleStartEffect(activity) {
            onStopOrDispose {
                // Turning the phone does not leave the page.
                if (activity?.isChangingConfigurations != true) finished = emptyList()
            }
        }
        Column(modifier.fillMaxHeight()) {
            // Not while the lists are unknown or cannot be read.
            val canChoose = everything != null && everything.tasks != DataResult.Invalid
            TitleWithAction(
                title = stringResource(R.string.tasks),
                action = (list?.name ?: stringResource(R.string.all_task_lists)).takeIf { canChoose },
                actionLabel = stringResource(R.string.choose_task_list),
                onAction = { choosing = true },
                modifier = Modifier.onGloballyPositioned { titlePlace = it.boundsInWindow().roundToIntRect() }
            )
            NewTask(
                onAdd = { title, onFailed ->
                    saves.start(onFailed) {
                        added = tasks.add(Task(title, listId = list?.id))
                        added != null
                    }
                }
            )
            if (saves.failed) TasksLine(stringResource(R.string.save_failed))
            when {
                // Its place stays empty only until the first read.
                everything == null || current == null -> Unit

                current.tasks == DataResult.Invalid -> TasksLine(stringResource(R.string.tasks_unreadable))

                else -> {
                    val visible = remember(current, finished) {
                        current.inOrder.filter { !it.isDone || it.id in finished }
                    }
                    if (visible.isEmpty()) TasksLine(stringResource(R.string.no_tasks))
                    TaskList(
                        visible = visible,
                        current = current,
                        colorPolicy = listPolicy(settings),
                        added = added,
                        onShown = { added = null },
                        onTurn = { task ->
                            if (!task.isDone) finished = finished - task.id + task.id
                            saves.start { tasks.changeTask(task.id) { it.copy(isDone = !task.isDone) } }
                        },
                        onOpen = { open(TasksStep(StepKind.Task, it.id).toText()) },
                        modifier = Modifier.weight(1f)
                    )
                    // About the tasks of every list, because all of them remind.
                    reminderLine(everything)?.let { SetupLine(it, Modifier.fillMaxWidth()) }
                }
            }
        }
        if (choosing && everything != null) {
            ListPanel(
                current = everything,
                chosen = list,
                below = { titlePlace },
                onChoose = { id -> change { it.with(shownList, id?.toString()) } },
                onOpen = {
                    choosing = false
                    open(TasksStep(it).toText())
                },
                onClose = { choosing = false }
            )
        }
    }

    companion object {
        /** The id of the list that the module shows. Null shows every list, as does one that was deleted. */
        val shownList = ChoiceOnPage(key = "list")

        /** Has battery impact because color costs more on an OLED screen. */
        val listColor =
            Setting.Toggle(key = "list_color", label = R.string.show_task_lists_color, true, batteryImpact = true)
    }
}

internal fun TasksNow.chosenList(settings: ModuleSettings): TaskList? =
    settings[TasksModule.shownList]?.toLongOrNull()?.let(::list)

@Composable
internal fun listPolicy(settings: ModuleSettings): ColorPolicy =
    if (settings[TasksModule.listColor]) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet())

/**
 * The name of the module, and at the end of its line what a tap there leads to, such as the list that it shows.
 *
 * @param action null when there is nothing to lead to.
 * @param actionLabel what the tap does, for screen readers, or null when [action] says it.
 */
@Composable
internal fun TitleWithAction(
    title: String,
    action: String?,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) = Row(
    modifier =
        modifier
            .fillMaxWidth()
            .padding(top = BreuTheme.themeSpacing.small, bottom = BreuTheme.spacing.medium)
            .heightIn(min = TitleHeight),
    verticalAlignment = Alignment.CenterVertically
) {
    val style = BreuTheme.typography.sharedPageTitle
    val gap = BreuTheme.themeSpacing.medium
    Text(
        text = title,
        style = style,
        // In large text there may be no room for it beside the action.
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).semantics { heading() }
    )
    if (action == null) return@Row
    val texts = rememberTextMeasurer()
    val beside = remember(texts, title, style) { texts.measure(title, style, maxLines = 1).size.width } +
        with(LocalDensity.current) { gap.roundToPx() }
    Box(
        modifier =
            Modifier
                .leavesRoom(beside)
                .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onAction)
                .heightIn(min = TitleHeight)
                .padding(start = gap),
        contentAlignment = Alignment.CenterEnd
    ) {
        val small = BreuTheme.typography.bodySmall
        Text(
            text = action,
            style = if (textIsLarge) small.withProportionalLines() else small,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // For its second line.
            textAlign = if (textIsLarge) TextAlign.End else null,
            autoSize = fitsLargeText(small),
            maxLines = if (textIsLarge) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Which list the module shows, and the way to what is not about one task.
 *
 * @param onChoose gets the id of the list, or null for all of them.
 */
@Composable
private fun ListPanel(
    current: TasksNow,
    chosen: TaskList?,
    below: () -> IntRect,
    onChoose: (Long?) -> Unit,
    onOpen: (StepKind) -> Unit,
    onClose: () -> Unit
) = PagePanel(stringResource(R.string.task_lists), below, onClose) {
    val all: Pair<Long?, String> = null to stringResource(R.string.all_task_lists)
    PanelOptions(
        group = stringResource(R.string.shown_task_list),
        options = listOf(all) + current.lists.map { it.id to it.name },
        chosen = chosen?.id,
        onChoose = onChoose
    )
    Column {
        OpenEntry(stringResource(R.string.change_task_lists), value = null, onClick = { onOpen(StepKind.Lists) })
        OpenEntry(stringResource(R.string.finished_tasks), value = null, onClick = { onOpen(StepKind.Finished) })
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
 * @param onTurn finishes an open task and reopens a finished one.
 */
@Composable
private fun TaskList(
    visible: List<Task>,
    current: TasksNow,
    colorPolicy: ColorPolicy,
    added: Long?,
    onShown: () -> Unit,
    onTurn: (Task) -> Unit,
    onOpen: (Task) -> Unit,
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
    val dates = rememberTaskDates(current)
    val menu = LocalPressMenu.current
    LazyColumn(
        state = scroll,
        userScrollEnabled = scrolls,
        modifier = modifier.endsAboveKeyboard().padding(top = BreuTheme.spacing.small)
    ) {
        items(visible, key = { it.id }) { task ->
            TaskRow(
                task = task,
                current = current,
                dates = dates,
                colorPolicy = colorPolicy,
                onTurn = { onTurn(task) },
                onOpen = { onOpen(task) },
                onMenu = menu::open
            )
        }
    }
}

@Composable
internal fun TasksLine(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = BreuTheme.spacing.small)
)

/**
 * A list that scrolls can give what it leaves empty, and keeps as many lines as it shows.
 *
 * @param below the line about the reminders, or null when there is none.
 */
private class TasksHeight(
    private val count: Int,
    private val below: String?,
    private val texts: TextMeasurer,
    private val density: Density,
    private val type: BreuTypography,
    private val touch: Dp,
    private val theme: Spacing
) : HeightUse {
    override fun least(place: IntSize, spacing: Spacing): Int = with(density) {
        fun aboveList(spacing: Spacing): Dp {
            // The name of the list has a second line in large text.
            val action = if (type.scaleIn(this) < LARGE_TEXT) 0.dp else type.bodySmall.lineHeight.toDp() * 2
            val title = maxOf(TitleHeight, type.sharedPageTitle.lineHeight.toDp(), action)
            val field = maxOf(touch, type.body.lineHeight.toDp() + spacing.small * 2) + theme.line
            return theme.small + title + spacing.medium + field + spacing.small
        }

        fun row(spacing: Spacing): Dp =
            maxOf(RowHeight + spacing.extraRow(theme), type.body.lineHeight.toDp() + theme.extraSmall * 2)
        val line = if (below == null) {
            0.dp
        } else {
            val text = texts.measure(below, type.bodySmall, constraints = Constraints(maxWidth = place.width))
            maxOf(touch, text.size.height.toDp())
        }
        val lines = ((place.height.toDp() - aboveList(theme) - line) / row(theme)).toInt().coerceIn(1, maxOf(count, 1))
        ceil((aboveList(spacing) + row(spacing) * lines + line).toPx()).toInt()
    }
}

/** As in docs/design/calendar/tasks. */
internal val TitleHeight = 44.dp
