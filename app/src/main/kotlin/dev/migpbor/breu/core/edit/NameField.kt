package dev.migpbor.breu.core.edit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.migpbor.breu.ui.theme.BreuDivider
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.launch

/**
 * The name of something the user made. Each change is given at once, so leaving in any way keeps it.
 *
 * @param name the saved one, which only matters when the field first shows.
 * @param automaticName what is used while the field is empty.
 * @param startsFocused opens the keyboard as soon as it shows.
 * @param onRename receives the text as typed, which can be blank.
 * @param state what is in the field, for a caller that reads it at the end.
 */
@Composable
internal fun NameField(
    name: String,
    automaticName: String,
    description: String,
    startsFocused: Boolean,
    onRename: (String) -> Unit,
    onDone: () -> Unit,
    state: TextFieldState = rememberTextFieldState(name)
) {
    GivesWhatIsTyped(state, onRename)
    val focus = remember { FocusRequester() }
    if (startsFocused) LaunchedEffect(focus) { focus.requestFocus() }
    val colors = MaterialTheme.colorScheme
    Column {
        BasicTextField(
            state = state,
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = description },
            textStyle = BreuTheme.typography.body.copy(color = colors.onBackground),
            cursorBrush = SolidColor(colors.onBackground),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions =
                KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            onKeyboardAction = { onDone() },
            decorator = { field ->
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
                            .padding(vertical = BreuTheme.spacing.small),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = automaticName,
                            style = BreuTheme.typography.body,
                            color = colors.onSurfaceVariant
                        )
                    }
                    field()
                }
            }
        )
        BreuDivider()
    }
}

/** Gives the text of [state] after each change, also the last one before the field goes away. */
@Composable
internal fun GivesWhatIsTyped(state: TextFieldState, onType: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val currentOnType by rememberUpdatedState(onType)
    DisposableEffect(state) {
        var given = state.text.toString()
        val give = {
            val typed = state.text.toString()
            if (typed != given) {
                given = typed
                currentOnType(typed)
            }
        }
        val typing = scope.launch { snapshotFlow { state.text.toString() }.collect { give() } }
        onDispose {
            typing.cancel()
            // The last letters, when the screen closes before the flow sees them.
            give()
        }
    }
}
