package dev.migpbor.breu.modules.reading

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.HeightUse
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.koreader.KoreaderBook
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuTypography
import dev.migpbor.breu.ui.theme.Spacing
import dev.migpbor.breu.ui.theme.fullProgressIsOutside
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.progressIsWide
import dev.migpbor.breu.ui.theme.scaleIn
import kotlin.math.ceil

/** How the current book uses its place, whichever its form is there. */
@Composable
internal fun rememberBookHeight(state: ReadingState<KoreaderBook>?): HeightUse {
    val book = (state as? ReadingState.Ready)?.value
    val missing = state == ReadingState.NoKoreader
    val (title, subtitle) = book?.title?.splitTitle() ?: (stringResource(R.string.no_book_yet) to null)
    val details = when {
        book != null -> detailsOf(book, subtitle)
        missing -> listOf(Detail(stringResource(R.string.koreader_missing), PROBLEM_LINES))
        else -> emptyList()
    }
    val form = when {
        modulesAreSlats -> BookForm.Slat
        progressIsWide -> BookForm.Wide
        else -> BookForm.Full
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val styles = BreuTheme.typography
    val theme = BreuTheme.themeSpacing
    val progressIsOutside = fullProgressIsOutside
    val hasDrawing = (book?.progress as? BookProgress.Known)?.hasDrawing == true
    val hasButton = !missing
    return remember(title, details, form, measurer, density, styles, theme, progressIsOutside, hasDrawing, hasButton) {
        BookHeight(title, details, form, measurer, density, styles, theme, progressIsOutside, hasDrawing, hasButton)
    }
}

/** The form that the book has where there is room for it. */
private enum class BookForm { Full, Wide, Slat }

private class BookHeight(
    private val title: String,
    private val details: List<Detail>,
    private val form: BookForm,
    private val measurer: TextMeasurer,
    private val density: Density,
    private val styles: BreuTypography,
    private val theme: Spacing,
    private val progressIsOutside: Boolean,
    private val hasDrawing: Boolean,
    private val hasButton: Boolean
) : HeightUse {
    private val textScale = styles.scaleIn(density)

    override fun least(place: IntSize, spacing: Spacing): Int = with(density) {
        val width = place.width.toDp()
        // Around every form but the wide one.
        val inside = place.height.toDp() - theme.small * 2
        val slat = slatIn(place)
        val least = when {
            form == BookForm.Wide && hasRoomForWideBook(width, place.height.toDp(), textScale, theme) ->
                leastWideBook(width, place.height.toDp(), textScale, spacing, theme)

            form == BookForm.Slat && slat.fits -> slat.least(spacing) + spacing.small * 2

            form == BookForm.Full && inside >= FullHeight * textScale && width >= FullWidth ->
                leastFull(place.width, inside, spacing) + spacing.small * 2

            else -> inside + compactGaps(spacing, theme) + spacing.small * 2
        }
        // The parts are in whole pixels, so one more than their sum.
        ceil(least.toPx()).toInt() + if (spacing == theme) 0 else 1
    }.let { if (spacing == theme) it.coerceAtMost(place.height) else it }

    /** An open slat is only as tall as the form in it. */
    override fun used(place: IntSize): Int? {
        val slat = slatIn(place)
        if (form != BookForm.Slat || !slat.fits) return null
        return with(density) { ceil((slat.used + theme.small * 2).toPx()).toInt() }.coerceAtMost(place.height)
    }

    private fun slatIn(place: IntSize) = with(density) {
        SlatHeight(
            width = place.width.toDp(),
            height = place.height.toDp() - theme.small * 2,
            textScale = textScale,
            theme = theme,
            hasDrawing = hasDrawing,
            hasButton = hasButton
        )
    }

    /** The title and the cover keep their sizes, so that only what is empty below them goes. */
    private fun leastFull(width: Int, inside: Dp, spacing: Spacing): Dp = with(density) {
        val below = measurer.heightOf(details, styles, width)
        val lowest = lowestCover(progressIsOutside, theme, theme)
        val fit = measurer.fitTitle(
            title = title,
            styles = styles,
            width = width,
            room = inside.roundToPx() - theme.small.roundToPx() - below,
            tallest = FullCoverHeight.roundToPx(),
            lowest = lowest.roundToPx()
        )
        val ofTitle = measurer.heightOfTitle(title, fit.style, width)
        val content = minOf(inside, (fit.coverHeight + ofTitle + below).toDp() + theme.small)
        // With looser lines, what is beside the cover may need more than it.
        val taller = lowestCover(progressIsOutside, spacing, theme) - fit.coverHeight.toDp()
        val needed = content + (spacing.small - theme.small) + taller.coerceAtLeast(0.dp)
        maxOf(needed, FullHeight * textScale)
    }
}
