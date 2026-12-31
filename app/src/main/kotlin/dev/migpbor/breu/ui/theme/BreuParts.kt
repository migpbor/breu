package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * How much of a book was read. It is full when the book counts as finished, by the same rule as [bookProgressText].
 *
 * @param fraction from 0 to 1.
 * @param finished marked as finished in KOReader, whatever the [fraction] is.
 * @param description what screen readers say, or null when the text beside it says it, so that it is read only once.
 */
@Composable
fun BreuProgress(
    fraction: Double,
    finished: Boolean,
    size: ProgressSize,
    modifier: Modifier = Modifier,
    description: String? = bookProgressText(fraction, finished)
) {
    val read = isBookRead(fraction, finished)
    val shown = if (read) 1f else fraction.coerceIn(0.0, 1.0).toFloat()
    BreuTheme.slots.progress.Progress(
        fraction = shown,
        finished = read,
        size = size,
        modifier = modifier.clearAndSetSemantics {
            if (description != null) {
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                stateDescription = description
            }
        }
    )
}

/** Whether the theme draws [ProgressSize.Full] outside the module, whose content then needs no room for it. */
val fullProgressIsOutside: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.progress.drawnByBackground != null

/**
 * Whether the full size of the progress goes below everything else of its module, the compact one is enough in a list, and it is
 * below the covers of the library, not beside them.
 */
val progressIsWide: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.progress.isWide

/** Whether the theme draws the time and the percentage in the place that they get, so that the module measures no text. */
val numbersAreDrawn: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.numbers.areDrawn

/** Whether [BreuCover] makes another picture of a cover. */
val coversAreRedrawn: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.cover.redraws

/** How tall a [BreuTime] can get when it is this wide, in pixels, in a theme where [numbersAreDrawn]. */
@Composable
fun tallestTime(): (width: Int) -> Float {
    val numbers = BreuTheme.slots.numbers
    return { numbers.tallestTime(it.toFloat()) }
}

/**
 * The [time] in the largest numbers of the theme. Screen readers read it as text.
 *
 * @param dayPeriod where it has its AM or PM; empty in the 24 hour format.
 * @param position of the numbers. What the theme draws around them stays as wide as the place.
 */
@Composable
fun BreuTime(
    time: String,
    modifier: Modifier = Modifier,
    dayPeriod: IntRange = IntRange.EMPTY,
    position: ContentPosition = ContentPosition.Left
) = BreuTheme.slots.numbers.Time(
    time,
    dayPeriod,
    modifier.clearAndSetSemantics { text = AnnotatedString(time) },
    position
)

/** A large percentage, or the word in its place, that screen readers read as [spoken]. */
@Composable
fun BreuNumber(number: String, spoken: String, modifier: Modifier = Modifier) =
    BreuTheme.slots.numbers.Number(number, modifier.clearAndSetSemantics { text = AnnotatedString(spoken) })

/** The [cover] of a book, or the place of one that is missing. Screen readers find the title beside it. */
@Composable
fun BreuCover(cover: Bitmap?, modifier: Modifier = Modifier, colorPolicy: ColorPolicy = BreuTheme.colorPolicy) =
    BreuTheme.slots.cover.Cover(cover, colorPolicy, modifier.clearAndSetSemantics {})

/**
 * One of many covers. It fills its place, cut at the sides when it has another shape, so that all of them line up.
 *
 * @param cover null while it is read, and for a book without one, whose [title] is then in its place.
 * @param work does what takes long.
 */
@Composable
fun BreuCoverInList(
    cover: Bitmap?,
    title: String?,
    work: CoverWork,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) = BreuTheme.slots.cover.CoverInList(cover, title, colorPolicy, work, modifier.clearAndSetSemantics {})

/** The [letter] of the app in focus, above the list. Screen readers read it as [spoken], a heading. */
@Composable
fun BreuLetterInFocus(letter: String, spoken: String, modifier: Modifier = Modifier, besideLeftEdge: Boolean = false) =
    BreuTheme.slots.letters.InFocus(
        letter,
        besideLeftEdge,
        Modifier.semantics {
            heading()
            contentDescription = spoken
        }.then(modifier)
    )

/** The letters while the finger is on them. Screen readers find only the chosen one. */
@Composable
internal fun BreuLetters(
    place: LettersPlace,
    openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
    modifier: Modifier = Modifier
) = BreuTheme.slots.letters.AtTheEdge(
    place,
    openSlat,
    chosen = Modifier.clearAndSetSemantics {
        contentDescription = place.letters[place.chosen]
        testTag = "letter beside the finger"
    },
    modifier = modifier
)

/**
 * One of the things that a list can be limited to, or one of the ways to put it in order.
 *
 * @param group the name of the choice that it is one of the options of, which screen readers say too, because the same
 * word can be in two of them. Null for the parts of a list.
 */
@Composable
fun BreuFilter(
    label: String,
    chosen: Boolean,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
    group: String? = null
) {
    val least = LocalMinimumInteractiveComponentSize.current
    Box(
        modifier =
            modifier
                .selectable(
                    selected = chosen,
                    role = if (group ==
                        null
                    ) {
                        Role.Tab
                    } else {
                        Role.RadioButton
                    },
                    onClick = onChoose
                )
                .semantics { if (group != null) contentDescription = listOf(label, group).joinToString() }
                // Unlike Material's own modifier, a short label stays at the start, in line with what is above it.
                .sizeIn(minWidth = least, minHeight = least),
        contentAlignment = Alignment.CenterStart
    ) {
        BreuTheme.slots.filter.Filter(label, chosen)
    }
}

/** Between one [BreuFilter] and the next. */
val filterGap: Dp
    @Composable
    get() = BreuTheme.slots.filter.gap

/** The mark of a value. What the user taps is the row around it, which has the label. */
@Composable
fun BreuCheckbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier = Modifier) =
    BreuTheme.slots.checkbox.Checkbox(
        checked = checked,
        kind = kind,
        modifier = modifier.clearAndSetSemantics {
            when (kind) {
                CheckboxKind.OnOff -> {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(checked)
                }

                CheckboxKind.OneOfSeveral -> {
                    role = Role.RadioButton
                    selected = checked
                }
            }
        }
    )

/**
 * For what is around a [BreuCheckbox] and also has a long press. Screen readers read all of it as one checkbox.
 *
 * @param onLongClick null where there is no menu.
 */
fun Modifier.turnsCheckbox(
    checked: Boolean,
    onClickLabel: String,
    onLongClickLabel: String?,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit
): Modifier = combinedClickable(
    role = Role.Checkbox,
    onClickLabel = onClickLabel,
    onLongClickLabel = onLongClickLabel,
    onLongClick = onLongClick,
    onClick = onClick
).semantics { toggleableState = ToggleableState(checked) }

/** Screen readers skip it. */
@Composable
fun BreuDivider(modifier: Modifier = Modifier) = BreuTheme.slots.divider.Divider(modifier.clearAndSetSemantics {})

/**
 * Which of [count] pages, or modules of a stack, is on screen.
 *
 * @param description what screen readers say for the whole row, or null when something else says it.
 * @param atLeft whether the marks begin at the left of their room in every theme.
 */
@Composable
fun BreuPageIndicator(
    count: Int,
    current: Int,
    description: String?,
    size: PageIndicatorSize,
    modifier: Modifier = Modifier,
    atLeft: Boolean = false
) = BreuTheme.slots.pageIndicator.Row(
    count = count,
    current = current,
    size = size,
    atLeft = atLeft,
    modifier = modifier.clearAndSetSemantics { description?.let { contentDescription = it } }
)

/** Whether the marks of the pages are in the middle of the screen, unless they are told to be at the left. */
val pageMarksAreInTheMiddle: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.pageIndicator.isInTheMiddle

/** The mark of the current tab. Screen readers skip it, because the tab itself says whether it is selected. */
@Composable
fun BreuTabMark(current: Boolean, modifier: Modifier = Modifier) =
    BreuTheme.slots.pageIndicator.Tab(current, modifier.clearAndSetSemantics {})

/**
 * The mark beside the name of an app, or of a folder of them. The [color] of an icon gets lighter or darker where it
 * would not be seen on the page. Screen readers skip it, because the name says all.
 *
 * @param color as the icon has it, transparent while it is not known yet, or null for one without a color, which is gray.
 * @param inFocus how close the app is to the focus of its list, from 0 to 1. Read only while drawing.
 */
@Composable
fun BreuAppMarker(
    color: Color?,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy,
    inFocus: () -> Float = { 0f }
) {
    BreuTheme.slots.appMarker.Marker(markColor(color, colorPolicy), inFocus, modifier.clearAndSetSemantics {})
}

/**
 * The [color] of an icon as a mark on the page has it.
 *
 * @param color as [BreuAppMarker] gets it.
 * @param isText whether it is for letters, which need more contrast.
 */
@Composable
internal fun markColor(color: Color?, colorPolicy: ColorPolicy, isText: Boolean = false): Color {
    val colors = MaterialTheme.colorScheme
    val gray = if (isText) colors.onSurfaceVariant else colors.outline
    return remember(color, colorPolicy, colors.background, gray, isText) {
        when (color) {
            null -> gray

            Color.Transparent -> color

            else -> colorPolicy.flatColor(ColorContent.AppMarker, color)
                .seenOn(colors.background, if (isText) TEXT_CONTRAST else MARK_CONTRAST)
        }
    }
}

/**
 * A [day] in the grid of a month, as wide as its place. The colors of its items get lighter or darker where they would not
 * be seen. Screen readers read the whole date, whether it is today or selected, and how many items it has.
 *
 * @param modifier also has what a tap does.
 */
@Composable
fun BreuCalendarDay(
    day: CalendarDay,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy,
    titles: DayTitles? = null
) {
    BreuTheme.slots.calendarDay.MonthCell(
        day,
        marksOf(day, colorPolicy),
        titles?.let { blocksOf(day, it, colorPolicy) },
        modifier.describes(day)
    )
}

/**
 * A [day] in the only row of a week, as wide as its place, with the [letter] of its day of the week. Its marks and what
 * screen readers say are those of [BreuCalendarDay].
 *
 * @param width of the place, the same for every day of the week although pixels may make one a little wider.
 * @param modifier also has what a tap does.
 */
@Composable
fun BreuCalendarWeekDay(
    day: CalendarDay,
    letter: String,
    width: Dp,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) = BreuTheme.slots.calendarDay.WeekCell(day, letter, width, { marksOf(day, colorPolicy) }, modifier.describes(day))

/** The colors of the first items of the [day], seen on the background around the caller. */
@Composable
private fun marksOf(day: CalendarDay, colorPolicy: ColorPolicy): List<Color> {
    val colors = MaterialTheme.colorScheme
    return remember(day.items, colorPolicy, colors.background, colors.outline) {
        day.items.take(MOST_DAY_MARKS).map { item ->
            (item.color?.let { colorPolicy.flatColor(ColorContent.CalendarItem, it) } ?: colors.outline)
                .seenOn(colors.background)
        }
    }
}

/** The whole date for screen readers, whether it is today or selected, and how many items it has. */
@Composable
private fun Modifier.describes(day: CalendarDay): Modifier {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(day.date, locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(day.date)
    }
    val today = if (day.isToday) stringResource(R.string.calendar_day_today) else null
    val count = day.items.size
    val items = if (count == 0) {
        stringResource(R.string.calendar_day_empty)
    } else {
        pluralStringResource(R.plurals.calendar_day_items, count, count)
    }
    return clearAndSetSemantics {
        contentDescription = listOfNotNull(date, today, items).joinToString()
        selected = day.isSelected
    }
}

/** The letter of a day of the week, above its days. Screen readers skip it, because each day says its own. */
@Composable
fun BreuCalendarWeekday(letter: String, modifier: Modifier = Modifier, titles: DayTitles? = null) {
    val isCentered = titles == null && BreuTheme.slots.calendarDay.isCentered
    Text(
        text = letter,
        style = BreuTheme.typography.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (isCentered) TextAlign.Center else null,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.clearAndSetSemantics {}.absolutePadding(left = if (isCentered) 0.dp else 4.dp)
    )
}

/** How far the days of a month go past the content of the page. */
@Composable
@ReadOnlyComposable
fun calendarMonthBeyond(titles: DayTitles?): PageMargins =
    BreuTheme.slots.calendarDay.run { if (titles == null) monthBeyond else titledMonthBeyond }

/** How far the days of a week go past the content of the page. */
val calendarWeekBeyond: PageMargins
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.calendarDay.weekBeyond

/** How tall a day of a month is at least and at most. */
@Composable
fun calendarDayHeights(titles: DayTitles?): ClosedRange<Dp> {
    val variant = BreuTheme.slots.calendarDay
    if (titles != null) return titledDayHeights(titles, variant.aboveTitledNumber)
    val number = with(LocalDensity.current) { BreuTheme.typography.detail.lineHeight.toDp() }
    val least = number + variant.leastBesideNumber
    return least..maxOf(least, variant.monthCellHeight)
}

/**
 * What is around the place of a module, or of a stack. It says nothing to screen readers, unlike its [content].
 *
 * @param state whether the module is the open one, for a theme that closes the others.
 * @param gapAbove gives the pixels up to the line above it, or null in the first line of its page. Read only while
 * drawing. Without it, the gap is the usual one below the top of the page.
 * @param keepsColors whether another app draws the content, which must then have the colors of the page around it.
 */
@Composable
fun BreuModuleFrame(
    state: ModuleState = ModuleState.NeverCloses,
    gapAbove: (() -> Int?)? = null,
    keepsColors: Boolean = false,
    content: @Composable () -> Unit
) = ModulePlace { place ->
    place.gapAbove = gapAbove
    CompositionLocalProvider(LocalModulePlace provides place) {
        BreuTheme.slots.moduleFrame.Frame(state, keepsColors, content)
    }
}

/**
 * The background of a page, in the background color in every theme. It says nothing to screen readers. The [content]
 * marks where its modules are with [pageContent].
 */
@Composable
fun BreuPageBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val marks = remember { PageMarks() }
    Surface(
        modifier = modifier.onPlaced(marks::placeBackground),
        color = MaterialTheme.colorScheme.background
    ) {
        CompositionLocalProvider(LocalPageMarks provides marks) {
            BreuTheme.slots.pageBackground.Background(marks, content)
        }
    }
}

/** Whether the theme closes any module of a page. */
val closesModules: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.slots.pageArrangement.closesModules

/**
 * The ids of the [modules] of a page that show their full content. The others show a [BreuClosedLine].
 *
 * @param opened the module that the user opened, or null while the page is as it starts.
 */
@Composable
fun openModules(modules: List<ArrangedModule>, opened: String? = null): Set<String> {
    val arrangement = BreuTheme.slots.pageArrangement
    return remember(arrangement, modules, opened) {
        arrangement.open(modules, opened) + modules.filter { it.neverCloses }.map { it.id }
    }
}

/**
 * Tells screen readers that the module [name] is open, before its content. It draws nothing, and goes in the space that
 * every module leaves empty at its top. Only for a theme that [closesModules].
 */
@Composable
fun BreuOpenState(name: String, modifier: Modifier = Modifier) {
    val open = stringResource(R.string.module_open)
    Box(
        modifier.fillMaxWidth().height(BreuTheme.themeSpacing.small).semantics {
            contentDescription = name
            stateDescription = open
        }
    )
}

/**
 * A closed module, always in one line. Its top stays empty, as in every module, for the marks of a stack. Screen readers
 * read it as one, with the whole [summary] also when it is cut, and say that it is closed.
 *
 * @param wide the same in two parts, for a theme whose line has the width of the screen. Null shows the name and the
 * summary there too. Screen readers say the name and the summary in every theme, and then what only this one shows, such as
 * the date of the clock.
 * @param modifier also has what a tap on the line does.
 */
@Composable
fun BreuClosedLine(name: String, summary: String?, modifier: Modifier = Modifier, wide: WideLine? = null) {
    val closed = stringResource(R.string.module_closed)
    if (modulesAreSlats) {
        val onlyHere = wide?.aside?.takeIf { it !in summary.orEmpty() }
        ClosedSlatText(
            line = wide ?: WideLine(name, summary),
            modifier = modifier.semantics(mergeDescendants = true) {
                stateDescription = closed
                this[SemanticsProperties.Text] = listOfNotNull(name, summary, onlyHere).map(::AnnotatedString)
            }
        )
        return
    }
    Box(
        modifier =
            modifier
                .semantics(mergeDescendants = true) { stateDescription = closed }
                .fillMaxWidth()
                .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                .padding(vertical = BreuTheme.themeSpacing.small),
        contentAlignment = Alignment.CenterStart
    ) {
        ClosedText(name, summary)
    }
}

@Composable
private fun ClosedText(name: String, summary: String?) =
    Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
        Text(
            text = name,
            style = BreuTheme.typography.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline()
        )
        if (summary != null) {
            Text(
                text = summary,
                style = BreuTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).alignByBaseline()
            )
        }
    }
