package dev.migpbor.breu.modules.tasks

import android.icu.text.DateTimePatternGenerator
import android.icu.text.SimpleDateFormat
import android.icu.util.TimeZone
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.clock.ClockTime
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * What the module shows.
 *
 * @param lists the oldest first. Empty also while they cannot be read.
 * @param now to the minute, in the time zone of the phone.
 */
internal data class TasksNow(
    val tasks: DataResult<List<Task>>,
    val lists: List<TaskList>,
    val now: LocalDateTime,
    val is24Hour: Boolean
) {
    constructor(tasks: DataResult<List<Task>>, lists: DataResult<List<TaskList>>, time: DataResult<ClockTime>) : this(
        tasks = tasks,
        lists = (lists as? DataResult.Ok)?.value.orEmpty(),
        now = ((time as? DataResult.Ok)?.value?.toLocal() ?: LocalDateTime.now()).truncatedTo(ChronoUnit.MINUTES),
        is24Hour = (time as? DataResult.Ok)?.value?.is24Hour ?: true
    )

    /** Of the lists, by their id. */
    val colors: Map<Long, ListColor> by lazy { lists.associate { it.id to it.color } }

    private val all
        get() = (tasks as? DataResult.Ok)?.value.orEmpty()

    /** In the order of the page: the ones with a date by date and time, the late ones first, and then the others. */
    val inOrder: List<Task> by lazy {
        // Without a time it is for the whole day, so it comes before the ones of that day that have one.
        val byTime = compareBy<Task>({ it.date == null }, { !it.isLate(now) }, { it.date }, { it.time })
        all.sortedWith(byTime)
    }

    val open: List<Task>
        get() = inOrder.filterNot { it.isDone }

    /** The newest first. */
    val newestFirst: List<Task>
        get() = all.sortedByDescending { it.id }

    fun task(id: Long): Task? = all.find { it.id == id }

    fun list(id: Long?): TaskList? = lists.find { it.id == id }

    /** Only the tasks of [list], or everything for null. */
    fun of(list: TaskList?): TasksNow = if (list == null ||
        tasks !is DataResult.Ok
    ) {
        this
    } else {
        copy(tasks = DataResult.Ok(all.filter { it.listId == list.id }))
    }
}

private fun ClockTime.toLocal(): LocalDateTime =
    Instant.ofEpochMilli(millis).atZone(java.util.TimeZone.getTimeZone(timeZone).toZoneId()).toLocalDateTime()

/** Whether its day has passed, or today its time. */
internal fun Task.isLate(now: LocalDateTime): Boolean {
    val date = date ?: return false
    val time = time
    return if (time == null) date < now.toLocalDate() else date.atTime(time) < now
}

/** Writes dates and times in the order and with the words of [locale]. */
internal class TaskDates(private val locale: Locale, is24Hour: Boolean) {
    private val patterns = DateTimePatternGenerator.getInstance(locale)
    private val time = format(patterns.getBestPattern(if (is24Hour) "Hm" else "hm"))

    /** As short as in docs/design/calendar/tasks. Only another year than the one of [today] is written. */
    fun short(date: LocalDate, today: LocalDate): String {
        val pattern = patterns.getBestPattern(if (date.year == today.year) "MMMd" else "yMMMd")
        // Without words such as "de", and without the period of a month that is cut.
        return date.with(format(pattern.replace(Words, " "))).replace(".", "")
    }

    /** For screen readers. */
    fun full(date: LocalDate, today: LocalDate): String =
        date.with(format(patterns.getBestPattern(if (date.year == today.year) "MMMMd" else "yMMMMd")))

    /** With the day of the week, for screen readers. */
    fun day(date: LocalDate): String = date.with(format(patterns.getBestPattern("yMMMMEEEEd")))

    fun month(month: YearMonth): String = month.atDay(1).with(format(patterns.getBestPattern("yMMMM")))

    fun of(time: LocalTime): String = this.time.format(LocalDate.ofEpochDay(0).atTime(time).toDate())

    private fun LocalDate.with(format: SimpleDateFormat) = format.format(atStartOfDay().toDate())

    /** The date has no time zone, so it is written in the one that it is read in here. */
    private fun format(pattern: String) =
        SimpleDateFormat(pattern, locale).also { it.timeZone = TimeZone.getTimeZone("GMT") }

    private fun LocalDateTime.toDate() = Date(toInstant(ZoneOffset.UTC).toEpochMilli())

    private companion object {
        /** In a pattern, words are between quotes. */
        val Words = Regex(" *'[^']*' *")
    }
}
