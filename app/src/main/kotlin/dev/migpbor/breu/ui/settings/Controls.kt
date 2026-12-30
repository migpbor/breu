package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.core.module.SettingNote
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuChoiceButton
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
 * @param enabled false for an answer that only changes somewhere else, which the [note] then says.
 */
@Composable
internal fun Toggle(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    enabled: Boolean = true
) = MarkedRow(
    label = label,
    note = note,
    marked = checked,
    kind = CheckboxKind.OnOff,
    onClick = { onChange(!checked) },
    modifier = modifier,
    enabled = enabled
)

/**
 * The options of a [setting], under a title of whoever calls it, with the notes that it has.
 *
 * @param noteOnPage what the module says about the choice on its page.
 * @param onOpenSize where a note about the size leads.
 */
@Composable
internal fun SettingOptions(
    setting: Setting.Choice,
    selected: String,
    noteOnPage: SettingNote? = null,
    onOpenSize: () -> Unit = {},
    onSelect: (String) -> Unit
) {
    setting.note?.let { Note(stringResource(it)) }
    noteOnPage?.let { if (it.isAboutSize) OpenNote(it.text, onOpenSize) else Note(it.text) }
    Column(modifier = Modifier.selectableGroup()) {
        setting.options.forEach { option ->
            Option(
                label = stringResource(option.label),
                selected = option.id == selected,
                onSelect = { onSelect(option.id) }
            )
        }
    }
    if (setting.batteryImpact) Note(stringResource(R.string.battery_note))
}

/** What one of the [ChoiceButtons] is for. */
internal class Choice(val label: String, val selected: Boolean, val onSelect: () -> Unit)

/** A few short choices beside each other. Large text has no room for that, so there each one has its own line. */
@Composable
internal fun ChoiceButtons(choices: List<Choice>, modifier: Modifier = Modifier) {
    val gap = Arrangement.spacedBy(BreuTheme.spacing.small)
    val group = modifier.fillMaxWidth().selectableGroup()
    val button = @Composable { choice: Choice, place: Modifier ->
        BreuChoiceButton(
            label = choice.label,
            chosen = choice.selected,
            modifier = place.choice(choice.selected, CheckboxKind.OneOfSeveral, choice.onSelect)
        )
    }
    if (LocalDensity.current.fontScale >= LARGE_TEXT) {
        Column(group, verticalArrangement = gap) { choices.forEach { button(it, Modifier.fillMaxWidth()) } }
    } else {
        Row(group, horizontalArrangement = gap) { choices.forEach { button(it, Modifier.weight(1f)) } }
    }
}

/** The name of the chosen option. */
@Composable
internal fun Setting.Choice.labelOf(id: String): String = stringResource(options.first { it.id == id }.label)

/** A tap chooses the row, and screen readers say which [kind] of choice it is and whether it is [chosen]. */
internal fun Modifier.choice(
    chosen: Boolean,
    kind: CheckboxKind,
    onClick: () -> Unit,
    enabled: Boolean = true
): Modifier = when (kind) {
    CheckboxKind.OneOfSeveral -> selectable(chosen, enabled, role = Role.RadioButton, onClick = onClick)
    CheckboxKind.OnOff -> toggleable(chosen, enabled, role = Role.Checkbox, onValueChange = { onClick() })
}

/**
 * Something to do or to open, in the size of the settings and at their left edge.
 *
 * @param strong whether it is the main thing to do on its screen.
 * @param fillsWidth false when something else is beside this one.
 * @param note a quiet line below the label.
 * @param description what screen readers say in place of the label.
 */
@Composable
internal fun Entry(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillsWidth: Boolean = true,
    enabled: Boolean = true,
    note: String? = null,
    description: String? = null,
    maxLines: Int = Int.MAX_VALUE,
    strong: Boolean = false
) = Column(
    modifier =
        (if (fillsWidth) modifier.fillMaxWidth() else modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .sizeIn(
                minWidth = LocalMinimumInteractiveComponentSize.current,
                minHeight = LocalMinimumInteractiveComponentSize.current
            ).padding(vertical = BreuTheme.spacing.small),
    verticalArrangement = Arrangement.Center
) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = label,
        style = if (strong) BreuTheme.typography.strongEntry else BreuTheme.typography.entry,
        color = if (enabled) colors.onBackground else colors.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    )
    if (note != null) Note(note)
}

/**
 * Something with a screen of its own, with what is chosen there now.
 *
 * @param value empty while it is not known yet, which keeps the place of the line, and null when there is none.
 */
@Composable
internal fun OpenEntry(label: String, value: String?, onClick: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier =
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = if (value == null) PlainEntryHeight else OpenEntryHeight)
            .padding(vertical = BreuTheme.spacing.small),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Text(text = label, style = BreuTheme.typography.entry)
        if (value != null) Note(value)
    }
    Icon(
        painter = painterResource(R.drawable.ic_open),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** As in docs/design/settings. */
internal val OpenEntryHeight = 68.dp

/** Of one without a line below its name, as in docs/design/settings/edit-page. */
private val PlainEntryHeight = 52.dp

/** A quiet line that explains what is next to it. */
@Composable
internal fun Note(text: String) = Text(
    text = text,
    style = BreuTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant
)

/** A quiet line that leads to where the user can change what it says. */
@Composable
private fun OpenNote(text: String, onClick: () -> Unit) = Row(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = LocalMinimumInteractiveComponentSize.current),
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.weight(1f)) { Note(text) }
    Icon(
        painter = painterResource(R.drawable.ic_open),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** A quiet line that goes away when the user taps it. */
@Composable
internal fun DismissibleNote(text: String, onDismiss: () -> Unit) = Box(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).minimumInteractiveComponentSize(),
    contentAlignment = Alignment.CenterStart
) {
    Note(text)
}

/** What is on or off has its mark at the end of the line, and one of several values before its name. */
@Composable
private fun MarkedRow(
    label: String,
    marked: Boolean,
    kind: CheckboxKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    enabled: Boolean = true
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .choice(marked, kind, onClick, enabled)
                .heightIn(min = MarkedRowHeight)
                .padding(vertical = BreuTheme.spacing.small),
        horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val mark = @Composable { BreuCheckbox(checked = marked, kind = kind) }
        if (kind == CheckboxKind.OneOfSeveral) mark()
        Column(Modifier.weight(1f)) {
            Text(text = label, style = BreuTheme.typography.entry)
            if (note != null) Note(note)
        }
        if (kind == CheckboxKind.OnOff) mark()
    }
}

/** As in docs/design/settings. */
private val MarkedRowHeight = 50.dp
