package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/**
 * One way to draw a part of the interface, or to arrange a page. A variant only draws: what a screen reader says comes
 * from the function that modules and screens call, such as [BreuProgress], so it is the same in every variant.
 */
@Stable
sealed interface SlotVariant {
    /** Themes name the variant with it, also in files, so it must never change. */
    val id: String
}

/**
 * [Full] is for the book of the current book module and [Compact] for lists. [Beside] is a narrow column on the left of a
 * cover, at most as tall as it, which fills from the top.
 */
enum class ProgressSize { Full, Compact, Beside }

interface ProgressVariant : SlotVariant {
    /**
     * The id of the page background that draws the [ProgressSize.Full] size of this variant, or null when the variant
     * draws it itself. A theme with this variant is valid only with that background.
     */
    val drawnByBackground: String?
        get() = null

    /**
     * Whether the [ProgressSize.Full] size is as wide as its module, which then puts it below everything else, and the
     * [ProgressSize.Compact] one takes the place of the percentage in a list and goes below the covers of the library.
     * Screen readers still say it.
     */
    val isWide: Boolean
        get() = false

    /**
     * @param fraction from 0 to 1, and always 1 for a finished book.
     * @param finished tells a finished book from one that is almost at its end.
     */
    @Composable
    fun Progress(fraction: Float, finished: Boolean, size: ProgressSize, modifier: Modifier)
}

/** The two must look different in every variant. */
enum class CheckboxKind { OnOff, OneOfSeveral }

interface CheckboxVariant : SlotVariant {
    @Composable
    fun Checkbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier)
}

interface DividerVariant : SlotVariant {
    /** Takes the whole width. */
    @Composable
    fun Divider(modifier: Modifier)
}

/** [Page] is the row for the pages. [Stack] fits in the space that every module leaves empty at its top. */
enum class PageIndicatorSize { Page, Stack }

interface PageIndicatorVariant : SlotVariant {
    /** Whether the row for the pages is in the middle of the screen, unless something else is there. */
    val isInTheMiddle: Boolean
        get() = false

    /**
     * One mark for each page, in the space that [modifier] gives.
     *
     * @param atLeft whether the row begins at the left of that space also when [isInTheMiddle].
     */
    @Composable
    fun Row(count: Int, current: Int, size: PageIndicatorSize, atLeft: Boolean, modifier: Modifier)

    /** Takes the same space when the tab is not the current one, so that the names of the tabs line up. */
    @Composable
    fun Tab(current: Boolean, modifier: Modifier)
}

/** What the frame of a module knows about it. One that [NeverCloses] is not the open one of its page. */
enum class ModuleState { Open, Closed, NeverCloses }

interface ModuleFrameVariant : SlotVariant {
    /**
     * Whether it makes each module a slat as wide as the page with its margins, right below the one before. The item in
     * focus of a list of apps or books is then an open slat too.
     */
    val makesSlats: Boolean
        get() = false

    /**
     * Draws nothing around a [content] without height, which is a module that hides itself. The content is cut at its own
     * edges, but the frame may also draw in the gap around it.
     *
     * @param keepsColors whether the content must have the colors of the page around it, also when it is open.
     */
    @Composable
    fun Frame(state: ModuleState, keepsColors: Boolean, content: @Composable () -> Unit)
}

interface PageBackgroundVariant : SlotVariant {
    /**
     * Draws on the background color, which is already there, and puts the page over it.
     *
     * @param marks what the page says about its modules, for a variant that shows any of it.
     */
    @Composable
    fun Background(marks: PageMarks, content: @Composable () -> Unit)
}

interface AppMarkerVariant : SlotVariant {
    /**
     * The mark beside the name of an app, without a border.
     *
     * @param color already seen on the background, or transparent to only keep the place.
     * @param inFocus how close its app is to the focus of the list, from 0 to 1, for a marker that then gets larger. Its
     * place stays the same. Read only while drawing.
     */
    @Composable
    fun Marker(color: Color, inFocus: () -> Float, modifier: Modifier)
}

/** How the time and the large percentage are written. Screen readers get them as text from the function that is called. */
interface NumbersVariant : SlotVariant {
    /** Whether it draws them itself, in the place it gets. Without it they are text, which the module fits in its place. */
    val areDrawn: Boolean
        get() = false

    /** How tall the time can get when it is this wide, in pixels. Only for one that is drawn. */
    fun tallestTime(width: Float): Float = 0f

    /**
     * @param dayPeriod where [time] has its AM or PM; empty in the 24 hour format.
     * @param position of the numbers in their place.
     */
    @Composable
    fun Time(time: String, dayPeriod: IntRange, modifier: Modifier, position: ContentPosition)

    /** @param text a percentage, or a word in its place. */
    @Composable
    fun Number(text: String, modifier: Modifier)
}

interface CoverVariant : SlotVariant {
    /** Whether it makes another picture of a cover, which the user can turn off. */
    val redraws: Boolean
        get() = false

    /**
     * @param cover in its own colors, or null for the place of one that is missing.
     * @param colorPolicy whether it may show them.
     * @param modifier gives the size. The shape of the [cover] is kept inside it.
     */
    @Composable
    fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier)

    /**
     * One of many covers, which fills its place and is cut at the sides when it has another shape, so that all line up.
     *
     * @param cover null while it is read, and for a book without one, whose [title] is then in its place.
     * @param work does what takes long, so that a list goes on scrolling.
     */
    @Composable
    fun CoverInList(cover: Bitmap?, title: String?, colorPolicy: ColorPolicy, work: CoverWork, modifier: Modifier)
}

/** Runs what takes long outside the main thread, as the source of the covers does with its files. */
fun interface CoverWork {
    suspend fun run(work: () -> Unit)
}

/** The letters of the list of all apps. The touch belongs to the screen that has them. */
interface LettersVariant : SlotVariant {
    /**
     * The [letter] of the app in focus, above the list.
     *
     * @param besideLeftEdge whether the other letters come from the left edge, so that they could cover it there.
     */
    @Composable
    fun InFocus(letter: String, besideLeftEdge: Boolean, modifier: Modifier)

    /**
     * The letters while the finger is on them, over the whole height that they have.
     *
     * @param openSlat where the item in focus of the list is, as [OverSlats] gets it.
     * @param chosen goes on the letter beside the finger, which it describes to screen readers.
     */
    @Composable
    fun AtTheEdge(
        place: LettersPlace,
        openSlat: (LayoutCoordinates) -> ClosedFloatingPointRange<Float>?,
        modifier: Modifier,
        chosen: Modifier
    )
}

/**
 * Where the letters are. Each of the [letters] has [spacing] of the height, all of them together in its middle, and the
 * finger finds them there whatever is drawn.
 *
 * @property chosen the place among them of the one under the finger.
 * @property right whether they are at the right edge of the screen.
 * @property reach how far from the edge the finger can be.
 */
@Immutable
data class LettersPlace(val letters: List<String>, val chosen: Int, val spacing: Dp, val right: Boolean, val reach: Dp)

interface FilterVariant : SlotVariant {
    /** Between one and the next. */
    val gap: Dp
        @Composable get

    /** Inside the place that reacts to the touch, at its start. */
    @Composable
    fun Filter(label: String, chosen: Boolean)
}

/** The shortcut button in the look of the theme: a larger part for the tap and, above it, a smaller one for the swipe up. */
interface ShortcutButtonVariant : SlotVariant {
    /** Of both parts together, in the size of the theme. */
    val size: DpSize

    /** How far the touch area is from the side of the screen. */
    val fromSide: Dp
        get() = 32.dp

    /**
     * Takes [size] times [scale], whatever [swiped] is.
     *
     * @param tap the color of the lower part, already seen on the background, or transparent while it is not known.
     * @param swipeUp the same for the upper part.
     * @param swiped how far the finger went up, from 0 to 1, when lifting it does the action of the swipe. The upper
     * part gets larger with it. Read only while drawing.
     */
    @Composable
    fun Button(tap: Color, swipeUp: Color, scale: Float, swiped: () -> Float, modifier: Modifier)
}

/** What a [CalendarItem] is, which a month with titles shows without needing its color. */
enum class CalendarItemKind { Event, Task, FinishedTask }

/**
 * One thing on a day of a calendar.
 *
 * @property color null for one without a color, which is gray.
 * @property title shown only by a month with titles.
 */
@Immutable
data class CalendarItem(val color: Color?, val title: String = "", val kind: CalendarItemKind = CalendarItemKind.Event)

/**
 * One day of a calendar, as [BreuCalendarDay] shows it.
 *
 * @property isInOtherMonth whether it only completes the first or the last week of the month on screen.
 * @property items each thing on that day, in the order of the day.
 */
@Immutable
data class CalendarDay(
    val date: LocalDate,
    val isToday: Boolean = false,
    val isSelected: Boolean = false,
    val isInOtherMonth: Boolean = false,
    val items: List<CalendarItem> = emptyList()
)

interface CalendarDayVariant : SlotVariant {
    /**
     * A day in the grid of a month, as wide as its place. Today must look different from the selected day, and one day can
     * be both.
     *
     * @param marks the colors of the first [MOST_DAY_MARKS] items of the [day], already seen on the background.
     * @param titles what takes the place of the [marks], or null in a month without titles. The variant still says which
     * day is today and which one is selected.
     */
    @Composable
    fun MonthCell(day: CalendarDay, marks: List<Color>, titles: DayBlocks?, modifier: Modifier)

    /**
     * A day in the only row of a week, as wide as its place. It never has titles. Its height is the same for every day of
     * the week, whatever the [day] has. Today and the selected day are as different as in [MonthCell].
     *
     * @param letter of the day of the week, which goes above the number.
     * @param width of the place, the same for every day, which decides how large the numbers can be.
     * @param marks as in [MonthCell], seen on the background of the place where this is called.
     */
    @Composable
    fun WeekCell(day: CalendarDay, letter: String, width: Dp, marks: @Composable () -> List<Color>, modifier: Modifier)

    /** How far the days of a month go past the content of the page, into its margins, so that each one is wider. */
    val monthBeyond: PageMargins
        get() = PageMargins(0.dp, 0.dp)

    /** The same for a month with titles. */
    val titledMonthBeyond: PageMargins
        get() = monthBeyond

    /** The same for the days of a week. */
    val weekBeyond: PageMargins
        get() = monthBeyond

    /** The room above the number of a day with titles. */
    val aboveTitledNumber: Dp
        get() = 0.dp

    /** How tall a day of a month is where there is room for it. */
    val monthCellHeight: Dp
        get() = 46.dp

    /** What a day of a month needs besides the height of its number, for a place with less room. */
    val leastBesideNumber: Dp
        get() = 20.dp

    /** Whether the number of a day with marks is in the middle of it, and so the letter of the day of the week above it. */
    val isCentered: Boolean
        get() = false
}

/** How many items of a day have a mark of their own. */
internal const val MOST_DAY_MARKS = 3

/** What a page arrangement knows about a module, or about the visible one of a stack. */
@Immutable
data class ArrangedModule(val id: String, val neverCloses: Boolean, val asksToStartOpen: Boolean)

interface PageArrangementVariant : SlotVariant {
    /** Whether it closes any module. Only then do screen readers say which ones are open. */
    val closesModules: Boolean
        get() = true

    /**
     * The ids of the open modules among [modules], which are all the ones on screen, from top to bottom. One that never
     * closes is open whatever this gives.
     *
     * @param opened the module that the user opened, or null while the page is as it starts. It may be one that never
     * closes, or no longer be here.
     */
    fun open(modules: List<ArrangedModule>, opened: String?): Set<String>
}

/** The variant of each slot that a theme draws with. */
@Stable
data class SlotVariants(
    val progress: ProgressVariant,
    val checkbox: CheckboxVariant,
    val divider: DividerVariant,
    val pageIndicator: PageIndicatorVariant,
    val moduleFrame: ModuleFrameVariant,
    val pageBackground: PageBackgroundVariant,
    val pageArrangement: PageArrangementVariant,
    val appMarker: AppMarkerVariant,
    val numbers: NumbersVariant,
    val cover: CoverVariant,
    val letters: LettersVariant,
    val filter: FilterVariant,
    val shortcutButton: ShortcutButtonVariant,
    val calendarDay: CalendarDayVariant
) {
    /** Whether no variant needs another one that is not here. */
    internal val workTogether: Boolean
        get() = progress.drawnByBackground.let { it == null || it == pageBackground.id }
}

/** The variants that a theme can choose from. */
@Stable
data class SlotRegistry(
    val progress: List<ProgressVariant>,
    val checkbox: List<CheckboxVariant>,
    val divider: List<DividerVariant>,
    val pageIndicator: List<PageIndicatorVariant>,
    val moduleFrame: List<ModuleFrameVariant>,
    val pageBackground: List<PageBackgroundVariant>,
    val pageArrangement: List<PageArrangementVariant>,
    val appMarker: List<AppMarkerVariant>,
    val numbers: List<NumbersVariant>,
    val cover: List<CoverVariant>,
    val letters: List<LettersVariant>,
    val filter: List<FilterVariant>,
    val shortcutButton: List<ShortcutButtonVariant>,
    val calendarDay: List<CalendarDayVariant>
) {
    /** Null when any of [ids] is not registered in its slot. */
    fun find(ids: SlotIds): SlotVariants? {
        return SlotVariants(
            progress = progress.withId(ids.progress) ?: return null,
            checkbox = checkbox.withId(ids.checkbox) ?: return null,
            divider = divider.withId(ids.divider) ?: return null,
            pageIndicator = pageIndicator.withId(ids.pageIndicator) ?: return null,
            moduleFrame = moduleFrame.withId(ids.moduleFrame) ?: return null,
            pageBackground = pageBackground.withId(ids.pageBackground) ?: return null,
            pageArrangement = pageArrangement.withId(ids.pageArrangement) ?: return null,
            appMarker = appMarker.withId(ids.appMarker) ?: return null,
            numbers = numbers.withId(ids.numbers) ?: return null,
            cover = cover.withId(ids.cover) ?: return null,
            letters = letters.withId(ids.letters) ?: return null,
            filter = filter.withId(ids.filter) ?: return null,
            shortcutButton = shortcutButton.withId(ids.shortcutButton) ?: return null,
            calendarDay = calendarDay.withId(ids.calendarDay) ?: return null
        )
    }

    private fun <T : SlotVariant> List<T>.withId(id: String): T? = find { it.id == id }
}

/** Every variant of the app. A new one only has to be added here. */
val BuiltInSlots =
    SlotRegistry(
        progress = listOf(LineProgress, DotsProgress, SlatsProgress),
        checkbox = listOf(SquareCheckbox, DotCheckbox, BarCheckbox),
        divider = listOf(LineDivider, DotsDivider),
        pageIndicator = listOf(LinesPageIndicator, DotsPageIndicator, BarsPageIndicator),
        moduleFrame = listOf(NoModuleFrame, DotsModuleFrame, SlatModuleFrame),
        pageBackground = listOf(PlainPageBackground, LinePageBackground),
        pageArrangement = listOf(AllOpen, OneOpen),
        appMarker =
            listOf(SlitMarker, LyingSlitMarker, BeamMarker, DiamondMarker, SquareMarker, DotMarker, LargeDotMarker),
        numbers = listOf(TextNumbers, DotNumbers),
        cover = listOf(PlainCover, DotsCover),
        letters = listOf(TextLetters, DotLetters),
        filter = listOf(LineFilter, WeightFilter, PillFilter),
        shortcutButton = listOf(SlitsButton, DotsButton, SlatsButton),
        calendarDay = listOf(LineCalendarDay, DotsCalendarDay, SlatCalendarDay)
    )
