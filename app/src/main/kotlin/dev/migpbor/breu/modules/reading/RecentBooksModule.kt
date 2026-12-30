package dev.migpbor.breu.modules.reading

import android.graphics.Bitmap
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.BreuModule
import dev.migpbor.breu.core.module.ContentColor
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.core.module.LastKnownByKey
import dev.migpbor.breu.core.module.LocalPressMenu
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleSetup
import dev.migpbor.breu.core.module.ModuleSize
import dev.migpbor.breu.core.module.ModuleSizes
import dev.migpbor.breu.core.module.ModuleSummary
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SettingNote
import dev.migpbor.breu.core.module.WholeItems
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.BookStatus
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.ui.settings.labelOf
import dev.migpbor.breu.ui.theme.BreuCover
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.ColorPolicy
import dev.migpbor.breu.ui.theme.ProgressSize
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.WideLine
import dev.migpbor.breu.ui.theme.extraRow
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.progressIsWide
import kotlin.math.ceil

/** The last books opened in KOReader, without the current one. A tap opens one there, where the reader left it. */
class RecentBooksModule(folders: FoldersSource, books: KoreaderBooksSource, private val koreader: KoreaderApp) :
    BreuModule {
    override val id = "recent_books"
    override val name = R.string.recent_books
    override val description = R.string.recent_books_description
    override val settings = listOf(style, count, coverColor)
    override val sizes = ModuleSizes(minimum = ModuleSize(3), default = ModuleSize(9))

    /** Android asks for the folders during the setup, not with a runtime permission. */
    override val permissions = emptySet<String>()
    override val setup: ModuleSetup = FoldersSetup(folders)
    override val growsWhenOpen = true

    /** A cover needs more height than a line. */
    override fun minimumRows(settings: ModuleSettings): Int = when {
        !settings.hasCovers -> sizes.minimum.rows
        settings.books == 1 -> ROWS_WITH_ONE_COVER
        else -> ROWS_WITH_COVERS
    }

    /** As tall as the number of books that the user chose, also while KOReader has fewer. */
    @Composable
    override fun neededHeight(settings: ModuleSettings, width: Int): (ModuleSettings) -> Int {
        val room = rememberBookRoom()
        val above = heightAbove(booksOf(settings))(width, BreuTheme.spacing)
        return { above + room.neededFor(it.books, it.hasCovers) }
    }

    @Composable
    override fun noteOf(setting: Setting.Choice, settings: ModuleSettings, place: IntSize): SettingNote? {
        if (setting.key != count.key) return null
        val state = states[settings.books].value()
        // The page says every other problem.
        if (state == ReadingState.NoBook) return SettingNote(stringResource(R.string.no_recent_books))
        val books = (state as? ReadingState.Ready)?.value ?: return null
        // An open slat is not limited to the height of the module.
        if (modulesAreSlats) return null
        val fitting = rememberBookRoom().fittingIn(
            place.height - heightAbove(books)(place.width, BreuTheme.spacing),
            settings.hasCovers
        )
        return when {
            minOf(fitting, books.size) >= settings.books -> null

            fitting < books.size -> SettingNote(
                pluralStringResource(R.plurals.recent_books_that_fit, fitting, fitting),
                isAboutSize = true
            )

            else -> SettingNote(pluralStringResource(R.plurals.recent_books_that_exist, books.size, books.size))
        }
    }

    @Composable
    override fun heightUse(settings: ModuleSettings): HeightUse? {
        val books = booksOf(settings) ?: return null
        val theme = BreuTheme.themeSpacing
        if (modulesAreSlats) return rememberRecentSlatHeight(books, settings.hasCovers)
        val roomWith = rememberBookRooms()
        val above = heightAbove(books)
        val touch = with(LocalDensity.current) { LocalMinimumInteractiveComponentSize.current.roundToPx() }
        return remember(books.size, settings.hasCovers, roomWith, above, touch, theme) {
            object : HeightUse {
                override fun least(place: IntSize, spacing: Spacing): Int {
                    val height = place.height - above(place.width, theme)
                    val room = roomWith(theme)
                    val looser = roomWith(spacing)
                    val shown = room.fittingIn(height, settings.hasCovers).coerceAtMost(books.size.coerceAtLeast(1))
                    val each = if (settings.hasCovers && height >= room.withCover) {
                        looser.withCover
                    } else {
                        maxOf(minOf(height / shown, touch), room.line) + looser.line - room.line
                    }
                    return above(place.width, spacing) + shown * each
                }
            }
        }
    }

    /** What the page shows, or null while there is none. */
    @Composable
    private fun booksOf(settings: ModuleSettings): List<KoreaderBook>? =
        (states[settings.books].value() as? ReadingState.Ready)?.value

    /** By how many books to read. */
    private val states = LastKnownByKey { count: Int ->
        readingStates(koreader, folders, books.recent(count), books::isAnyRecentOutside)
    }
    private val summaries = LastKnownByKey { count: Int ->
        readingStates(koreader, folders, books.recentSummary(count), books::isAnyRecentOutside)
    }
    private val texts = ReadingTexts(
        unreadable = R.string.recent_books_unreadable,
        notInFolders = R.string.recent_books_outside,
        nothing = R.string.no_recent_books
    )

    @Composable
    override fun Content(settings: ModuleSettings, modifier: Modifier) {
        ReadingContent(
            states = states[settings.books],
            koreader = koreader,
            texts = texts,
            modifier = modifier
        ) { recent, onOpen ->
            val covers = coverPolicy(inColor = settings[coverColor]).takeIf { settings.hasCovers }
            if (modulesAreSlats) {
                RecentBooksSlat(recent, covers, onOpen, modifier)
            } else {
                Books(recent, covers, onOpen, modifier)
            }
        }
    }

    /** Titles alone have nothing in color. */
    override fun hasEffect(setting: Setting<*>, settings: ModuleSettings) =
        setting.key != coverColor.key || settings.hasCovers

    override fun colorOf(settings: ModuleSettings) =
        ContentColor(R.string.recent_books_covers, coverColor, settings).takeIf { settings.hasCovers }

    @Composable
    override fun valueOf(settings: ModuleSettings): String = count.labelOf(settings[count])

    @Composable
    override fun summary(settings: ModuleSettings): ModuleSummary = readingSummary(
        states = summaries[settings.books],
        texts = texts
    ) { recent ->
        ModuleSummary.Line(
            text = pluralStringResource(
                R.plurals.recent_books_summary,
                recent.count,
                recent.count,
                recent.latestTitle
            ),
            wide = WideLine(
                main = stringResource(name),
                aside = pluralStringResource(R.plurals.library_summary, recent.count, recent.count)
            )
        )
    }

    companion object {
        private const val COMPACT_ID = "compact"
        private const val COVERS_ID = "covers"
        private const val ROWS_WITH_COVERS = 9
        private const val ROWS_WITH_ONE_COVER = 7

        private val ModuleSettings.hasCovers
            get() = this[style] == COVERS_ID

        /** How many to show. Always a number, because only the ids of the options are valid. */
        private val ModuleSettings.books
            get() = this[count].toInt()

        /** Has battery impact because covers in color cost more on an OLED screen. */
        val style = Setting.Choice(
            key = "style",
            label = R.string.recent_books_style,
            default = COMPACT_ID,
            batteryImpact = true,
            options = listOf(
                Setting.Option(COMPACT_ID, R.string.recent_books_style_compact),
                Setting.Option(COVERS_ID, R.string.recent_books_style_covers)
            )
        )
        val count = Setting.Choice(
            key = "count",
            label = R.string.recent_books_count,
            default = "5",
            batteryImpact = false,
            options = listOf(
                Setting.Option("1", R.string.recent_books_count_1),
                Setting.Option("2", R.string.recent_books_count_2),
                Setting.Option("3", R.string.recent_books_count_3),
                Setting.Option("5", R.string.recent_books_count_5),
                Setting.Option("10", R.string.recent_books_count_10)
            )
        )

        /** Has battery impact because color costs more on an OLED screen. */
        val coverColor =
            Setting.Toggle(key = "cover_color", label = R.string.covers_color, default = true, batteryImpact = true)
    }
}

/**
 * @param covers how to show the covers, or null for one line for each book. That is also all that fits in a low module.
 */
@Composable
private fun Books(
    books: List<KoreaderBook>,
    covers: ColorPolicy?,
    onOpen: (KoreaderBook) -> Unit,
    modifier: Modifier = Modifier
) = Column(modifier) {
    // Once for the whole list, because the reason is the same for every book.
    if (books.haveProgressElsewhere()) {
        SmallText(
            stringResource(R.string.progress_in_central_folder),
            Modifier.padding(vertical = BreuTheme.spacing.small)
        )
    }
    val room = rememberBookRoom()
    BoxWithConstraints {
        val key = { book: KoreaderBook -> book.uri.toString() }
        if (covers != null && constraints.maxHeight >= room.withCover) {
            WholeItems(books, key) { book -> BookRow(book, covers, room, onOpen = { onOpen(book) }) }
        } else {
            val lowest = with(LocalDensity.current) { room.line.toDp() }
            val shown = room.fittingIn(constraints.maxHeight, covers = false).coerceAtMost(books.size.coerceAtLeast(1))
            // In whole pixels, because rounding up would leave no room for the last book.
            val share = with(LocalDensity.current) { (constraints.maxHeight / shown).toDp() }
            val tallest = LocalMinimumInteractiveComponentSize.current +
                BreuTheme.spacing.extraRow(BreuTheme.themeSpacing)
            val height = share.coerceIn(lowest, maxOf(lowest, tallest))
            WholeItems(books.take(shown), key) { book ->
                BookLine(book, onOpen = { onOpen(book) }, Modifier.height(height))
            }
        }
    }
}

internal fun List<KoreaderBook>.haveProgressElsewhere() = any { it.progress == BookProgress.InCentralFolder }

/** How much of the module the line about the progress of these [books] takes, in pixels. */
@Composable
private fun heightAbove(books: List<KoreaderBook>?): (width: Int, spacing: Spacing) -> Int {
    val tells = books?.haveProgressElsewhere() == true
    val text = stringResource(R.string.progress_in_central_folder)
    val density = LocalDensity.current
    val style = BreuTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    return remember(tells, text, density, style, measurer) {
        { width, spacing ->
            if (tells) {
                measurer.measure(text, style, constraints = Constraints(maxWidth = width)).size.height +
                    with(density) { spacing.small.roundToPx() * 2 }
            } else {
                0
            }
        }
    }
}

/**
 * How much height each book takes, in pixels. It is the same for every book, so that the number of books that fit is
 * known without drawing them.
 *
 * @param line the lowest that a book in one line gets.
 * @param withCover a book with its cover, and [texts] of it at most for what is beside the cover.
 * @param titleLine one line of the title beside a cover.
 */
private class BookRoom(val line: Int, val withCover: Int, val texts: Int, val titleLine: Int) {
    /** How many books [height] shows. Where no cover fits, they are lines, and there is always one. */
    fun fittingIn(height: Int, covers: Boolean): Int =
        if (covers && height >= withCover) height / withCover else (height / line).coerceAtLeast(1)

    fun neededFor(books: Int, covers: Boolean): Int = books * if (covers) withCover else line
}

@Composable
private fun rememberBookRoom(): BookRoom {
    val spacing = BreuTheme.spacing
    val roomWith = rememberBookRooms()
    return remember(roomWith, spacing) { roomWith(spacing) }
}

/** The one for each spacing. */
@Composable
private fun rememberBookRooms(): (Spacing) -> BookRoom {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = BreuTheme.typography
    val theme = BreuTheme.themeSpacing
    return remember(measurer, density, typography, theme) {
        { spacing ->
            with(density) {
                fun heightOf(lines: Int, style: TextStyle) = measurer.measure("\n".repeat(lines - 1), style).size.height
                // Two lines of the title, one with the author and the progress, and the drawing of the progress.
                val texts = maxOf(
                    CoverHeight.roundToPx(),
                    heightOf(2, typography.articleTitle) + heightOf(1, typography.bodySmall) +
                        spacing.extraSmall.roundToPx() * 2
                )
                BookRoom(
                    line = ceil(maxOf(LowestLine, typography.bodySmall.fontSize.toDp() * TWO_LINES).toPx()).toInt() +
                        ceil(spacing.extraRow(theme).toPx()).toInt(),
                    withCover = texts + spacing.small.roundToPx() * 2,
                    texts = texts,
                    titleLine = heightOf(1, typography.articleTitle)
                )
            }
        }
    }
}

/** The title and the percentage. The title is only smaller, and then in two lines, when it is too long for one. */
@Composable
private fun BookLine(book: KoreaderBook, onOpen: () -> Unit, modifier: Modifier) = Row(
    modifier = modifier.opens(onOpen).fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    LineTitle(book.title, Modifier.weight(1f))
    // Without the progress there is no room to say why. With covers there is.
    (book.progress as? BookProgress.Known)?.let { progress ->
        val hasDrawing = progress.fraction != null || progress.status == BookStatus.Finished
        if (progressIsWide && hasDrawing) return@let SpokenDrawing(progress)
        val spoken = progressText(progress).orEmpty()
        shortProgressText(progress)?.let {
            SmallText(it, Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) })
        }
    }
}

/** The drawing in the place of the percentage, which screen readers still say. */
@Composable
private fun SpokenDrawing(progress: BookProgress.Known) {
    val spoken = progressText(progress).orEmpty()
    Box(Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) }) {
        BookProgressDrawing(progress, ProgressSize.Compact, Modifier.width(LineDrawing))
    }
}

/** Where the whole [title] has no room, only the part before the subtitle, as in the other reading modules. */
@Composable
private fun LineTitle(title: String, modifier: Modifier) = BoxWithConstraints(modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = BreuTheme.typography
    val (shown, style) = remember(title, typography, density, constraints) {
        val short = title.splitTitle().first
        measurer.fitWhole(title, typography, constraints)?.let { title to it }
            ?: (short to (measurer.fitWhole(short, typography, constraints) ?: lineStyles(typography).first()))
    }
    Text(
        text = shown,
        modifier = if (shown == title) Modifier else Modifier.spokenAs(title),
        style = style,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * The largest size when the whole title is in one line, or else the largest of the small ones that shows all of it.
 * Null when none does.
 */
private fun TextMeasurer.fitWhole(title: String, styles: BreuTypography, constraints: Constraints): TextStyle? {
    val large = styles.listTitle
    if (measure(title, large, softWrap = false).size.width <= constraints.maxWidth) return large
    return lineStyles(styles).firstOrNull {
        val layout = measure(title, it, constraints = Constraints(maxWidth = constraints.maxWidth))
        layout.lineCount <= 2 && layout.size.height <= constraints.maxHeight
    }
}

/** The small sizes of a title in two lines, from the largest to the smallest. */
private fun lineStyles(styles: BreuTypography): Sequence<TextStyle> =
    generateSequence(styles.bodySmall.fontSize.value) { it - 1 }
        .takeWhile { it >= styles.caption.fontSize.value }
        // In proportion to the letters, and low, so that two lines fit in the height of one row.
        .map { styles.listTitle.copy(fontSize = it.sp, lineHeight = LowLines) }

@Composable
internal fun Modifier.opens(onOpen: () -> Unit) = combinedClickable(
    onClickLabel = stringResource(R.string.open_in_koreader),
    role = Role.Button,
    onLongClickLabel = stringResource(R.string.open_menu),
    // The books fill much of the page, whose long press they must not take.
    onLongClick = LocalPressMenu.current::open,
    onClick = onOpen
)

@Composable
private fun BookRow(book: KoreaderBook, colorPolicy: ColorPolicy, room: BookRoom, onOpen: () -> Unit) = Row(
    modifier =
        Modifier
            .fillMaxWidth()
            .opens(onOpen)
            .heightIn(min = with(LocalDensity.current) { room.withCover.toDp() })
            .padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Cover(book.cover, colorPolicy)
    val known = book.progress as? BookProgress.Known
    // Beside a drawing, the gap below the title goes above the drawing, so that the row stays as tall as its cover.
    val belowTitle = if (known == null) BreuTheme.spacing.extraSmall else 0.dp
    TitleAndRest(room, belowTitle, Modifier.weight(1f)) {
        Text(
            text = book.title,
            style = BreuTheme.typography.articleTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)) {
            // On one line when both fit, so that a row is as tall as its cover and more books fit.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)
            ) {
                book.author?.let { SmallText(it, Modifier.padding(end = BreuTheme.themeSpacing.small), maxLines = 1) }
                when (book.progress) {
                    is BookProgress.Known -> progressText(book.progress)?.let { SmallText(it) }

                    // The list says it once.
                    BookProgress.InCentralFolder -> Unit

                    // Nothing is wrong: KOReader saves it later.
                    BookProgress.NotSaved -> Unit

                    BookProgress.Unreadable -> SmallText(stringResource(R.string.progress_unreadable))
                }
            }
            known?.let { BookProgressDrawing(it, ProgressSize.Compact) }
        }
    }
}

/**
 * The title, with [gap] below it, and then the rest. The title has one line instead of two when the author and the
 * progress do not fit in the same line, so that the row does not get taller than the others.
 */
@Composable
private fun TitleAndRest(room: BookRoom, gap: Dp, modifier: Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier) { (title, rest), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val below = rest.measure(loose)
        val left = room.texts - below.height - gap.roundToPx()
        val above = title.measure(loose.copy(maxHeight = maxOf(left, room.titleLine)))
        val top = above.height + gap.roundToPx()
        layout(constraints.maxWidth, top + below.height) {
            above.placeRelative(0, 0)
            below.placeRelative(0, top)
        }
    }

/** Always takes the same space, so that the titles line up. A book without a cover has an empty outline. */
@Composable
private fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy) =
    Box(modifier = Modifier.size(width = CoverWidth, height = CoverHeight), contentAlignment = Alignment.Center) {
        if (cover == null) {
            BreuCover(null, Modifier.matchParentSize())
        } else {
            BreuCover(cover, colorPolicy = colorPolicy)
        }
    }

private val CoverWidth = 56.dp
private val CoverHeight = 84.dp

/** Of a book in one line, in text of the usual size. */
private val LowestLine = 36.dp

/** Ten dots that are 10 dp from each other, as in docs/design/reticula/home. */
private val LineDrawing = 100.dp

private val LowLines = 1.2.em

/** The height of two lines of a title, compared with the size of its font. */
private const val TWO_LINES = 2.5f
