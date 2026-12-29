package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// What modules show that is drawn in the same way in every theme, with its tokens. It has no slot.

/** Separates a cover as dark or as light as the page, and marks the place of one that is missing. */
@Composable
fun Modifier.coverOutline(): Modifier = border(BreuTheme.spacing.line, MaterialTheme.colorScheme.outlineVariant)

/** The picture of a cover as it is, also in a theme that draws covers in its own way. */
@Composable
fun BreuCoverPicture(cover: Bitmap, colorPolicy: ColorPolicy, modifier: Modifier = Modifier) = Image(
    bitmap = remember(cover) { cover.asImageBitmap() },
    contentDescription = null,
    colorFilter = colorPolicy.imageFilter(ColorContent.BookCover),
    modifier =
        modifier
            .aspectRatio(cover.width / cover.height.toFloat())
            .coverOutline()
)

/** The gray cover of a book that has none, with its [title], or empty while its own cover is being read. */
@Composable
fun BreuPlainCover(title: String?, modifier: Modifier = Modifier) = Box(
    // Screen readers find the title beside it.
    modifier.background(MaterialTheme.colorScheme.outlineVariant).clearAndSetSemantics {}
) {
    if (title != null) {
        Text(
            text = title,
            style = BreuTheme.typography.coverTitle,
            color = MaterialTheme.colorScheme.onBackground,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(BreuTheme.spacing.small)
        )
    }
}

/** One of the things that a list can be limited to. The chosen one has a line below it, except in a theme of slats. */
@Composable
fun BreuFilter(label: String, chosen: Boolean, onChoose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val line = BreuTheme.spacing.line * 2
    val gap = BreuTheme.spacing.extraSmall
    val least = LocalMinimumInteractiveComponentSize.current
    // Between slats the only lines are the ones that separate them, and the weight says which one is chosen.
    val hasLine = chosen && !modulesAreSlats
    Box(
        modifier =
            modifier
                .selectable(selected = chosen, role = Role.Tab, onClick = onChoose)
                // Unlike Material's own modifier, a short label stays at the start, in line with what is above it.
                .sizeIn(minWidth = least, minHeight = least),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            style = if (chosen) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter,
            color = if (chosen) colors.onBackground else colors.onSurfaceVariant,
            modifier = Modifier.drawBehind {
                val top = Offset(0f, size.height + gap.toPx())
                if (hasLine) drawRect(colors.onBackground, top, Size(size.width, line.toPx()))
            }
        )
    }
}

/** The plain background of a screen that is not a page, so the page background of the theme is not on it. */
@Composable
fun BreuScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background, content = content)

/**
 * What opens over a page, such as a folder.
 *
 * @param strongBorder as bright as the text, for one whose parts have lines of their own.
 */
@Composable
fun BreuPanel(modifier: Modifier = Modifier, strongBorder: Boolean = false, content: @Composable () -> Unit) = Surface(
    modifier = modifier,
    shape = BreuTheme.shapes.other,
    color = MaterialTheme.colorScheme.background,
    border =
        BorderStroke(
            BreuTheme.spacing.line,
            if (strongBorder) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline
        ),
    content = content
)

/** A part of a [BreuPanel] with another background. It has no corners of its own: the panel cuts it at its own. */
@Composable
fun BreuPanelGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer, content = content)

/** One line over whatever is open that says what was just done, in inverted colors so that it stands out. */
@Composable
fun BreuNotice(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Surface(
    modifier = modifier,
    shape = BreuTheme.shapes.other,
    color = MaterialTheme.colorScheme.inverseSurface,
    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    content = content
)

/** What can be done about a [BreuNotice], at its end. */
@Composable
fun BreuNoticeButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier =
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = BreuTheme.spacing.medium),
    contentAlignment = Alignment.Center
) {
    Text(text = text, style = BreuTheme.typography.chosenFilter)
}

/**
 * Looks like a button inside something that takes the tap as a whole.
 *
 * @param large as tall as a button that takes the tap itself. Its text is in one line and gets smaller to fit.
 * @param height of a [large] one.
 */
@Composable
fun BreuButtonLabel(
    text: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    height: Dp = LocalMinimumInteractiveComponentSize.current
) = Surface(modifier = modifier, color = MaterialTheme.colorScheme.primary, shape = BreuTheme.shapes.button) {
    val space = BreuTheme.spacing
    Box(
        modifier =
            Modifier
                .heightIn(min = if (large) height else 0.dp)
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
