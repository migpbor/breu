package dev.migpbor.breu.modules.tasks

import android.icu.text.DateFormatSymbols
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.settings.choice
import dev.migpbor.breu.ui.theme.BreuGridNumber
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.WeekFields

/** The days of one month at a time. Nothing in it moves. */
@Composable
internal fun DateStep(chosen: LocalDate?, current: TasksNow, onChoose: (LocalDate) -> Unit, onBack: () -> Unit) =
    ScreenColumn {
        ScreenHeader(stringResource(R.string.task_date), stringResource(R.string.back), onBack)
        val today = current.now.toLocalDate()
        var month by rememberSaveable { mutableStateOf(YearMonth.from(chosen ?: today)) }
        val dates = rememberTaskDates(current)
        val locale = LocalConfiguration.current.locales[0]
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dates.month(month),
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
                )
                MonthButton(R.drawable.ic_previous, stringResource(R.string.previous_month)) {
                    month = month.minusMonths(1)
                }
                MonthButton(R.drawable.ic_open, stringResource(R.string.next_month)) { month = month.plusMonths(1) }
            }
            val first = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
            // Screen readers say the day of the week with each day.
            Row(Modifier.padding(vertical = BreuTheme.spacing.small).clearAndSetSemantics {}) {
                val names = remember(locale) {
                    DateFormatSymbols(locale).getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.NARROW)
                }
                repeat(DAYS) { day ->
                    Text(
                        // Sunday is the first one there.
                        text = names[first.plus(day.toLong()).value % DAYS + 1],
                        style = BreuTheme.typography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            val empty = (month.atDay(1).dayOfWeek.value - first.value + DAYS) % DAYS
            val days = List(empty) { null } + (1..month.lengthOfMonth()).map(month::atDay)
            NumberGrid(days, columns = DAYS) { day, place ->
                BreuGridNumber(
                    number = day.dayOfMonth.toString(),
                    chosen = day == chosen,
                    isNow = day == today,
                    modifier = place.number(dates.day(day), day == chosen) { onChoose(day) }
                )
            }
        }
    }

@Composable
private fun MonthButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit) = Box(
    modifier =
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .size(LocalMinimumInteractiveComponentSize.current),
    contentAlignment = Alignment.Center
) {
    Icon(painterResource(icon), description, tint = MaterialTheme.colorScheme.onBackground)
}

/**
 * An hour first, and then the minutes, which are on the hour until then. Each tap counts at once.
 *
 * @param chosen null until the user chose an hour.
 * @param onChange gets what a tap makes of the time as it is saved then, so that no quick tap is lost.
 */
@Composable
internal fun TimeStep(
    chosen: LocalTime?,
    current: TasksNow,
    saveFailed: Boolean,
    onChange: ((LocalTime?) -> LocalTime?) -> Unit,
    onBack: () -> Unit
) = ScreenColumn {
    val dates = rememberTaskDates(current)
    ScreenHeader(
        title = chosen?.let(dates::of) ?: stringResource(R.string.task_time),
        back = stringResource(R.string.back),
        onBack = onBack,
        onDone = onBack
    )
    SaveFailed(saveFailed)
    val minute = chosen?.minute ?: 0
    var afternoon by rememberSaveable { mutableStateOf(chosen != null && chosen.hour >= NOON) }
    if (!current.is24Hour) {
        val locale = LocalConfiguration.current.locales[0]
        val names = remember(locale) { DateFormatSymbols(locale).amPmStrings }
        Group(stringResource(R.string.time_hour)) {
            listOf(false, true).forEach { isLater ->
                Chip(
                    label = names[if (isLater) 1 else 0],
                    chosen = afternoon == isLater,
                    onChoose = {
                        afternoon = isLater
                        onChange { time -> time?.withHour(time.hour % NOON + if (isLater) NOON else 0) }
                    }
                )
            }
        }
    }
    Column {
        if (current.is24Hour) GroupTitle(stringResource(R.string.time_hour))
        val hours = when {
            current.is24Hour -> 0 until 2 * NOON
            afternoon -> NOON until 2 * NOON
            else -> 0 until NOON
        }
        NumberGrid(hours.toList(), columns = CLOCK_COLUMNS) { hour, place ->
            BreuGridNumber(
                number = if (current.is24Hour) twoDigits(hour) else ((hour + NOON - 1) % NOON + 1).toString(),
                chosen = hour == chosen?.hour,
                isNow = false,
                modifier = place.number(dates.of(LocalTime.of(hour, minute)), hour == chosen?.hour) {
                    onChange { it?.withHour(hour) ?: LocalTime.of(hour, 0) }
                }
            )
        }
    }
    if (chosen == null) return@ScreenColumn
    Column {
        GroupTitle(stringResource(R.string.time_minutes))
        NumberGrid((0 until MINUTES step MINUTE_STEP).toList(), columns = CLOCK_COLUMNS) { value, place ->
            BreuGridNumber(
                number = twoDigits(value),
                chosen = value == minute,
                isNow = false,
                modifier = place.number(dates.of(chosen.withMinute(value)), value == minute) {
                    onChange { it?.withMinute(value) }
                }
            )
        }
    }
    // For any other minute, always in the same hour.
    Group(stringResource(R.string.other_minute)) {
        for ((label, step) in listOf(R.string.minute_less to -1, R.string.minute_more to 1)) {
            Chip(stringResource(label), chosen = null, onChoose = {
                onChange { it?.withMinute((it.minute + MINUTES + step) % MINUTES) }
            })
        }
    }
}

/** The [numbers] in lines of [columns], with nothing in the place of null. */
@Composable
private fun <T : Any> NumberGrid(numbers: List<T?>, columns: Int, number: @Composable (T, Modifier) -> Unit) =
    Column(Modifier.selectableGroup()) {
        numbers.chunked(columns).forEach { line ->
            Row(Modifier.fillMaxWidth()) {
                repeat(columns) { column ->
                    val value = line.getOrNull(column)
                    if (value == null) Box(Modifier.weight(1f)) else number(value, Modifier.weight(1f))
                }
            }
        }
    }

private fun Modifier.number(spoken: String, chosen: Boolean, onChoose: () -> Unit): Modifier =
    choice(chosen, CheckboxKind.OneOfSeveral, onChoose).semantics { contentDescription = spoken }

private fun twoDigits(number: Int) = number.toString().padStart(2, '0')

private const val DAYS = 7
private const val NOON = 12
private const val MINUTES = 60
private const val MINUTE_STEP = 5
private const val CLOCK_COLUMNS = 6
