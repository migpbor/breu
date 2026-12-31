package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CornerSize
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.migpbor.breu.data.tasks.ListColor

// What modules show that is drawn in the same way in every theme, with its tokens. It has no slot.

/** Separates a cover as dark or as light as the page, and marks the place of one that is missing. */
@Composable
fun Modifier.coverOutline(): Modifier = border(BreuTheme.themeSpacing.line, MaterialTheme.colorScheme.outlineVariant)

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
            modifier = Modifier.padding(BreuTheme.themeSpacing.small)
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
            BreuTheme.themeSpacing.line,
            if (strongBorder) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline
        ),
    content = content
)

/** A part of a [BreuPanel] with another background. It has no corners of its own: the panel cuts it at its own. */
@Composable
fun BreuPanelGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer, content = content)

/** What opens from the bottom of the screen, as wide as it, with the line and the corners of a [BreuPanel] at its top. */
@Composable
fun BreuBottomPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val line = BreuTheme.themeSpacing.line
    val none = CornerSize(0.dp)
    Box(modifier.clipToBounds(), propagateMinConstraints = true) {
        Surface(
            // The line of the other sides is outside.
            modifier = Modifier.layout { measurable, constraints ->
                val outside = line.roundToPx()
                val panel = measurable.measure(constraints.offset(horizontal = 2 * outside, vertical = outside))
                layout(panel.width - 2 * outside, panel.height - outside) { panel.place(-outside, 0) }
            },
            shape = BreuTheme.shapes.other.copy(bottomStart = none, bottomEnd = none),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(line, MaterialTheme.colorScheme.outline)
        ) {
            Box(Modifier.padding(horizontal = line)) { content() }
        }
    }
}

/** Over a corner of an icon, when what it opens has something chosen. Screen readers need it in words. */
@Composable
fun BreuIconMark(modifier: Modifier = Modifier) = Box(
    modifier
        .offset(x = 2.dp, y = (-2).dp)
        .size(6.dp)
        .background(MaterialTheme.colorScheme.onBackground, BreuTheme.shapes.button)
)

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
            .padding(horizontal = BreuTheme.themeSpacing.medium),
    contentAlignment = Alignment.Center
) {
    Text(text = text, style = BreuTheme.typography.chosenFilter)
}

/**
 * The thin bar before a task, in the color of its list. The color gets lighter or darker where it would not be seen.
 * Screen readers skip it.
 *
 * @param color null for a task without a list, whose bar is gray.
 */
@Composable
fun BreuListBar(color: ListColor?, modifier: Modifier = Modifier, colorPolicy: ColorPolicy = BreuTheme.colorPolicy) =
    Bar(color, colorPolicy, MaterialTheme.colorScheme.background, modifier.size(width = 4.dp, height = 18.dp))

/**
 * The thin bar before an event of the calendar, in its own [color], which gets lighter or darker where it would not be
 * seen. Screen readers skip it.
 */
@Composable
fun BreuEventBar(color: Color, modifier: Modifier = Modifier, colorPolicy: ColorPolicy = BreuTheme.colorPolicy) {
    val background = MaterialTheme.colorScheme.background
    val seen = remember(color, colorPolicy, background) {
        colorPolicy.flatColor(ColorContent.CalendarItem, color).seenOn(background)
    }
    Box(modifier.size(width = 4.dp, height = 18.dp).background(seen, BreuTheme.shapes.other))
}

@Composable
private fun Bar(color: ListColor?, colorPolicy: ColorPolicy, background: Color, modifier: Modifier) {
    val outline = MaterialTheme.colorScheme.outline
    val seen = remember(color, colorPolicy, background, outline) {
        (color?.shown?.let { colorPolicy.flatColor(ColorContent.TaskList, it) } ?: outline).seenOn(background)
    }
    Box(modifier.background(seen, BreuTheme.shapes.other))
}

/**
 * One of the colors that a list can have, as in docs/design/calendar/task. The chosen one is wider.
 *
 * @param modifier also has what a tap does, and the name of the color for screen readers.
 */
@Composable
fun BreuListColor(
    color: ListColor,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) = Box(modifier.size(width = 36.dp, height = 44.dp).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) {
    Bar(
        color = color,
        colorPolicy = colorPolicy,
        background = MaterialTheme.colorScheme.background,
        modifier = Modifier.size(width = if (chosen) 14.dp else 6.dp, height = 28.dp)
    )
}

/** As in docs/design/calendar/task. Null for gray, which each theme has its own of. */
internal val ListColor.shown: Color?
    get() = when (this) {
        ListColor.Blue -> Color(0xFF3F78E0)
        ListColor.Green -> Color(0xFF34A06A)
        ListColor.Purple -> Color(0xFF8C5BD6)
        ListColor.Orange -> Color(0xFFE0782D)
        ListColor.Red -> Color(0xFFD0383F)
        ListColor.Yellow -> Color(0xFFD9A514)
        ListColor.Gray -> null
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
    val space = BreuTheme.themeSpacing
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

/**
 * One of a few choices that are beside each other, as in docs/design/use/position-and-space. The chosen one is filled.
 *
 * @param modifier also has what a tap does.
 */
@Composable
fun BreuChoiceButton(label: String, chosen: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val space = BreuTheme.themeSpacing
    Surface(
        modifier = modifier,
        shape = BreuTheme.shapes.button,
        color = if (chosen) colors.onBackground else colors.background,
        contentColor = if (chosen) colors.background else colors.onBackground,
        border = BorderStroke(space.line, if (chosen) colors.onBackground else colors.outlineVariant)
    ) {
        Box(
            modifier =
                Modifier
                    .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                    .padding(horizontal = space.small, vertical = space.small),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = if (chosen) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * One of several choices that are as wide as their text, as in docs/design/calendar/task. The chosen one is filled.
 *
 * @param modifier also has what a tap does.
 * @param listColor of the bar before the text, or null without one.
 */
@Composable
fun BreuChip(
    label: String,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    listColor: ListColor? = null,
    colorPolicy: ColorPolicy = BreuTheme.colorPolicy
) {
    val colors = MaterialTheme.colorScheme
    val background = if (chosen) colors.onBackground else colors.background
    Surface(
        modifier = modifier,
        shape = BreuTheme.shapes.button,
        color = background,
        contentColor = if (chosen) colors.background else colors.onBackground,
        border = BorderStroke(BreuTheme.themeSpacing.line, if (chosen) colors.onBackground else colors.outline)
    ) {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 14.dp, vertical = BreuTheme.themeSpacing.small),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (listColor != null) {
                Bar(listColor, colorPolicy, background, Modifier.size(width = 4.dp, height = 16.dp))
            }
            Text(
                text = label,
                style = if (chosen) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter
            )
        }
    }
}

/**
 * A number in a grid of them, such as a day of a month or an hour. The chosen one is filled.
 *
 * @param isNow whether it is the one of now, such as today, which is bold and underlined in every theme.
 * @param modifier also has what a tap does.
 */
@Composable
fun BreuGridNumber(number: String, chosen: Boolean, isNow: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = BreuTheme.shapes.button,
        color = if (chosen) colors.onBackground else colors.background,
        contentColor = if (chosen) colors.background else colors.onBackground
    ) {
        Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
            Text(
                text = number,
                style = if (chosen || isNow) BreuTheme.typography.chosenFilter else BreuTheme.typography.filter,
                textDecoration = if (isNow) TextDecoration.Underline else null,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * One of a few looks to choose from, with a small picture of it above its name.
 *
 * @param modifier also has what a tap does.
 */
@Composable
fun BreuPictureChoice(label: String, chosen: Boolean, modifier: Modifier = Modifier, picture: @Composable () -> Unit) =
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val colors = MaterialTheme.colorScheme
        BreuPicture(chosen, Modifier.fillMaxWidth(), picture)
        Text(
            text = label,
            style = BreuTheme.typography.caption.let { if (chosen) it.copy(fontWeight = FontWeight.SemiBold) else it },
            color = if (chosen) colors.onBackground else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

/** The place of a small picture, with a stronger line around it when it is [chosen]. Screen readers skip it. */
@Composable
fun BreuPicture(chosen: Boolean, modifier: Modifier = Modifier, picture: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = BreuTheme.themeSpacing.line
    Surface(
        modifier = modifier.height(52.dp).clearAndSetSemantics {},
        shape = BreuTheme.shapes.other,
        color = colors.background,
        border =
            if (chosen) BorderStroke(line * 2, colors.onBackground) else BorderStroke(line, colors.outlineVariant)
    ) {
        Box(Modifier.padding(horizontal = BreuTheme.themeSpacing.extraSmall), contentAlignment = Alignment.Center) {
            picture()
        }
    }
}
