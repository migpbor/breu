package dev.migpbor.breu.ui.theme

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
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import kotlin.math.roundToInt

/**
 * A small page in [theme], drawn with its real variants. What it shows is always the same and never of the user. It has
 * the same size with large text, as a picture has, and says nothing to screen readers.
 */
@Composable
internal fun BreuThemePreview(theme: Theme, darkTheme: Boolean, modifier: Modifier = Modifier) = Box(
    modifier
        .width(PreviewWidth)
        .aspectRatio(PageWidth / PageHeight)
        .coverOutline()
        .clipToBounds()
        .clearAndSetSemantics {}
) {
    val small = Density(LocalDensity.current.density * (PreviewWidth / PageWidth), fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides small) {
        BreuTheme(darkTheme = darkTheme, theme = theme) {
            BreuPageBackground(Modifier.fillMaxSize()) { SamplePage() }
        }
    }
}

private enum class SampleModule(val neverCloses: Boolean = false, val asksToStartOpen: Boolean = false) {
    Clock,
    Book(asksToStartOpen = true),
    RecentBooks,
    Apps(neverCloses = true)
}

@Composable
private fun SamplePage() {
    val margins = BreuTheme.margins
    val space = BreuTheme.spacing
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
        BreuPageIndicator(
            count = 3,
            current = 0,
            description = null,
            size = PageIndicatorSize.Page,
            modifier = inMargins.fillMaxWidth().padding(vertical = space.medium)
        )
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
        Text(stringResource(R.string.sample_time), style = BreuTheme.typography.clock)
        Quiet(stringResource(R.string.sample_date))
    }

    SampleModule.Book -> SampleBook()

    SampleModule.RecentBooks -> SampleRow(stringResource(R.string.sample_other_book), fraction = 0.7)

    SampleModule.Apps -> Row {
        listOf(R.string.sample_first_app, R.string.sample_second_app).forEach { name ->
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BreuAppMarker(color = null)
                Text(stringResource(name), style = BreuTheme.typography.favoriteName, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SampleBook() = Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
    val title = stringResource(R.string.sample_book)
    Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
        BreuPlainCover(title, Modifier.size(CoverWidth, CoverHeight))
        Column(Modifier.height(CoverHeight), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title, style = BreuTheme.typography.articleTitle, maxLines = 1)
                Quiet(stringResource(R.string.sample_author))
            }
            Text(shortBookProgress(READ, finished = false).orEmpty(), style = BreuTheme.typography.bookProgress)
            BreuButtonLabel(stringResource(R.string.continue_reading))
        }
    }
    BreuProgress(READ, finished = false, ProgressSize.Full, description = null)
}

@Composable
private fun SampleRow(title: String, fraction: Double) = Row(
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(title, style = BreuTheme.typography.listTitle, maxLines = 1, modifier = Modifier.weight(1f))
    BreuProgress(fraction, finished = false, ProgressSize.Compact, Modifier.width(RowProgress), description = null)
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
private val PageHeight = 500.dp

private val CoverWidth = 96.dp
private val CoverHeight = 144.dp
private val RowProgress = 80.dp

/** How much of the sample book was read. */
private const val READ = 0.47
