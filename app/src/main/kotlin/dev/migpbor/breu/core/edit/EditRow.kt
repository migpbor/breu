package dev.migpbor.breu.core.edit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.ui.settings.LARGE_TEXT
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * One item of a list the user puts in order, with buttons to move and remove it. With large text the buttons go below
 * the name, which would have no room beside them.
 *
 * @param note a quiet line below the name.
 * @param steps where the item can go from here: -1 for up, 1 for down. Screen readers also offer them as actions on
 * the name.
 * @param removeLabel what the remove button does; null when the item has to stay, which hides the button.
 * @param keepsRemovePlace leaves the place of a hidden remove button empty, below rows that have one.
 * @param onClick null when the item has nothing to open.
 * @param nameModifier for the part with the name, such as what drags the item.
 */
@Composable
internal fun EditRow(
    name: String,
    note: String?,
    steps: List<Int>,
    onMove: (Int) -> Unit,
    removeLabel: String?,
    onRemove: () -> Unit,
    clickLabel: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    role: Role? = null,
    nameMaxLines: Int = Int.MAX_VALUE,
    nameModifier: Modifier = Modifier,
    keepsRemovePlace: Boolean = false
) {
    val moves = moveActions(steps, onMove)
    val buttons = @Composable { MoveAndRemoveButtons(name, steps, onMove, removeLabel, onRemove, keepsRemovePlace) }
    val buttonsBelow = LocalDensity.current.fontScale >= LARGE_TEXT
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .then(
                            if (onClick == null) {
                                Modifier
                            } else {
                                Modifier.clickable(onClickLabel = clickLabel, role = role, onClick = onClick)
                            }
                        ).then(nameModifier)
                        .semantics(mergeDescendants = true) { customActions = moves }
                        .heightIn(min = if (note == null) LocalMinimumInteractiveComponentSize.current else NotedHeight)
                        .padding(vertical = BreuTheme.spacing.small),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = name,
                    style = BreuTheme.typography.entry,
                    maxLines = nameMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (note != null) Note(note)
            }
            if (!buttonsBelow) buttons()
        }
        if (buttonsBelow) Row(modifier = Modifier.align(Alignment.End)) { buttons() }
    }
}

/** What screen readers offer on an item that can go up (-1) or down (1). */
@Composable
internal fun moveActions(steps: List<Int>, onMove: (Int) -> Unit): List<CustomAccessibilityAction> = steps.map { step ->
    CustomAccessibilityAction(stringResource(if (step < 0) R.string.move_up else R.string.move_down)) {
        onMove(step)
        true
    }
}

/** The buttons of an [EditRow], with the same parameters, for a row that it cannot draw. They need a row around them. */
@Composable
internal fun MoveAndRemoveButtons(
    name: String,
    steps: List<Int>,
    onMove: (Int) -> Unit,
    removeLabel: String?,
    onRemove: () -> Unit,
    keepsRemovePlace: Boolean = false
) {
    MoveButton(R.drawable.ic_move_up, stringResource(R.string.move_item_up, name), -1 in steps) { onMove(-1) }
    MoveButton(R.drawable.ic_move_down, stringResource(R.string.move_item_down, name), 1 in steps) { onMove(1) }
    if (removeLabel != null) {
        // Keeps a tap that is meant for the arrow away from it.
        Spacer(Modifier.width(BreuTheme.spacing.small))
        IconButton(onClick = onRemove, modifier = Modifier.width(ButtonWidth)) {
            Icon(painterResource(R.drawable.ic_remove), removeLabel)
        }
    } else if (keepsRemovePlace) {
        Spacer(Modifier.width(BreuTheme.spacing.small + ButtonWidth))
    }
}

/** Stays in its place, disabled, when the item cannot go further. */
@Composable
private fun MoveButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) = IconButton(
    onClick = onClick,
    modifier = Modifier.width(ButtonWidth),
    enabled = enabled,
    colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
) { Icon(painterResource(icon), description) }

/** Leaves the name its room beside three buttons, as in docs/design/settings/edit-page. */
private val ButtonWidth = 44.dp

/** Of an item with a line below its name, as in docs/design/settings. */
private val NotedHeight = 64.dp
