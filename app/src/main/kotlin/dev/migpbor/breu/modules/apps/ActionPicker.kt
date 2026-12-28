package dev.migpbor.breu.modules.apps

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.ui.settings.label
import dev.migpbor.breu.ui.settings.problem

/**
 * Everything that a gesture can do, to choose one: nothing, a screen of Breu, or any app.
 *
 * @param title the gesture.
 */
@Composable
fun ActionPicker(
    picker: AppPicker,
    title: String,
    chosen: QuickAction,
    onChoose: (QuickAction) -> Unit,
    modifier: Modifier = Modifier
) = picker.One(
    title = title,
    chosen = (chosen as? QuickAction.OpenApp)?.app,
    others = listOf(QuickAction.Nothing, QuickAction.Search, QuickAction.Settings).map { action ->
        OtherChoice(action.label(), chosen = action == chosen, onChoose = { onChoose(action) })
    },
    onChoose = { onChoose(QuickAction.OpenApp(it)) },
    modifier = modifier,
    note = chosen.problem()
)
