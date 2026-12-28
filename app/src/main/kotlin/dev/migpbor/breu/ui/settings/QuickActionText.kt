package dev.migpbor.breu.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.QuickAction

@Composable
internal fun QuickAction.label(): String = when (this) {
    QuickAction.Nothing -> stringResource(R.string.action_nothing)
    QuickAction.Search -> stringResource(R.string.search_apps)
    QuickAction.Settings -> stringResource(R.string.launcher_settings)
    is QuickAction.OpenApp -> name
}

/** Why the action does nothing, when the user expects it to. */
@Composable
internal fun QuickAction.problem(): String? =
    if (this is QuickAction.OpenApp && app == null) stringResource(R.string.action_app_missing, name) else null
