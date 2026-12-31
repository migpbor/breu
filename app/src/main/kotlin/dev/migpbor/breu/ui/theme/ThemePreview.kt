package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import dev.migpbor.breu.R
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * A small page in [theme], drawn with its real variants. What it shows is always the same and never of the user. It has
 * the same size with large text, as a picture has, and says nothing to screen readers.
 *
 * @param withTabs whether the page has tabs at the bottom, or else the marks of pages that the user swipes.
 */
@Composable
internal fun BreuThemePreview(
    theme: Theme,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    coversInDots: Boolean = true,
    withTabs: Boolean = false
) = Box(
    modifier
        .width(PreviewWidth)
        .aspectRatio(PageWidth / PageHeight)
        .coverOutline()
        .clipToBounds()
        .clearAndSetSemantics {}
) {
    val small = Density(LocalDensity.current.density * (PreviewWidth / PageWidth), fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides small) {
        BreuTheme(darkTheme = darkTheme, theme = theme, coversInDots = coversInDots) {
            BreuPageBackground(Modifier.fillMaxSize()) { SamplePage(withTabs) }
        }
    }
}

private enum class SampleModule(val neverCloses: Boolean = false, val asksToStartOpen: Boolean = false) {
    Clock,
    Book(asksToStartOpen = true),
    RecentBooks,
    Days(neverCloses = true),
    Apps(neverCloses = true)
}

@Composable
private fun SamplePage(withTabs: Boolean) {
    val margins = BreuTheme.margins
    val space = BreuTheme.themeSpacing
    val slats = modulesAreSlats
    val inMargins = Modifier.absolutePadding(left = margins.left, right = margins.right)
    val open = openModules(SampleModule.entries.map { ArrangedModule(it.name, it.neverCloses, it.asksToStartOpen) })
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // The margins are inside the slats, which reach the edges.
                    .then(if (slats) Modifier else inMargins)
                    .pageContent(margins.left)
                    .padding(top = if (slats) 0.dp else space.medium),
            verticalArrangement = Arrangement.spacedBy(if (slats) 0.dp else space.medium)
        ) {
            val gap = with(LocalDensity.current) { space.medium.toPx().roundToInt() }
            SampleModule.entries.forEachIndexed { index, module ->
                val state = when {
                    module.neverCloses -> ModuleState.NeverCloses
                    module.name in open -> ModuleState.Open
                    else -> ModuleState.Closed
                }
                if (slats && module.neverCloses) Spacer(Modifier.height(space.medium))
                BreuPageEdges(margins) {
                    BreuModuleFrame(state, gapAbove = { gap.takeIf { index > 0 } }) {
                        Box(Modifier.fillMaxWidth()) {
                            if (state == ModuleState.Closed) ClosedSample(module) else OpenSample(module)
                        }
                    }
                }
            }
        }
        if (withTabs) {
            SampleTabs()
        } else {
            BreuPageIndicator(
                count = 3,
                current = 0,
                description = null,
                size = PageIndicatorSize.Page,
                modifier = inMargins.fillMaxWidth().padding(vertical = space.medium)
            )
        }
    }
}

/** As the bar of the tabs draws them, with the first one open. */
@Composable
private fun SampleTabs() = Row(Modifier.fillMaxWidth()) {
    val colors = MaterialTheme.colorScheme
    val space = BreuTheme.themeSpacing
    listOf(R.string.page_reading, R.string.library, R.string.page_everyday).forEachIndexed { index, name ->
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = space.extraSmall, vertical = space.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space.extraSmall)
        ) {
            BreuTabMark(current = index == 0)
            Text(
                text = stringResource(name),
                style = BreuTheme.typography.label,
                color = if (index == 0) colors.onBackground else colors.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ClosedSample(module: SampleModule) {
    val line = when (module) {
        SampleModule.Clock ->
            WideLine(stringResource(R.string.sample_time), stringResource(R.string.sample_date), large = true)

        else -> WideLine(stringResource(R.string.recent_books), stringResource(R.string.recent_books_count_1))
    }
    BreuClosedLine(line.main, line.aside, wide = line)
}

@Composable
private fun OpenSample(module: SampleModule) = when (module) {
    SampleModule.Clock -> Column {
        val time = Modifier.then(if (numbersAreDrawn) Modifier.heightIn(max = DrawnTime) else Modifier)
        BreuTime(stringResource(R.string.sample_time), time)
        Quiet(stringResource(R.string.sample_date))
    }

    SampleModule.Book -> SampleBook()

    SampleModule.RecentBooks -> SampleRow(stringResource(R.string.sample_other_book), fraction = 0.7)

    SampleModule.Days -> SampleDays()

    SampleModule.Apps -> Row {
        listOf(R.string.sample_first_app, R.string.sample_second_app).forEach { name ->
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BreuAppMarker(color = null)
                Text(stringResource(name), style = BreuTheme.typography.favoriteName, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SampleBook() = Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
    val title = stringResource(R.string.sample_book)
    Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
        val cover = if (progressIsWide) LowCover else SampleCover
        if (coversAreRedrawn) {
            BreuCover(sampleCover, Modifier.size(cover))
        } else {
            BreuPlainCover(title, Modifier.size(cover))
        }
        Column(Modifier.height(cover.height), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title, style = BreuTheme.typography.articleTitle, maxLines = 1)
                Quiet(stringResource(R.string.sample_author))
            }
            BreuNumber(shortBookProgress(READ, finished = false).orEmpty(), spoken = "")
            BreuButtonLabel(stringResource(R.string.continue_reading))
        }
    }
    BreuProgress(READ, finished = false, ProgressSize.Full, description = null)
}

@Composable
private fun SampleRow(title: String, fraction: Double) = Row(
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(title, style = BreuTheme.typography.listTitle, maxLines = 1, modifier = Modifier.weight(1f))
    BreuProgress(fraction, finished = false, ProgressSize.Compact, Modifier.width(RowProgress), description = null)
}

/** The last week of a year, with today and another day selected. */
@Composable
private fun SampleDays() = Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    listOf(0, 2, 0, 1, 3, 1, 0).forEachIndexed { index, items ->
        val date = FirstSampleDay.plusDays(index.toLong())
        BreuCalendarDay(
            day = CalendarDay(
                date = date,
                isToday = index == 1,
                isSelected = index == 4,
                isInOtherMonth = date.month != FirstSampleDay.month,
                // Gray, as the app markers.
                items = List(items) { CalendarItem(color = null) }
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Quiet(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1
)

/** On the screen. */
private val PreviewWidth = 132.dp

/** Of the page before it is made small. */
private val PageWidth = 360.dp
private val PageHeight = 576.dp

private val SampleCover = DpSize(96.dp, 144.dp)

/** With a wide progress below it. */
private val LowCover = DpSize(84.dp, 126.dp)
private val DrawnTime = 96.dp

/** A made up picture in grays: a light circle over a landscape. */
private val sampleCover: Bitmap by lazy {
    val image = createBitmap(80, 120)
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun gray(value: Int) = paint.apply { color = android.graphics.Color.rgb(value, value, value) }
    canvas.drawRect(0f, 0f, 80f, 120f, gray(50))
    canvas.drawCircle(50f, 38f, 20f, gray(235))
    canvas.drawRect(0f, 78f, 80f, 98f, gray(120))
    canvas.drawRect(0f, 98f, 80f, 120f, gray(180))
    image
}
private val RowProgress = 80.dp
private val FirstSampleDay = LocalDate.of(2026, 12, 27)

/** How much of the sample book was read. */
private const val READ = 0.47
