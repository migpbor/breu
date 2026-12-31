package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R

/** Where each module that can move has its content. */
data class SamplePositions(val clock: ContentPosition, val book: ContentPosition, val favorites: ContentPosition)

/**
 * The clock, a book and two favorites as the user places them, smaller than on a page. The box is always as tall as the
 * loosest sample, so that what is below it does not move with a choice. It is only drawn: a tap on it is one on what is
 * around it, and screen readers skip it.
 */
@Composable
internal fun BreuPositionPreview(positions: SamplePositions, spaces: Spaces, modifier: Modifier = Modifier) =
    SmallSample(modifier) {
        val loose = SpaceChoice.Loose.factor
        Box(Modifier.drawWithContent {}) { Sample(positions, Spaces(loose, loose)) }
        Sample(positions, spaces)
    }

/**
 * The same as [BreuPositionPreview] in one [size] of the text, in a box that is always as tall as the largest one needs.
 */
@Composable
internal fun BreuTextSizePreview(
    size: TextSize,
    positions: SamplePositions,
    spaces: Spaces,
    modifier: Modifier = Modifier
) = SmallSample(modifier) {
    val sample = @Composable { shown: TextSize -> BreuTextSize(shown) { Sample(positions, spaces) } }
    Box(Modifier.drawWithContent {}) { sample(TextSize.entries.last()) }
    sample(size)
}

/** A box with [content] smaller than on a page, in which the usual text size is the one of the theme. */
@Composable
private fun SmallSample(modifier: Modifier, content: @Composable () -> Unit) = Surface(
    modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
    shape = BreuTheme.shapes.other,
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(BreuTheme.themeSpacing.line, MaterialTheme.colorScheme.outline)
) {
    val small = Density(LocalDensity.current.density * SCALE, fontScale = 1f)
    CompositionLocalProvider(LocalDensity provides small) {
        Box(Modifier.padding(BreuTheme.themeSpacing.large), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun Sample(positions: SamplePositions, spaces: Spaces) = BreuSpaces(spaces) {
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.moduleGap)) {
        SampleClock(positions.clock)
        SampleBook(positions.book)
        SampleFavorites(positions.favorites)
    }
}

@Composable
private fun SampleClock(position: ContentPosition) = Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small),
    horizontalAlignment = position.alignment
) {
    val time = stringResource(R.string.sample_time)
    if (numbersAreDrawn) {
        BreuTime(time, Modifier.heightIn(max = DrawnTime), position = position)
    } else {
        val style = BreuTheme.typography.clock
        Text(time, style = style.copy(fontSize = style.fontSize * SMALL_TIME, lineHeight = TextUnit.Unspecified))
    }
    Quiet(stringResource(R.string.sample_date))
}

@Composable
private fun SampleBook(position: ContentPosition) = Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = position.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    BreuPlainCover(title = null, Modifier.size(SmallCover))
    Column(
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall),
        horizontalAlignment = position.alignment
    ) {
        Text(stringResource(R.string.sample_book), style = BreuTheme.typography.articleTitle, maxLines = 1)
        Quiet(stringResource(R.string.sample_author))
    }
}

@Composable
private fun SampleFavorites(position: ContentPosition) = Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = position.alignment
) {
    Column(
        modifier = Modifier.width(IntrinsicSize.Max),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)
    ) {
        listOf(R.string.sample_first_app, R.string.sample_second_app).forEach { name ->
            Row(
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
private fun Quiet(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1
)

/** Of the sample, compared with a page. */
private const val SCALE = 0.6f

/** Of the time, compared with the largest one. */
private const val SMALL_TIME = 0.7f
private val DrawnTime = 72.dp
private val SmallCover = DpSize(48.dp, 72.dp)
