package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * One of several values. Material's radio button animates, so its mark is drawn here.
 *
 * @param note a quiet line below the label.
 */
@Composable
internal fun Option(label: String, selected: Boolean, onSelect: () -> Unit, note: String? = null) = MarkedRow(
    label = label,
    note = note,
    marked = selected,
    shape = CircleShape,
    modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
)

/** On or off. Material's switch and checkbox animate, so its mark is drawn here. */
@Composable
internal fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = MarkedRow(
    label = label,
    marked = checked,
    shape = RectangleShape,
    modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
)

/** A quiet line that explains what is next to it. */
@Composable
internal fun Note(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

/** A quiet line that goes away when the user taps it. */
@Composable
internal fun DismissibleNote(text: String, onDismiss: () -> Unit) = Box(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).minimumInteractiveComponentSize(),
    contentAlignment = Alignment.CenterStart
) {
    Note(text)
}

@Composable
private fun MarkedRow(label: String, marked: Boolean, shape: Shape, modifier: Modifier, note: String? = null) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(modifier)
                .minimumInteractiveComponentSize()
                .padding(vertical = BreuTheme.spacing.small),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(BreuTheme.spacing.medium).border(BreuTheme.spacing.line, ink, shape),
            contentAlignment = Alignment.Center
        ) {
            if (marked) Box(Modifier.size(BreuTheme.spacing.small).background(ink, shape))
        }
        Column {
            Text(text = label, style = BreuTheme.typography.body)
            if (note != null) Note(note)
        }
    }
}
