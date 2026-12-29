package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Every gesture and hold, whether or not the user already knows it. What depends on a choice says how it is now.
 *
 * @param index where the letters are.
 */
@Composable
fun HelpScreen(navigation: NavigationStyle, index: IndexEdge, onClose: () -> Unit, modifier: Modifier = Modifier) =
    ScreenFrame(saveFailures = 0, modifier) {
        BackHandler(onBack = onClose)
        ScreenColumn {
            ScreenHeader(stringResource(R.string.help), back = stringResource(R.string.settings), onClose)
            Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.medium)) {
                Gesture(
                    R.string.help_sideways,
                    when (navigation) {
                        NavigationStyle.Pages -> R.string.help_sideways_pages
                        NavigationStyle.Tabs -> R.string.help_sideways_tabs
                    }
                )
                Gesture(R.string.help_up, R.string.help_up_effect)
                Gesture(
                    R.string.help_letters,
                    when (index) {
                        IndexEdge.Right -> R.string.help_letters_right
                        IndexEdge.Left -> R.string.help_letters_left
                        IndexEdge.Off -> R.string.help_letters_off
                    }
                )
                Gesture(R.string.help_hold_page, R.string.help_hold_page_effect)
                Gesture(R.string.help_hold_app, R.string.help_hold_app_effect)
                Gesture(R.string.help_hold_folder, R.string.help_hold_folder_effect)
                Gesture(R.string.help_stack, R.string.help_stack_effect)
                Gesture(R.string.help_button, R.string.help_button_effect)
                Gesture(R.string.help_home, R.string.help_home_effect)
                Gesture(R.string.help_drag, R.string.help_drag_effect)
            }
        }
    }

/** Screen readers read both as one. */
@Composable
private fun Gesture(@StringRes name: Int, @StringRes effect: Int) =
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = stringResource(name), style = BreuTheme.typography.entry)
        Note(stringResource(effect))
    }
