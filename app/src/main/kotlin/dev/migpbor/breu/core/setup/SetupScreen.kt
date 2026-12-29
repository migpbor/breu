package dev.migpbor.breu.core.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * The current step of a module's setup. Back and Cancel leave it without changing anything, unless the setup saves each
 * change at once.
 *
 * @param saveFailures how many times in a row the answer could not be saved.
 */
@Composable
fun SetupScreen(placed: PlacedModule, state: SetupState, saveFailures: Int, modifier: Modifier = Modifier) {
    val setup = placed.module.setup ?: return
    val session = remember(state, placed.instance) { state.session(placed.instance) }
    BackHandler(onBack = state::cancel)
    LaunchedEffect(state.current?.screens, state.current?.result) { state.deliverResult(setup, session) }
    // Stays the same when a step fills the screen and when it no longer does.
    val content = remember(setup, session) { movableContentOf<Modifier> { setup.Content(session, it) } }
    if (setup.fillsScreen(session)) return content(modifier.fillMaxSize())
    ScreenFrame(saveFailures, modifier) {
        Column(
            modifier = Modifier.padding(BreuTheme.spacing.large),
            verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(setup.name),
                    style = BreuTheme.typography.pageTitle,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                BreuTextButton(onClick = state::cancel) {
                    Text(stringResource(if (setup.savesAtOnce) R.string.done else R.string.cancel))
                }
            }
            Box(modifier = Modifier.weight(1f)) { content(Modifier.fillMaxWidth()) }
        }
    }
}
