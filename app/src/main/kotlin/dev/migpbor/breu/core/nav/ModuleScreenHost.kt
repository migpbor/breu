package dev.migpbor.breu.core.nav

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ModuleScreen
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenHeader

/**
 * The [ModuleScreen] that [placed] opened over the page, in the frame of every other screen.
 *
 * @param about what it was opened for.
 * @param saveFailures how many changes in a row could not be saved.
 * @param onClose goes back to the page.
 */
@Composable
fun ModuleScreenHost(
    placed: PlacedModule,
    about: String,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val screen = placed.module.screen ?: return
    BackHandler(onBack = onClose)
    ScreenFrame(saveFailures, modifier) {
        val title = screen.title(about)
        val content = @Composable { screen.Content(about, placed.instance.settings, onClose, Modifier.fillMaxWidth()) }
        if (title == null) {
            content()
        } else {
            ScreenColumn {
                ScreenHeader(title, back = stringResource(R.string.back), onBack = onClose)
                content()
            }
        }
    }
}
