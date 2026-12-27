package dev.migpbor.breu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState

/**
 * How much of a book was read. It is full when the book counts as finished, by the same rule as [bookProgressText].
 *
 * @param fraction from 0 to 1.
 * @param finished marked as finished in KOReader, whatever the [fraction] is.
 * @param description what screen readers say, or null when the text beside it says it, so that it is read only once.
 */
@Composable
fun BreuProgress(
    fraction: Double,
    finished: Boolean,
    size: ProgressSize,
    modifier: Modifier = Modifier,
    description: String? = bookProgressText(fraction, finished)
) {
    val read = isBookRead(fraction, finished)
    val shown = if (read) 1f else fraction.coerceIn(0.0, 1.0).toFloat()
    BreuTheme.slots.progress.Progress(
        fraction = shown,
        finished = read,
        size = size,
        modifier = modifier.clearAndSetSemantics {
            if (description != null) {
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                stateDescription = description
            }
        }
    )
}

/** The mark of a value. What the user taps is the row around it, which has the label. */
@Composable
fun BreuCheckbox(checked: Boolean, kind: CheckboxKind, modifier: Modifier = Modifier) =
    BreuTheme.slots.checkbox.Checkbox(
        checked = checked,
        kind = kind,
        modifier = modifier.clearAndSetSemantics {
            when (kind) {
                CheckboxKind.OnOff -> {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(checked)
                }

                CheckboxKind.OneOfSeveral -> {
                    role = Role.RadioButton
                    selected = checked
                }
            }
        }
    )

/** Screen readers skip it. */
@Composable
fun BreuDivider(modifier: Modifier = Modifier) = BreuTheme.slots.divider.Divider(modifier.clearAndSetSemantics {})

/**
 * Which of [count] pages, or modules of a stack, is on screen.
 *
 * @param description what screen readers say for the whole row, or null when something else says it.
 */
@Composable
fun BreuPageIndicator(
    count: Int,
    current: Int,
    description: String?,
    size: PageIndicatorSize,
    modifier: Modifier = Modifier
) = BreuTheme.slots.pageIndicator.Row(
    count = count,
    current = current,
    size = size,
    modifier = modifier.clearAndSetSemantics { description?.let { contentDescription = it } }
)

/** The mark of the current tab. Screen readers skip it, because the tab itself says whether it is selected. */
@Composable
fun BreuTabMark(current: Boolean, modifier: Modifier = Modifier) =
    BreuTheme.slots.pageIndicator.Tab(current, modifier.clearAndSetSemantics {})

/** What is around the place of a module, or of a stack. It says nothing to screen readers, unlike its [content]. */
@Composable
fun BreuModuleFrame(content: @Composable () -> Unit) = BreuTheme.slots.moduleFrame.Frame(content)

/** The background of a page, in the background color in every theme. It says nothing to screen readers. */
@Composable
fun BreuPageBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        BreuTheme.slots.pageBackground.Background(content)
    }
