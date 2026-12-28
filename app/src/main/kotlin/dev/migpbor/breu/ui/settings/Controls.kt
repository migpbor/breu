package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind

/**
 * One of several values.
 *
 * @param note a quiet line below the label.
 */
@Composable
internal fun Option(label: String, selected: Boolean, onSelect: () -> Unit, note: String? = null) = MarkedRow(
    label = label,
    note = note,
    marked = selected,
    kind = CheckboxKind.OneOfSeveral,
    onClick = onSelect
)

/**
 * On or off.
 *
 * @param note a quiet line below the label.
 */
@Composable
internal fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit, note: String? = null) = MarkedRow(
    label = label,
    note = note,
    marked = checked,
    kind = CheckboxKind.OnOff,
    onClick = { onChange(!checked) }
)

/** A tap chooses the row, and screen readers say which [kind] of choice it is and whether it is [chosen]. */
internal fun Modifier.choice(chosen: Boolean, kind: CheckboxKind, onClick: () -> Unit): Modifier = when (kind) {
    CheckboxKind.OneOfSeveral -> selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
    CheckboxKind.OnOff -> toggleable(value = chosen, role = Role.Checkbox, onValueChange = { onClick() })
}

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
private fun MarkedRow(label: String, marked: Boolean, kind: CheckboxKind, onClick: () -> Unit, note: String? = null) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .choice(marked, kind, onClick)
                .minimumInteractiveComponentSize()
                .padding(vertical = BreuTheme.spacing.small),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BreuCheckbox(checked = marked, kind = kind)
        Column {
            Text(text = label, style = BreuTheme.typography.body)
            if (note != null) Note(note)
        }
    }
}
