package dev.migpbor.breu.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// What modules show that is drawn in the same way in every theme, with its tokens. It has no slot.

/** The outline keeps a color close to the background visible, and stands alone when [fill] is transparent. */
@Composable
fun AppDot(fill: Color, modifier: Modifier = Modifier) = Box(
    modifier
        .size(BreuTheme.spacing.small + BreuTheme.spacing.extraSmall)
        .background(fill, CircleShape)
        .border(BreuTheme.spacing.line, MaterialTheme.colorScheme.outline, CircleShape)
)

/** Separates a cover as dark or as light as the page, and marks the place of one that is missing. */
@Composable
fun Modifier.coverOutline(): Modifier = border(BreuTheme.spacing.line, MaterialTheme.colorScheme.outlineVariant)

/** The plain background of a screen that is not a page, so the page background of the theme is not on it. */
@Composable
fun BreuScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background, content = content)

/** What opens over a page, such as a folder. */
@Composable
fun BreuPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Surface(
    modifier = modifier,
    shape = BreuTheme.shapes.other,
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(BreuTheme.spacing.line, MaterialTheme.colorScheme.outline),
    content = content
)

/**
 * Looks like a button inside something that takes the tap as a whole.
 *
 * @param large as tall as a button that takes the tap itself. Its text is in one line and gets smaller to fit.
 */
@Composable
fun BreuButtonLabel(text: String, modifier: Modifier = Modifier, large: Boolean = false) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.primary, shape = BreuTheme.shapes.button) {
        val space = BreuTheme.spacing
        Box(
            modifier =
                Modifier
                    .heightIn(min = if (large) LocalMinimumInteractiveComponentSize.current else 0.dp)
                    .padding(horizontal = if (large) space.large else space.medium, vertical = space.small),
            contentAlignment = Alignment.Center
        ) {
            val style = BreuTheme.typography.label
            if (large) {
                val sizes = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize)
                Text(text = text, style = style, autoSize = sizes, maxLines = 1, softWrap = false)
            } else {
                Text(text = text, style = style)
            }
        }
    }

/** The large [letter] of the alphabet index, in inverted colors. The [modifier] gives its size. */
@Composable
fun IndexLetter(letter: String, modifier: Modifier = Modifier) = Box(
    modifier = modifier.background(MaterialTheme.colorScheme.onBackground, BreuTheme.shapes.other),
    contentAlignment = Alignment.Center
) {
    Text(text = letter, style = BreuTheme.typography.indexLetter, color = MaterialTheme.colorScheme.background)
}
