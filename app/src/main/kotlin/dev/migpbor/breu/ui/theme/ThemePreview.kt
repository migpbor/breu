package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.StringRes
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import dev.migpbor.breu.R
import dev.migpbor.breu.data.tasks.ListColor
import java.time.LocalDate
import kotlin.math.roundToInt

/** What is before the name of an app in a small page. */
internal enum class SampleMark { Icon, Marker, None }

/**
 * What a small page shows of the answers about apps and color.
 *
 * @param inColor whether the cover, the events and the task have their colors, whatever the apps have.
 */
internal data class SampleLook(val apps: SampleMark, val appsInColor: Boolean, val inColor: Boolean)

/**
 * A small page in [theme], drawn with its real variants. What it shows is always the same and never of the user. It has
 * the same size with large text, as a picture has, and says nothing to screen readers.
 *
 * @param withTabs whether the page has tabs at the bottom, or else the marks of pages that the user swipes.
 * @param look puts everything that can have color on the page, or null for a page that is only about the theme.
 */
@Composable
internal fun BreuThemePreview(
    theme: Theme,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    coversInDots: Boolean = true,
    withTabs: Boolean = false,
    look: SampleLook? = null
) = SmallPage(theme, darkTheme, PageHeight, modifier, coversInDots, policy(look?.inColor != false)) {
    SamplePage(withTabs, look)
}

/** Only the apps of a small page, with [mark] before their names. The rest is as in [BreuThemePreview]. */
@Composable
internal fun BreuAppsPreview(
    theme: Theme,
    darkTheme: Boolean,
    mark: SampleMark,
    inColor: Boolean,
    modifier: Modifier = Modifier
) = SmallPage(theme, darkTheme, AppsHeight, modifier) {
    val margins = BreuTheme.margins
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .absolutePadding(left = margins.left, right = margins.right)
                .pageContent(margins.left),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium, Alignment.CenterVertically)
    ) {
        SampleApp.entries.chunked(2).forEach { SampleApps(it, mark, inColor) }
    }
}

@Composable
private fun SmallPage(
    theme: Theme,
    darkTheme: Boolean,
    height: Dp,
    modifier: Modifier,
    coversInDots: Boolean = true,
    colorPolicy: ColorPolicy = ColorPolicy(),
    content: @Composable () -> Unit
) = Box(
    modifier
        .width(PreviewWidth)
        .aspectRatio(PageWidth / height)
        .coverOutline()
        .clipToBounds()
        .clearAndSetSemantics {}
) {
    val small = Density(LocalDensity.current.density * (PreviewWidth / PageWidth), fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides small) {
        BreuTheme(darkTheme = darkTheme, theme = theme, colorPolicy = colorPolicy, coversInDots = coversInDots) {
            BreuPageBackground(Modifier.fillMaxSize(), content)
        }
    }
}

private fun policy(inColor: Boolean) = if (inColor) ColorPolicy() else ColorPolicy(inColor = emptySet())

private enum class SampleModule(val neverCloses: Boolean = false, val asksToStartOpen: Boolean = false) {
    Clock,
    Book(asksToStartOpen = true),
    RecentBooks,
    Days(neverCloses = true),
    Apps(neverCloses = true)
}

@Composable
private fun SamplePage(withTabs: Boolean, look: SampleLook?) {
    val margins = BreuTheme.margins
    val space = BreuTheme.themeSpacing
    val slats = modulesAreSlats
    val inMargins = Modifier.absolutePadding(left = margins.left, right = margins.right)
    // The recent books have nothing in color, and the task needs their room.
    val modules = SampleModule.entries.filter { look == null || it != SampleModule.RecentBooks }
    val open = openModules(modules.map { ArrangedModule(it.name, it.neverCloses, it.asksToStartOpen) })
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
            modules.forEachIndexed { index, module ->
                val state = when {
                    module.neverCloses -> ModuleState.NeverCloses
                    module.name in open -> ModuleState.Open
                    else -> ModuleState.Closed
                }
                if (slats && module.neverCloses) Spacer(Modifier.height(space.medium))
                BreuPageEdges(margins) {
                    BreuModuleFrame(state, gapAbove = { gap.takeIf { index > 0 } }) {
                        Box(Modifier.fillMaxWidth()) {
                            if (state == ModuleState.Closed) ClosedSample(module) else OpenSample(module, look)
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
private fun OpenSample(module: SampleModule, look: SampleLook?) = when (module) {
    SampleModule.Clock -> Column {
        val time = Modifier.then(if (numbersAreDrawn) Modifier.heightIn(max = DrawnTime) else Modifier)
        BreuTime(stringResource(R.string.sample_time), time)
        Quiet(stringResource(R.string.sample_date))
    }

    SampleModule.Book -> SampleBook(hasPicture = look != null)

    SampleModule.RecentBooks -> SampleRow(stringResource(R.string.sample_other_book), fraction = 0.7)

    SampleModule.Days -> if (look == null) {
        SampleDays(colors = null)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
            SampleDays(EventColors)
            SampleTask()
        }
    }

    SampleModule.Apps ->
        SampleApps(SampleApp.entries.take(2), look?.apps ?: SampleMark.Marker, look?.appsInColor)
}

/**
 * The [apps] beside each other, as among the favorites.
 *
 * @param inColor null for a page that is only about the theme, whose markers are all the same gray.
 */
@Composable
private fun SampleApps(apps: List<SampleApp>, mark: SampleMark, inColor: Boolean?) = Row {
    val policy = policy(inColor == true)
    apps.forEach { app ->
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (mark) {
                SampleMark.Icon -> SampleIcon(app, policy)
                SampleMark.Marker -> BreuAppMarker(app.color.takeIf { inColor != null }, colorPolicy = policy)
                SampleMark.None -> Unit
            }
            Text(stringResource(app.label), style = BreuTheme.typography.favoriteName, maxLines = 1)
        }
    }
}

/** Apps that do not exist, each with the [color] of its icon and a [glyph] in a square whose side is 1. */
private enum class SampleApp(@param:StringRes val label: Int, val color: Color, val glyph: Path.() -> Unit) {
    Messages(
        R.string.sample_first_app,
        Color(0xFF34A06A),
        {
            addRect(Rect(0.22f, 0.26f, 0.78f, 0.62f))
            addPolygon(0.32f to 0.6f, 0.52f to 0.6f, 0.32f to 0.8f)
        }
    ),
    Camera(R.string.sample_second_app, Color(0xFF3F78E0), { addOval(Rect(0.26f, 0.26f, 0.74f, 0.74f)) }),
    Music(R.string.sample_third_app, Color(0xFFE0782D), { addPolygon(0.34f to 0.24f, 0.78f to 0.5f, 0.34f to 0.76f) }),
    Maps(
        R.string.sample_fourth_app,
        Color(0xFFD0383F),
        { addPolygon(0.5f to 0.2f, 0.8f to 0.5f, 0.5f to 0.8f, 0.2f to 0.5f) }
    )
}

private fun Path.addPolygon(vararg points: Pair<Float, Float>) {
    points.forEachIndexed { index, (x, y) -> if (index == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

@Composable
private fun SampleIcon(app: SampleApp, colorPolicy: ColorPolicy) = Spacer(
    Modifier.size(BreuTheme.themeSpacing.extraLarge).drawWithCache {
        val glyph = Path().apply(app.glyph).apply {
            transform(Matrix().apply { scale(size.width, size.height) })
        }
        val color = colorPolicy.flatColor(ColorContent.AppIcon, app.color)
        val corner = CornerRadius(size.width * ICON_CORNER)
        onDrawBehind {
            drawRoundRect(color, cornerRadius = corner)
            drawPath(glyph, Color.White)
        }
    }
)

@Composable
private fun SampleTask() = Row(
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small),
    verticalAlignment = Alignment.CenterVertically
) {
    BreuListBar(ListColor.Purple)
    BreuCheckbox(checked = false, kind = CheckboxKind.OnOff)
    Text(stringResource(R.string.sample_task), style = BreuTheme.typography.body, maxLines = 1)
}

/** @param hasPicture whether the cover is a picture in color in every theme. */
@Composable
private fun SampleBook(hasPicture: Boolean) =
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
        val title = stringResource(R.string.sample_book)
        Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium)) {
            val cover = if (progressIsWide) LowCover else SampleCover
            when {
                hasPicture -> BreuCover(coverInColor, Modifier.size(cover))
                coversAreRedrawn -> BreuCover(sampleCover, Modifier.size(cover))
                else -> BreuPlainCover(title, Modifier.size(cover))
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

/**
 * The last week of a year, with today and another day selected.
 *
 * @param colors of the events, or null for gray ones, as the app markers of a page without a look.
 */
@Composable
private fun SampleDays(colors: List<Color>?) = Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    listOf(0, 2, 0, 1, 3, 1, 0).forEachIndexed { index, items ->
        val date = FirstSampleDay.plusDays(index.toLong())
        BreuCalendarDay(
            day = CalendarDay(
                date = date,
                isToday = index == 1,
                isSelected = index == 4,
                isInOtherMonth = date.month != FirstSampleDay.month,
                items = List(items) { item -> CalendarItem(colors?.let { it[(index + item) % it.size] }) }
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

/** With room for two lines of apps. */
private val AppsHeight = 144.dp

private val EventColors = listOf(Color(0xFF3F78E0), Color(0xFFE0782D), Color(0xFF34A06A))

/** Of an icon, for a side of 1. */
private const val ICON_CORNER = 0.25f

private val SampleCover = DpSize(96.dp, 144.dp)

/** With a wide progress below it. */
private val LowCover = DpSize(84.dp, 126.dp)
private val DrawnTime = 96.dp

/** A made up picture in grays: a light circle over a landscape. */
private val sampleCover: Bitmap by lazy {
    fun gray(value: Int) = android.graphics.Color.rgb(value, value, value)
    drawnCover(sky = gray(50), circle = gray(235), far = gray(120), near = gray(180))
}

/** The same picture in color. */
private val coverInColor: Bitmap by lazy {
    fun rgb(red: Int, green: Int, blue: Int) = android.graphics.Color.rgb(red, green, blue)
    drawnCover(sky = rgb(28, 58, 110), circle = rgb(250, 214, 90), far = rgb(196, 84, 52), near = rgb(226, 150, 74))
}

private fun drawnCover(sky: Int, circle: Int, far: Int, near: Int): Bitmap {
    val image = createBitmap(80, 120)
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun of(value: Int) = paint.apply { color = value }
    canvas.drawRect(0f, 0f, 80f, 120f, of(sky))
    canvas.drawCircle(50f, 38f, 20f, of(circle))
    canvas.drawRect(0f, 78f, 80f, 98f, of(far))
    canvas.drawRect(0f, 98f, 80f, 120f, of(near))
    return image
}
private val RowProgress = 80.dp
private val FirstSampleDay = LocalDate.of(2026, 12, 27)

/** How much of the sample book was read. */
private const val READ = 0.47
