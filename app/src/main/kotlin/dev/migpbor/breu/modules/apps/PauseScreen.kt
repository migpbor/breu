package dev.migpbor.breu.modules.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.migpbor.breu.R
import dev.migpbor.breu.data.focus.PausedApp
import dev.migpbor.breu.ui.settings.Entry
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenTitle
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * What comes before an app that opens after a pause. Nothing here counts or moves: the button that opens the app changes
 * once, when [paused] is ready, and screen readers say that.
 */
@Composable
fun PauseScreen(paused: PausedApp, onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val seconds = paused.pause.seconds
    val name = paused.app.label
    val arrival = pluralStringResource(R.plurals.pause_of_app, seconds, seconds, name)
    val state = if (paused.isReady) {
        stringResource(R.string.pause_is_over)
    } else {
        pluralStringResource(R.plurals.pause_wait, seconds, seconds)
    }
    BackHandler(onBack = onClose)
    ScreenFrame(saveFailures = 0, modifier.semantics { paneTitle = arrival }) {
        ScreenColumn {
            ScreenTitle(name)
            // True before and after, so that only the button changes.
            Note(pluralStringResource(R.plurals.pause_before_opening, seconds, seconds))
            Column {
                Entry(
                    label = stringResource(R.string.go_back),
                    onClick = onClose,
                    modifier = Modifier.mattersNow(MattersNow.Focus),
                    strong = true
                )
                Entry(
                    label = stringResource(R.string.open_paused_app),
                    onClick = onOpen,
                    modifier = Modifier.semantics {
                        stateDescription = state
                        liveRegion = LiveRegionMode.Polite
                    },
                    enabled = paused.isReady
                )
            }
        }
    }
}
