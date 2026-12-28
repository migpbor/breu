package dev.migpbor.breu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import kotlin.math.roundToInt

/** Rounded as KOReader does. The text and the drawing both use it, so they never disagree. */
private fun percentageOf(fraction: Double): Int = (fraction.coerceIn(0.0, 1.0) * 100).roundToInt()

/** Whether a book counts as finished: marked so in KOReader, or at 100% as the text would show it. */
internal fun isBookRead(fraction: Double?, finished: Boolean): Boolean =
    finished || (fraction != null && percentageOf(fraction) == 100)

/**
 * What goes beside a [BreuProgress], in every theme. A finished book has no percentage. Null when there is nothing to
 * say yet.
 *
 * @param fraction from 0 to 1, or null when it is not known.
 * @param finished marked as finished in KOReader, at any [fraction].
 */
@Composable
fun bookProgressText(fraction: Double?, finished: Boolean, onHold: Boolean = false): String? {
    val percentage = fraction?.let(::percentageOf)
    return when {
        isBookRead(fraction, finished) -> stringResource(R.string.book_read)
        percentage == null -> if (onHold) stringResource(R.string.book_on_hold) else null
        onHold -> stringResource(R.string.book_progress_on_hold, percentage)
        else -> stringResource(R.string.book_progress, percentage)
    }
}

/**
 * [bookProgressText] without the words that a list or a large number has no room for. A part that shows it says the
 * whole text to screen readers.
 */
@Composable
fun shortBookProgress(fraction: Double?, finished: Boolean, onHold: Boolean = false): String? = when {
    fraction == null || isBookRead(fraction, finished) -> bookProgressText(fraction, finished, onHold)
    else -> stringResource(R.string.book_percentage, percentageOf(fraction))
}
