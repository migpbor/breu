package dev.migpbor.breu.modules.calendar

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LastKnownByKey
import dev.migpbor.breu.core.module.Loading
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.LocalTimesHome
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SetupLine
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.core.module.rememberSaves
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarDays
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.ui.theme.BreuCalendarDay
import dev.migpbor.breu.ui.theme.BreuCalendarWeekDay
import dev.migpbor.breu.ui.theme.BreuCalendarWeekday
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuEventBar
import dev.migpbor.breu.ui.theme.BreuListBar
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CalendarDay
import dev.migpbor.breu.ui.theme.CalendarItem
import dev.migpbor.breu.ui.theme.CalendarItemKind
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.DayTitles
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.PageMargins
import dev.migpbor.breu.ui.theme.calendarDayHeights
import dev.migpbor.breu.ui.theme.calendarMonthBeyond
import dev.migpbor.breu.ui.theme.calendarTitlesFit
import dev.migpbor.breu.ui.theme.calendarWeekBeyond
import dev.migpbor.breu.ui.theme.mattersNow
import dev.migpbor.breu.ui.theme.shown
import dev.migpbor.breu.ui.theme.turnsCheckbox
import dev.migpbor.breu.ui.theme.wider
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * A month or a week, and below it the events and the dated tasks of the selected day. Breu only reads the events: the
 * calendar app opens the one that is tapped, and makes the new ones. A tap on a task finishes it, also without a tasks
 * module on any page. The selected day is today until the user chooses another, and again after Home.
 */
class CalendarModule(
    private val calendar: CalendarSource,
    private val tasks: TasksSource,
    private val clock: ClockSource,
    permissions: PermissionSource
) : BreuModule {
    /** Already in layouts from before the module existed. */
    override val id = ModuleIds.CALENDAR
    override val name = R.string.calendar
    override val description = R.string.calendar_description
    override val settings = listOf(view, dayTitles, itemColor)

    /** The smallest one has a month of six weeks, and the first events of a day where its rows are as on the S25. */
    override val sizes = ModuleSizes(minimum = ModuleSize(18), default = ModuleSize(21))
    override val drawsInMargins = true
    override val permissions = setOf(PERMISSION)
    override val setup: ModuleSetup = CalendarSetup(permissions, PERMISSION)

    /** Follows the messages of the system about the time, as the clock does. */
    private val today = LastKnown(clock.time.map(::todayOf).distinctUntilChanged())
    private val now = LastKnown(clock.time.map(::millisOf))

    /** By the first and the last day. */
    private val days = LastKnownByKey<Pair<LocalDate, LocalDate>, DataResult<CalendarDays>> { (first, last) ->
        calendar.events(first, last)
    }
    private val dated = LastKnown(combine(tasks.tasks, tasks.lists, DatedTasks::of))

    /** A week never has titles. */
    override fun hasEffect(setting: Setting<*>, settings: ModuleSettings) =
        setting.key != dayTitles.key || !settings.isWeek

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.calendar_items, itemColor, settings)

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        stringResource(if (settings[itemColor]) R.string.calendar_in_color else R.string.calendar_in_gray)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val today = today.value() ?: return ModuleSummary.NameOnly
        val now = now.value() ?: return ModuleSummary.NameOnly
        val found = days[today.date to today.date].value() ?: return ModuleSummary.NameOnly
        val dated = dated.value() ?: return ModuleSummary.NameOnly
        // What is known comes before what keeps the rest away.
        val next = nextOf(today.itemsOf(today.date, found.on(today.date), dated), now)
            ?: return ModuleSummary.Line(
                stringResource(quietLines(found, dated).firstOrNull() ?: R.string.no_next_event)
            )
        val time = next.time?.let(rememberDates(today)::of)
        return ModuleSummary.Line(listOfNotNull(time, next.shownTitle()).joinToString(" "))
    }

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        val today = today.value() ?: return Loading(modifier)
        val timesHome = LocalTimesHome.current
        // Null for today, which then changes at midnight.
        var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
        var chosenAt by rememberSaveable { mutableIntStateOf(0) }
        val selected = chosen?.takeIf { chosenAt == timesHome }?.let(LocalDate::ofEpochDay) ?: today.date
        // The line about what the calendar app was asked and did not do.
        var notOpened by remember { mutableStateOf<Int?>(null) }
        LifecycleResumeEffect(Unit) { onPauseOrDispose { notOpened = null } }
        val saves = rememberSaves()
        val select = { day: LocalDate ->
            chosen = day.takeIf { it != today.date }?.toEpochDay()
            chosenAt = timesHome
            notOpened = null
            saves.forget()
        }

        val locale = LocalConfiguration.current.locales[0]
        val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
        val dates = rememberDates(today)
        val month = YearMonth.from(selected)
        val isWeek = settings.isWeek
        val grid = remember(selected, isWeek, firstDay) {
            if (isWeek) MonthGrid.weekOf(selected, firstDay) else MonthGrid.of(month, firstDay)
        }
        val found = days[grid.first to grid.last].value()
        val dated = dated.value()
        // Null until both were read, so that nothing moves below a finger.
        val items = remember(grid, today, found, dated) {
            if (found == null ||
                dated == null
            ) {
                null
            } else {
                grid.days.associateWith { today.itemsOf(it, found.on(it), dated) }
            }
        }
        val marked by markedEvent(items?.get(today.date).takeIf { selected == today.date })
        val quiet = if (found == null || dated == null) emptyList() else quietLines(found, dated)
        // The lines take no room from what the days have. The room is that of the month, so that no day changes it.
        val quietRoom = if (items.orEmpty().values.all { it.isEmpty() }) 0.dp else quietHeight(quiet)
        val policy = if (settings[itemColor]) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet())

        BoxWithConstraints(modifier.fillMaxHeight()) {
            // A week is as tall as the theme draws it.
            val room = if (isWeek) {
                null
            } else {
                daysRoom(maxWidth, maxHeight - quietRoom, grid.weeks, withTitles = settings[dayTitles])
            }
            val letters = remember(dates, firstDay) { dates.weekLetters(firstDay) }
            Column {
                CalendarTitle(
                    title = dates.month(month, today.date),
                    onToday = { select(today.date) }.takeIf { selected != today.date },
                    previous = stringResource(if (isWeek) R.string.previous_week else R.string.previous_month),
                    next = stringResource(if (isWeek) R.string.next_week else R.string.next_month),
                    onStep = { step ->
                        select(
                            if (isWeek) {
                                dayInWeek(grid.first.plusWeeks(step), today.date)
                            } else {
                                dayIn(month.plusMonths(step), today.date)
                            }
                        )
                    },
                    newEvent = stringResource(R.string.new_event_on, dates.whole(selected)),
                    onNewEvent = {
                        val asked = calendar.create(clock.now().newEventOn(selected))
                        notOpened = R.string.event_not_created.takeIf { asked !is DataResult.Ok }
                    }
                )
                if (room != null) {
                    Row(Modifier.wider(calendarMonthBeyond(room.titles)).height(weekdaysHeight())) {
                        letters.forEach { BreuCalendarWeekday(it, Modifier.weight(1f), room.titles) }
                    }
                }
                Days(
                    grid = grid,
                    room = room,
                    width = this@BoxWithConstraints.maxWidth,
                    letters = letters,
                    today = today.date,
                    selected = selected,
                    items = items.orEmpty(),
                    colorPolicy = policy,
                    onSelect = select
                )
                DayList(
                    day = selected,
                    today = today,
                    dates = dates,
                    items = items?.get(selected),
                    marked = marked,
                    quiet = quiet + listOfNotNull(
                        notOpened,
                        R.string.save_failed.takeIf { saves.failed }
                    ),
                    colorPolicy = policy,
                    heights = if (isWeek) WeekList else MonthList,
                    onOpen = { event ->
                        notOpened = R.string.event_not_opened.takeIf { calendar.open(event) !is DataResult.Ok }
                    },
                    onTurn = { task ->
                        saves.start { tasks.changeTask(task.id) { it.copy(isDone = !task.isDone) } }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = if (isWeek) AboveWeekList else BreuTheme.themeSpacing.small)
                )
            }
        }
    }

    /**
     * The event of today that the theme marks, or null. The minutes are followed apart from who reads this, so nothing
     * is composed again before it is another event.
     *
     * @param items of today, or null while another day is selected or nothing was read. Then no minute is followed.
     */
    @Composable
    private fun markedEvent(items: List<DayItem>?): State<DayItem.Event?> {
        if (items != null) FollowMinutes()
        return remember(items) {
            derivedStateOf { now.last?.let { currentOrNextEvent(items.orEmpty(), it) } }
        }
    }

    @Composable
    private fun FollowMinutes() {
        now.value()
    }

    companion object {
        private const val PERMISSION = Manifest.permission.READ_CALENDAR

        private const val MONTH_ID = "month"
        private const val WEEK_ID = "week"

        private val ModuleSettings.isWeek
            get() = this[view] == WEEK_ID

        val view = Setting.Choice(
            key = "view",
            label = R.string.calendar_view,
            default = MONTH_ID,
            batteryImpact = false,
            options = listOf(
                Setting.Option(MONTH_ID, R.string.calendar_view_month),
                Setting.Option(WEEK_ID, R.string.calendar_view_week)
            )
        )

        /** Has battery impact because the blocks light more of an OLED screen than the marks. */
        val dayTitles =
            Setting.Toggle(key = "day_titles", label = R.string.show_day_titles, true, batteryImpact = true)

        /** Has battery impact because color costs more on an OLED screen. */
        val itemColor =
            Setting.Toggle(key = "item_color", label = R.string.show_calendar_color, true, batteryImpact = true)
    }
}

private fun DataResult<CalendarDays>?.on(day: LocalDate): List<CalendarEvent> =
    ((this as? DataResult.Ok)?.value as? CalendarDays.Events)?.on(day).orEmpty()

/** The quiet line of what keeps the events away, or null when they are there. */
private val DataResult<CalendarDays>.problem: Int?
    get() = when (this) {
        is DataResult.Ok -> if (value == CalendarDays.NotAllowed) SETUP_LINE else null
        DataResult.Missing -> R.string.no_calendars
        DataResult.Invalid -> R.string.calendar_unreadable
    }

/** What says that something cannot be read, one line for each source. */
private fun quietLines(found: DataResult<CalendarDays>, dated: DatedTasks): List<Int> =
    listOfNotNull(found.problem, R.string.calendar_tasks_unreadable.takeUnless { dated.areReadable })

@Composable
private fun DayItem.shownTitle() = when (this) {
    is DayItem.Event -> event.title.ifBlank { stringResource(R.string.event_without_title) }
    is DayItem.ToDo -> task.title
}

@Composable
private fun DayItem.inCalendar() = when (this) {
    is DayItem.Event -> CalendarItem(Color(event.color), shownTitle())

    is DayItem.ToDo -> CalendarItem(
        color = color?.shown,
        title = shownTitle(),
        kind = if (task.isDone) CalendarItemKind.FinishedTask else CalendarItemKind.Task
    )
}

@Composable
private fun rememberDates(today: Today): CalendarDates {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, today.is24Hour) { CalendarDates(locale, today.is24Hour) }
}

/** How tall each day of the month is, and how it shows titles, or null for the marks of the theme. */
private class DaysRoom(val titles: DayTitles?, val height: Dp)

/**
 * The days get lower before a busy day loses its events, down to what the theme needs, or lower when not even that fits.
 * Titles have all their room only where the list has it too. With less they get lower, as long as the list still has an
 * event, and they give way to the marks when no form fits.
 */
@Composable
private fun daysRoom(width: Dp, height: Dp, weeks: Int, withTitles: Boolean): DaysRoom {
    val type = BreuTheme.typography
    val space = BreuTheme.themeSpacing
    val density = LocalDensity.current
    val left = with(density) {
        val title = space.small + maxOf(TitleHeight, type.sharedPageTitle.lineHeight.toDp())
        height - title - weekdaysHeight()
    }
    fun listWith(events: Int) = with(density) {
        space.small + maxOf(HeadingHeight, type.listTitle.lineHeight.toDp()) +
            maxOf(EventHeight, type.body.lineHeight.toDp()) * events
    }
    val titles = if (withTitles) {
        DayTitles.entries.find { form ->
            val beyond = calendarMonthBeyond(form)
            val events = if (form == DayTitles.Whole) EVENTS_TO_SHOW else 1
            calendarTitlesFit(form, (width + beyond.left + beyond.right) / DAYS_OF_WEEK) &&
                (left - listWith(events)) / weeks >= calendarDayHeights(form).start
        }
    } else {
        null
    }
    val heights = calendarDayHeights(titles)
    val most = (left / weeks).coerceAtLeast(0.dp)
    val day = (
        (
            left - listWith(
                EVENTS_TO_SHOW
            )
            ) / weeks
        ).coerceIn(heights.start, heights.endInclusive).coerceAtMost(most)
    return DaysRoom(titles, day)
}

/** How tall the lines about what cannot be read are. The one that starts the setup is as tall as a finger needs. */
@Composable
private fun quietHeight(lines: List<Int>): Dp {
    val text = with(LocalDensity.current) { BreuTheme.typography.bodySmall.lineHeight.toDp() }
    val touch = LocalMinimumInteractiveComponentSize.current
    return lines.fold(0.dp) { sum, line -> sum + if (line == SETUP_LINE) maxOf(touch, text) else text }
}

@Composable
private fun weekdaysHeight(): Dp = with(LocalDensity.current) {
    maxOf(WeekdaysHeight, BreuTheme.typography.caption.lineHeight.toDp() + BreuTheme.themeSpacing.extraSmall)
}

/**
 * @param onToday null while today is selected, when there is nothing to go back to.
 * @param previous what screen readers say of the button that steps back, and [next] of the one that goes on.
 * @param newEvent what screen readers say of the button for a new event, with its day.
 */
@Composable
private fun CalendarTitle(
    title: String,
    onToday: (() -> Unit)?,
    previous: String,
    next: String,
    onStep: (step: Long) -> Unit,
    newEvent: String,
    onNewEvent: () -> Unit
) = Row(
    modifier = Modifier
        // The buttons end in line with the page, and only what a finger can touch goes further.
        .wider(PageMargins(left = 0.dp, right = 12.dp))
        .padding(top = BreuTheme.themeSpacing.small)
        .heightIn(min = TitleHeight),
    verticalAlignment = Alignment.CenterVertically
) {
    val style = BreuTheme.typography.sharedPageTitle
    Text(
        text = title,
        style = style,
        // With the year, or in large text, there may be no room for it beside the buttons. As large as fits, and an eighth
        // is never reached: the steps from there end exactly at the whole size.
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 8, maxFontSize = style.fontSize),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        }
    )
    if (onToday != null) {
        Box(
            modifier =
                Modifier
                    .clickable(role = Role.Button, onClick = onToday)
                    .heightIn(min = TitleHeight)
                    .padding(horizontal = BreuTheme.themeSpacing.extraSmall),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.go_to_today), style = BreuTheme.typography.bodySmall, maxLines = 1)
        }
    }
    TitleButton(R.drawable.ic_previous, previous) { onStep(-1) }
    TitleButton(R.drawable.ic_open, next) { onStep(1) }
    TitleButton(R.drawable.ic_add, newEvent, onNewEvent)
}

@Composable
private fun TitleButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) = Box(
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).size(width = 40.dp, height = TitleHeight),
    contentAlignment = Alignment.Center
) {
    Icon(painterResource(icon), description, tint = MaterialTheme.colorScheme.onBackground)
}

/**
 * The days of a month, or the ones of a week.
 *
 * @param width of the place, without what they have in the margins.
 * @param room null for a week, whose days have their [letters] inside them.
 */
@Composable
private fun Days(
    grid: MonthGrid,
    room: DaysRoom?,
    width: Dp,
    letters: List<String>,
    today: LocalDate,
    selected: LocalDate,
    items: Map<LocalDate, List<DayItem>>,
    colorPolicy: ColorPolicy,
    onSelect: (LocalDate) -> Unit
) {
    // The days fill the module, whose long press they must not take.
    val menu = LocalPressMenu.current
    val menuLabel = stringResource(R.string.open_menu)
    val beyond = if (room == null) calendarWeekBeyond else calendarMonthBeyond(room.titles)
    val dayWidth = (width + beyond.left + beyond.right) / DAYS_OF_WEEK
    val above = if (room == null) BreuTheme.themeSpacing.small else 0.dp
    Column(Modifier.padding(top = above).wider(beyond).selectableGroup()) {
        repeat(grid.weeks) { index ->
            Row {
                grid.week(index).forEachIndexed { column, date ->
                    val day = CalendarDay(
                        date = date,
                        isToday = date == today,
                        isSelected = date == selected,
                        // A week has no month of its own, so none of its days is outside it.
                        isInOtherMonth = room != null && YearMonth.from(date) != grid.month,
                        items = items[date].orEmpty().map { it.inCalendar() }
                    )
                    val touch = Modifier
                        .weight(1f)
                        .combinedClickable(
                            role = Role.Button,
                            onLongClickLabel = menuLabel,
                            onLongClick = menu::open,
                            onClick = { onSelect(date) }
                        )
                    if (room == null) {
                        BreuCalendarWeekDay(day, letters[column], dayWidth, touch, colorPolicy)
                    } else {
                        BreuCalendarDay(day, touch.height(room.height), colorPolicy, room.titles)
                    }
                }
            }
        }
    }
}

/**
 * What the day has, as many whole items as fit. The line of its name says how many did not.
 *
 * @param items null until they were read.
 * @param marked the one of the [items] that matters now, or null.
 * @param quiet what else there is to say, above them.
 * @param heights of its lines.
 * @param onTurn finishes an open task and reopens a finished one, which stays in its place.
 */
@Composable
private fun DayList(
    day: LocalDate,
    today: Today,
    dates: CalendarDates,
    items: List<DayItem>?,
    marked: DayItem.Event?,
    quiet: List<Int>,
    colorPolicy: ColorPolicy,
    heights: ListHeights,
    onOpen: (CalendarEvent) -> Unit,
    onTurn: (Task) -> Unit,
    modifier: Modifier
) {
    val name = if (day == today.date) stringResource(R.string.calendar_this_day) else dates.weekday(day)
    val whole = dates.whole(day)
    val allDay = stringResource(R.string.all_day)
    val times = items.orEmpty().map { item ->
        item.time?.let(dates::of) ?: if (item is DayItem.Event) allDay else null
    }
    val timeWidth = widest(times)
    val lines = buildList {
        quiet.forEach { add(DayLine.Quiet(it)) }
        // Not before the first read, which can still find something.
        if (quiet.isEmpty() && items?.isEmpty() == true) add(DayLine.Quiet(R.string.no_events))
        items?.forEachIndexed { index, item -> add(DayLine.Item(item, times[index], index)) }
    }
    WholeItems(
        items = lines,
        key = { it.key },
        modifier = modifier,
        heading = {
            Text(
                text = stringResource(R.string.calendar_day_heading, name, day.dayOfMonth),
                style = BreuTheme.typography.listTitle,
                maxLines = 1,
                modifier = Modifier.heightIn(min = heights.heading).semantics {
                    heading()
                    contentDescription = whole
                }
            )
        },
        hidden = { count ->
            val spoken = pluralStringResource(R.plurals.more_day_items, count, count)
            Text(
                text = stringResource(R.string.more_events_short, count),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = spoken }
            )
        }
    ) { line ->
        val height = Modifier.heightIn(min = heights.item)
        when (line) {
            is DayLine.Quiet -> if (line.text == SETUP_LINE) {
                SetupLine(stringResource(line.text), Modifier.fillMaxWidth())
            } else {
                Text(
                    text = stringResource(line.text),
                    style = BreuTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is DayLine.Item -> when (val item = line.item) {
                is DayItem.Event -> EventRow(item, line.time, timeWidth, item == marked, colorPolicy, height) {
                    onOpen(item.event)
                }

                is DayItem.ToDo -> TaskRow(item, line.time, timeWidth, colorPolicy, height) { onTurn(item.task) }
            }
        }
    }
}

/** One line of the list of a day. */
private sealed interface DayLine {
    val key: Any

    data class Quiet(val text: Int) : DayLine {
        override val key get() = text
    }

    /** @param time when it begins on that day, or that it is there all day. Null for a task without a time. */
    data class Item(val item: DayItem, val time: String?, val index: Int) : DayLine {
        override val key get() = "item $index"
    }
}

/** So that every title starts at the same place, and always has most of the line. */
@Composable
private fun widest(times: List<String?>): Dp {
    val measurer = rememberTextMeasurer()
    val style = BreuTheme.typography.bodySmall
    val density = LocalDensity.current
    return remember(times, measurer, style, density) {
        with(density) {
            (times.filterNotNull().maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0).toDp()
        }
    }
}

/** @param isMarked whether it is what matters now on the page. */
@Composable
private fun EventRow(
    item: DayItem.Event,
    time: String?,
    timeWidth: Dp,
    isMarked: Boolean,
    colorPolicy: ColorPolicy,
    modifier: Modifier,
    onOpen: () -> Unit
) = ItemRow(
    time = time,
    timeWidth = timeWidth,
    modifier = Modifier.mattersNow(MattersNow.Next.takeIf { isMarked }).combinedClickable(
        role = Role.Button,
        onClickLabel = stringResource(R.string.open_event),
        onLongClickLabel = stringResource(R.string.open_menu),
        onLongClick = LocalPressMenu.current::open,
        onClick = onOpen
    ).then(modifier)
) {
    BreuEventBar(Color(item.event.color), colorPolicy = colorPolicy)
    Text(item.shownTitle(), style = BreuTheme.typography.body, modifier = Modifier.weight(1f))
}

/** All of it is one checkbox: a task is changed on the screen of the tasks module, which this one does not know. */
@Composable
private fun TaskRow(
    item: DayItem.ToDo,
    time: String?,
    timeWidth: Dp,
    colorPolicy: ColorPolicy,
    modifier: Modifier,
    onTurn: () -> Unit
) {
    val isDone = item.task.isDone
    val colors = MaterialTheme.colorScheme
    ItemRow(
        time = time,
        timeWidth = timeWidth,
        modifier = Modifier.turnsCheckbox(
            checked = isDone,
            onClickLabel = stringResource(if (isDone) R.string.reopen_task else R.string.finish_task),
            onLongClickLabel = stringResource(R.string.open_menu),
            onLongClick = LocalPressMenu.current::open,
            onClick = onTurn
        ).then(modifier)
    ) {
        BreuListBar(item.color, colorPolicy = colorPolicy)
        BreuCheckbox(isDone, CheckboxKind.OnOff)
        Text(
            text = item.shownTitle(),
            style = BreuTheme.typography.body,
            color = if (isDone) colors.onSurfaceVariant else colors.onBackground,
            textDecoration = if (isDone) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * @param timeWidth of the column of the times, which is not there on a day without any. When it would take too much of the
 * line, each time is above what it is for.
 */
@Composable
private fun ItemRow(time: String?, timeWidth: Dp, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val gaps =
        Arrangement.spacedBy(BreuTheme.themeSpacing.small + BreuTheme.themeSpacing.extraSmall)
    val shownTime = @Composable { place: Modifier ->
        Text(
            text = time.orEmpty(),
            style = BreuTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = place
        )
    }
    if (timeWidth > WidestTime) {
        Column(Modifier.fillMaxWidth().then(modifier), verticalArrangement = Arrangement.Center) {
            if (time != null) shownTime(Modifier)
            Row(horizontalArrangement = gaps, verticalAlignment = Alignment.CenterVertically, content = content)
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().then(modifier),
        horizontalArrangement = gaps,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            time != null -> shownTime(Modifier.width(timeWidth))
            timeWidth > 0.dp -> Spacer(Modifier.width(timeWidth))
        }
        content()
    }
}

/** With a wider one beside it, a title on a small phone has less than half of the line. */
private val WidestTime = 100.dp

// As in docs/design/calendar/month-marks.
private val TitleHeight = 44.dp
private val WeekdaysHeight = 20.dp
private val HeadingHeight = 26.dp
private val EventHeight = 32.dp

/** How tall the [heading] of the list below the days is at least, and each [item]. */
private class ListHeights(val heading: Dp, val item: Dp)

private val MonthList = ListHeights(heading = HeadingHeight, item = EventHeight)

/** As in docs/design/calendar/week, which has room for higher lines. */
private val AboveWeekList = 26.dp
private val WeekList = ListHeights(heading = 34.dp, item = 40.dp)

/** How many events of a day the days of the month leave room for, by getting lower. */
private const val EVENTS_TO_SHOW = 3

/** The quiet line that also starts the setup. */
private val SETUP_LINE = R.string.calendar_not_allowed_tap
