package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** How large text is from which a line has no room for a second thing, or a word may be wider than its place. */
internal const val LARGE_TEXT = 1.3f

/** Whether the user, in Breu and in Android together, chose text that some places have to adapt to. */
internal val textIsLarge: Boolean
    @Composable @ReadOnlyComposable
    get() = BreuTheme.textScale >= LARGE_TEXT

/** For a text that changes its size: the line height in proportion to the letters. */
internal fun TextStyle.withProportionalLines(): TextStyle = copy(lineHeight = (lineHeight.value / fontSize.value).em)

/**
 * The [largest] size that shows the whole text without breaking a word, or else the [smallest] one.
 *
 * @property mayShorten whether a text that is too long also for the smallest size is shortened, in the largest size that
 * breaks no word.
 */
internal data class WholeWords(val largest: TextUnit, val smallest: TextUnit, val mayShorten: Boolean = false) :
    TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val shortened = mutableListOf<TextUnit>()
        generateSequence(largest.value) { it - 1 }.takeWhile { it > smallest.value }.map { it.sp }.forEach { size ->
            val layout = performLayout(constraints, text, size)
            if (layout.multiParagraph.minIntrinsicWidth > constraints.maxWidth) return@forEach
            if (!layout.hasVisualOverflow) return size
            shortened += size
        }
        if (!mayShorten || !performLayout(constraints, text, smallest).hasVisualOverflow) return smallest
        return shortened.firstOrNull() ?: smallest
    }
}

/**
 * What makes a text in [style] smaller only when large text does not fit, or null while the text is not large.
 *
 * @param mayShorten for a long text: it gets no smaller than usual text to be whole.
 */
@Composable
internal fun fitsLargeText(style: TextStyle, mayShorten: Boolean = false): TextAutoSize? {
    if (!textIsLarge) return null
    val smallest = style.fontSize / if (mayShorten) BreuTheme.textScale else 2f
    return remember(style, smallest, mayShorten) { WholeWords(style.fontSize, smallest, mayShorten) }
}
