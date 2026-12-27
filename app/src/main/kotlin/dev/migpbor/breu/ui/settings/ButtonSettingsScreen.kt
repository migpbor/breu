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
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.ButtonGesture
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/**
 * Where the shortcut button is and what it does.
 *
 * @param apps the ones to choose from, or null until they are read.
 */
@Composable
fun ButtonSettingsScreen(
    button: ShortcutButton,
    apps: DataResult<List<App>>?,
    onSideChange: (ButtonSide) -> Unit,
    onActionChange: (ButtonGesture, QuickAction) -> Unit,
    saveFailures: Int,
    modifier: Modifier = Modifier
) {
    var choosing by rememberSaveable { mutableStateOf<ButtonGesture?>(null) }
    // Kept here, so that a choice returns to the row that asked.
    val scroll = rememberScrollState()
    ScreenFrame(saveFailures, modifier) {
        val gesture = choosing
        if (gesture != null) {
            BackHandler { choosing = null }
            ActionPicker(stringResource(gesture.label), button.actionOf(gesture), apps) {
                choosing = null
                onActionChange(gesture, it)
            }
            return@ScreenFrame
        }
        ScreenColumn(scroll) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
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
            .padding(vertical = Spacing.small),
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
