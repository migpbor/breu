package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.pageContent

/**
 * What is around every screen of settings, of edit mode and of a setup: the background and the margins of a page. No
 * screen draws its own, which a test checks. A line at the bottom, outside what scrolls, says when a change was not
 * saved.
 *
 * @param saveFailures how many changes in a row could not be saved.
 * @param content gets the size that a page would have here, with its margins.
 */
@Composable
internal fun ScreenFrame(saveFailures: Int, modifier: Modifier = Modifier, content: @Composable (DpSize) -> Unit) {
    val margins = BreuTheme.margins
    BreuPageBackground(modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .safeDrawingPadding()
                    .absolutePadding(left = margins.left, right = margins.right)
                    .pageContent(margins.left)
        ) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content(DpSize(margins.left + maxWidth + margins.right, maxHeight))
            }
            SaveFailedLine(saveFailures)
        }
    }
}

/**
 * The name of a screen in a [ScreenFrame], which gets smaller before a word is broken.
 *
 * @param action what is at the end of the line, such as an [Entry] that closes the screen. With large text it goes
 * below, because the title needs the whole width.
 * @param description what screen readers say in place of the text.
 */
@Composable
internal fun ScreenTitle(
    text: String,
    maxLines: Int = Int.MAX_VALUE,
    description: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val title = @Composable { modifier: Modifier ->
        val spoken = if (description == null) modifier else modifier.semantics { contentDescription = description }
        Heading(text, BreuTheme.typography.pageTitle, BreuTheme.typography.articleTitle, spoken, maxLines)
    }
    when {
        action == null -> title(Modifier)

        LocalDensity.current.fontScale >= LARGE_TEXT -> Column {
            title(Modifier)
            action()
        }

        else -> Row(
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            title(Modifier.weight(1f))
            action()
        }
    }
}

/**
 * The top of a screen of the settings of Breu: the way back, and the title below it.
 *
 * @param back the name of the screen that [onBack] goes to.
 * @param description what screen readers say in place of the title.
 * @param onDone ends what the screen is for, with a button at the end of the first line; null when it has none.
 * @param onDelete the same place for deleting what the screen is about.
 */
@Composable
internal fun ScreenHeader(
    title: String,
    back: String,
    onBack: () -> Unit,
    maxLines: Int = Int.MAX_VALUE,
    description: String? = null,
    onDone: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) = Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.extraSmall)) {
    ScreenTopLine(back, onBack, onDone, onDelete)
    ScreenTitle(title, maxLines, description)
}

/** The first line of a [ScreenHeader], for a screen whose title is more than text. */
@Composable
internal fun ScreenTopLine(
    back: String,
    onBack: () -> Unit,
    onDone: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val type = BreuTheme.typography
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        HeaderButton(back, type.filter, colors.onSurfaceVariant, stringResource(R.string.go_back), onBack)
        if (onDone != null) {
            HeaderButton(stringResource(R.string.done), type.chosenFilter, colors.onBackground, null, onDone)
        }
        if (onDelete != null) {
            HeaderButton(stringResource(R.string.delete), type.filter, colors.onSurfaceVariant, null, onDelete)
        }
    }
}

/** @param clickLabel what a tap does, for screen readers, or null when the text says it. */
@Composable
private fun HeaderButton(text: String, style: TextStyle, color: Color, clickLabel: String?, onClick: () -> Unit) = Box(
    modifier =
        Modifier
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .sizeIn(
                minWidth = LocalMinimumInteractiveComponentSize.current,
                minHeight = LocalMinimumInteractiveComponentSize.current
            ),
    contentAlignment = Alignment.CenterStart
) {
    Text(text = text, style = style, color = color)
}

/**
 * The quiet name of a group inside a screen of the settings of Breu, whose entries have their value below them. A
 * [SectionTitle] is for a longer form, such as the settings of a module.
 */
@Composable
internal fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(bottom = BreuTheme.spacing.extraSmall).semantics { heading() }
)

/**
 * A screen of the settings with one choice, inside a [ScreenFrame].
 *
 * @param options what is below the header, such as [SettingOptions].
 */
@Composable
internal fun ChoiceColumn(
    title: String,
    back: String,
    onBack: () -> Unit,
    options: @Composable ColumnScope.() -> Unit
) = ScreenColumn {
    BackHandler(onBack = onBack)
    ScreenHeader(title, back, onBack)
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small), content = options)
}

/** The name of a group of settings or of entries. */
@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Heading(text, BreuTheme.typography.sectionTitle, BreuTheme.typography.listTitle, modifier)

/** From the size of [largest] down to the one of [smallest]. */
@Composable
private fun Heading(
    text: String,
    largest: TextStyle,
    smallest: TextStyle,
    modifier: Modifier,
    maxLines: Int = Int.MAX_VALUE
) = Text(
    text = text,
    // In proportion to the letters, because their size may change.
    style = largest.copy(lineHeight = (largest.lineHeight.value / largest.fontSize.value).em),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    autoSize = remember(largest, smallest) { WholeWords(largest.fontSize, smallest.fontSize) },
    modifier = modifier.semantics { heading() }
)

/** The [largest] size that shows the whole text without breaking a word, or else the [smallest] one. */
private data class WholeWords(val largest: TextUnit, val smallest: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit =
        generateSequence(largest.value) { it - 1 }
            .takeWhile { it > smallest.value }
            .map { it.sp }
            .find { size ->
                val layout = performLayout(constraints, text, size)
                !layout.hasVisualOverflow && layout.multiParagraph.minIntrinsicWidth <= constraints.maxWidth
            } ?: smallest
}

/** The scrolling part of a [ScreenFrame]. */
@Composable
internal fun ScreenColumn(scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) =
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = BreuTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large),
        content = content
    )

/**
 * Compose tells screen readers about a live region only when something changes inside one that is already on screen. So
 * the region is always there, never with an empty size, and each failure replaces the line to be read again.
 */
@Composable
private fun SaveFailedLine(failures: Int) = Box(
    modifier = Modifier.fillMaxWidth().heightIn(min = BreuTheme.spacing.line).semantics {
        liveRegion =
            LiveRegionMode.Polite
    }
) {
    if (failures > 0) {
        BreuDivider()
        key(failures) {
            Box(Modifier.padding(vertical = BreuTheme.spacing.medium)) { Note(stringResource(R.string.save_failed)) }
        }
    }
}

/** The font scale from which a line has no room for a second thing beside its name. */
internal const val LARGE_TEXT = 1.3f
