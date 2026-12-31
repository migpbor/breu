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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.calendar.CalendarDays
import dev.migpbor.breu.data.calendar.CalendarEvent
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.ui.theme.BreuCalendarDay
import dev.migpbor.breu.ui.theme.BreuCalendarWeekday
import dev.migpbor.breu.ui.theme.BreuEventBar
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CalendarDay
import dev.migpbor.breu.ui.theme.CalendarItem
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.DayTitles
import dev.migpbor.breu.ui.theme.PageMargins
import dev.migpbor.breu.ui.theme.calendarDayHeights
import dev.migpbor.breu.ui.theme.calendarMonthBeyond
import dev.migpbor.breu.ui.theme.calendarTitlesFit
import dev.migpbor.breu.ui.theme.wider
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * A month, and below it the events of the selected day. Breu only reads them: a tap on one opens it in the calendar app.
 * The selected day is today until the user chooses another, and again after Home.
 */
class CalendarModule(private val calendar: CalendarSource, clock: ClockSource, permissions: PermissionSource) :
    BreuModule {
    /** Already in layouts from before the module existed. */
    override val id = ModuleIds.CALENDAR
    override val name = R.string.calendar
    override val description = R.string.calendar_description
    override val settings = listOf(dayTitles, itemColor)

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

    override fun colorOf(settings: ModuleSettings) = ContentColor(R.string.calendar_items, itemColor, settings)

    @Composable
    override fun valueOf(settings: ModuleSettings): String =
        stringResource(if (settings[itemColor]) R.string.calendar_in_color else R.string.calendar_in_gray)

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary {
        val today = today.value() ?: return ModuleSummary.NameOnly
        val now = now.value() ?: return ModuleSummary.NameOnly
        val found = days[today.date to today.date].value() ?: return ModuleSummary.NameOnly
        found.problem?.let { return ModuleSummary.Line(stringResource(it)) }
        val next =
            nextOf(found.on(today.date), now) ?: return ModuleSummary.Line(stringResource(R.string.no_next_event))
        val time = today.beginOn(today.date, next)?.let(rememberDates(today)::of)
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
        var notOpened by remember { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) { onPauseOrDispose { notOpened = false } }
        val select = { day: LocalDate ->
            chosen = day.takeIf { it != today.date }?.toEpochDay()
            chosenAt = timesHome
            notOpened = false
        }

        val locale = LocalConfiguration.current.locales[0]
        val firstDay = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
        val dates = rememberDates(today)
        val month = YearMonth.from(selected)
        val grid = remember(month, firstDay) { MonthGrid.of(month, firstDay) }
        val found = days[grid.first to grid.last].value()
        val policy = if (settings[itemColor]) BreuTheme.colorPolicy else ColorPolicy(inColor = emptySet())

        BoxWithConstraints(modifier.fillMaxHeight()) {
            val days = daysRoom(maxWidth, maxHeight, grid.weeks, withTitles = settings[dayTitles])
            Column {
                MonthTitle(
                    title = dates.month(month, today.date),
                    onToday = { select(today.date) }.takeIf { selected != today.date },
                    onMonth = { step -> select(dayIn(month.plusMonths(step), today.date)) }
                )
                Row(Modifier.wider(calendarMonthBeyond(days.titles)).height(weekdaysHeight())) {
                    val letters = remember(dates, firstDay) { dates.weekLetters(firstDay) }
                    letters.forEach { BreuCalendarWeekday(it, Modifier.weight(1f), days.titles) }
                }
                Month(
                    grid = grid,
                    room = days,
                    today = today.date,
                    selected = selected,
                    found = found,
                    colorPolicy = policy,
                    onSelect = select
                )
                DayEvents(
                    day = selected,
                    today = today,
                    dates = dates,
                    found = found,
                    notOpened = notOpened,
                    colorPolicy = policy,
                    onOpen = { notOpened = calendar.open(it) !is DataResult.Ok },
                    modifier = Modifier.weight(1f).padding(top = BreuTheme.themeSpacing.small)
                )
            }
        }
    }

    companion object {
        private const val PERMISSION = Manifest.permission.READ_CALENDAR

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
        is DataResult.Ok -> if (value == CalendarDays.NotAllowed) R.string.calendar_not_allowed_tap else null
        DataResult.Missing -> R.string.no_calendars
        DataResult.Invalid -> R.string.calendar_unreadable
    }

@Composable
private fun CalendarEvent.shownTitle() = title.ifBlank { stringResource(R.string.event_without_title) }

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

@Composable
private fun weekdaysHeight(): Dp = with(LocalDensity.current) {
    maxOf(WeekdaysHeight, BreuTheme.typography.caption.lineHeight.toDp() + BreuTheme.themeSpacing.extraSmall)
}

/** @param onToday null while today is selected, when there is nothing to go back to. */
@Composable
private fun MonthTitle(title: String, onToday: (() -> Unit)?, onMonth: (step: Long) -> Unit) = Row(
    modifier = Modifier
        // The arrows end in line with the page, and only what a finger can touch goes further.
        .wider(PageMargins(left = 0.dp, right = 12.dp))
        .padding(top = BreuTheme.themeSpacing.small)
        .heightIn(min = TitleHeight),
    verticalAlignment = Alignment.CenterVertically
) {
    val style = BreuTheme.typography.sharedPageTitle
    Text(
        text = title,
        style = style,
        // With the year, or in large text, there may be no room for it beside the buttons.
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize),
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
    MonthButton(R.drawable.ic_previous, stringResource(R.string.previous_month)) { onMonth(-1) }
    MonthButton(R.drawable.ic_open, stringResource(R.string.next_month)) { onMonth(1) }
}

@Composable
private fun MonthButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) = Box(
    modifier = Modifier.clickable(role = Role.Button, onClick = onClick).size(width = 40.dp, height = TitleHeight),
    contentAlignment = Alignment.Center
) {
    Icon(painterResource(icon), description, tint = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun Month(
    grid: MonthGrid,
    room: DaysRoom,
    today: LocalDate,
    selected: LocalDate,
    found: DataResult<CalendarDays>?,
    colorPolicy: ColorPolicy,
    onSelect: (LocalDate) -> Unit
) {
    // The days fill the module, whose long press they must not take.
    val menu = LocalPressMenu.current
    val menuLabel = stringResource(R.string.open_menu)
    Column(Modifier.wider(calendarMonthBeyond(room.titles)).selectableGroup()) {
        repeat(grid.weeks) { index ->
            Row {
                grid.week(index).forEach { date ->
                    BreuCalendarDay(
                        day = CalendarDay(
                            date = date,
                            isToday = date == today,
                            isSelected = date == selected,
                            isInOtherMonth = YearMonth.from(date) != grid.month,
                            items = found.on(date).map { CalendarItem(Color(it.color), it.shownTitle()) }
                        ),
                        colorPolicy = colorPolicy,
                        titles = room.titles,
                        modifier =
                            Modifier
                                .weight(1f)
                                .combinedClickable(
                                    role = Role.Button,
                                    onLongClickLabel = menuLabel,
                                    onLongClick = menu::open,
                                    onClick = { onSelect(date) }
                                )
                                .height(room.height)
                    )
                }
            }
        }
    }
}

/** What the day has, as many whole events as fit. The line of its name says how many did not. */
@Composable
private fun DayEvents(
    day: LocalDate,
    today: Today,
    dates: CalendarDates,
    found: DataResult<CalendarDays>?,
    notOpened: Boolean,
    colorPolicy: ColorPolicy,
    onOpen: (CalendarEvent) -> Unit,
    modifier: Modifier
) {
    val events = found.on(day)
    val name = if (day == today.date) stringResource(R.string.calendar_this_day) else dates.weekday(day)
    val whole = dates.whole(day)
    val allDay = stringResource(R.string.all_day)
    val times = events.map { today.beginOn(day, it)?.let(dates::of) ?: allDay }
    val timeWidth = widest(times)
    val lines = buildList {
        // Not before the first read, which can still find something.
        when {
            found == null -> Unit
            found.problem != null -> found.problem?.let { add(DayLine.Quiet(it)) }
            events.isEmpty() -> add(DayLine.Quiet(R.string.no_events))
        }
        if (notOpened) add(DayLine.Quiet(R.string.event_not_opened))
        events.forEachIndexed { index, event -> add(DayLine.Event(event, times[index], index)) }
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
                modifier = Modifier.heightIn(min = HeadingHeight).semantics {
                    heading()
                    contentDescription = whole
                }
            )
        },
        hidden = { count ->
            val spoken = pluralStringResource(R.plurals.more_events, count, count)
            Text(
                text = stringResource(R.string.more_events_short, count),
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = spoken }
            )
        }
    ) { line ->
        when (line) {
            is DayLine.Quiet -> if (line.text == R.string.calendar_not_allowed_tap) {
                SetupLine(stringResource(line.text), Modifier.fillMaxWidth())
            } else {
                Text(
                    text = stringResource(line.text),
                    style = BreuTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is DayLine.Event -> EventRow(line, timeWidth, colorPolicy, onOpen = { onOpen(line.event) })
        }
    }
}

/** One line of the list of a day. */
private sealed interface DayLine {
    val key: Any

    data class Quiet(val text: Int) : DayLine {
        override val key get() = text
    }

    /** @param time when it begins on that day, or that it is there all day. */
    data class Event(val event: CalendarEvent, val time: String, val index: Int) : DayLine {
        override val key get() = "event $index"
    }
}

/** So that every title starts at the same place, and always has most of the line. */
@Composable
private fun widest(times: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = BreuTheme.typography.bodySmall
    val density = LocalDensity.current
    return remember(times, measurer, style, density) {
        with(density) { (times.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0).toDp() }
    }
}

@Composable
private fun EventRow(line: DayLine.Event, timeWidth: Dp, colorPolicy: ColorPolicy, onOpen: () -> Unit) = Row(
    modifier =
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.open_event),
                onLongClickLabel = stringResource(R.string.open_menu),
                onLongClick = LocalPressMenu.current::open,
                onClick = onOpen
            )
            .heightIn(min = EventHeight),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small + BreuTheme.themeSpacing.extraSmall),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        text = line.time,
        style = BreuTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.width(timeWidth)
    )
    BreuEventBar(Color(line.event.color), colorPolicy = colorPolicy)
    Text(line.event.shownTitle(), style = BreuTheme.typography.body, modifier = Modifier.weight(1f))
}

// As in docs/design/calendar/month-marks.
private val TitleHeight = 44.dp
private val WeekdaysHeight = 20.dp
private val HeadingHeight = 26.dp
private val EventHeight = 32.dp

/** How many events of a day the days of the month leave room for, by getting lower. */
private const val EVENTS_TO_SHOW = 3
