package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.ButtonGesture
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Where the shortcut button is and what it does.
 *
 * @param picker chooses what a gesture does. It fills the screen, and gets the name of the gesture, what it does now and
 * what to call with the choice.
 */
@Composable
fun ButtonSettingsScreen(
    button: ShortcutButton,
    onSideChange: (ButtonSide) -> Unit,
    onActionChange: (ButtonGesture, QuickAction) -> Unit,
    saveFailures: Int,
    modifier: Modifier = Modifier,
    picker: @Composable (String, QuickAction, onChoose: (QuickAction) -> Unit) -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf<ButtonGesture?>(null) }
    // Kept here, so that a choice returns to the row that asked.
    val scroll = rememberScrollState()
    choosing?.let { gesture ->
        BackHandler { choosing = null }
        return picker(stringResource(gesture.label), button.actionOf(gesture)) {
            choosing = null
            onActionChange(gesture, it)
        }
    }
    ScreenFrame(saveFailures, modifier) {
        ScreenColumn(scroll) {
            Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
                Text(
                    text = stringResource(R.string.shortcut_button),
                    style = BreuTheme.typography.pageTitle,
                    modifier = Modifier.semantics { heading() }
                )
                Note(stringResource(R.string.shortcut_button_note))
            }
            Column(Modifier.selectableGroup()) {
                ButtonSide.entries.forEach { side ->
                    Option(
                        label = stringResource(side.label),
                        selected = side == button.side,
                        onSelect = { onSideChange(side) }
                    )
                }
            }
            if (button.side != ButtonSide.Off) {
                Column {
                    ButtonGesture.entries.forEach { ActionRow(it, button.actionOf(it)) { choosing = it } }
                }
            }
        }
    }
}

/** A gesture and what it does now, or why it does nothing. */
@Composable
private fun ActionRow(gesture: ButtonGesture, action: QuickAction, onClick: () -> Unit) = Column(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.choose_action),
                role = Role.Button,
                onClick = onClick
            )
            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
            .padding(vertical = BreuTheme.spacing.small),
    verticalArrangement = Arrangement.Center
) {
    Text(text = stringResource(gesture.label), style = BreuTheme.typography.body)
    Text(
        text = action.problem() ?: action.label(),
        style = BreuTheme.typography.body,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private val ButtonSide.label: Int
    get() = when (this) {
        ButtonSide.Off -> R.string.button_off
        ButtonSide.Right -> R.string.button_right
        ButtonSide.Left -> R.string.button_left
    }

private val ButtonGesture.label: Int
    get() = when (this) {
        ButtonGesture.Tap -> R.string.button_tap
        ButtonGesture.SwipeUp -> R.string.button_swipe_up
    }
