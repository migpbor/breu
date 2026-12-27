package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Everything that a gesture can do, to choose one: nothing, a screen of Breu, or any app.
 *
 * @param title the gesture.
 * @param apps null until the list is read.
 */
@Composable
internal fun ActionPicker(
    title: String,
    chosen: QuickAction,
    apps: DataResult<List<App>>?,
    onChoose: (QuickAction) -> Unit
) = LazyColumn(modifier = Modifier.selectableGroup(), contentPadding = PaddingValues(BreuTheme.spacing.large)) {
    item {
        Column(Modifier.padding(bottom = BreuTheme.spacing.small)) {
            Text(
                text = title,
                style = BreuTheme.typography.pageTitle,
                modifier = Modifier.semantics { heading() }
            )
            chosen.problem()?.let { Note(it) }
        }
    }
    items(listOf(QuickAction.Nothing, QuickAction.Search, QuickAction.Settings)) { action ->
        Option(label = action.label(), selected = action == chosen, onSelect = { onChoose(action) })
    }
    item {
        Text(
            text = stringResource(R.string.action_open_app),
            style = BreuTheme.typography.sectionTitle,
            modifier = Modifier.padding(top = BreuTheme.spacing.large).semantics { heading() }
        )
    }
    when (apps) {
        null -> Unit

        DataResult.Missing -> item { Note(stringResource(R.string.no_apps)) }

        DataResult.Invalid -> item { Note(stringResource(R.string.apps_unreadable)) }

        is DataResult.Ok -> items(apps.value, key = { "${it.packageName}/${it.activityName}" }) { app ->
            Option(
                label = app.label,
                selected = (chosen as? QuickAction.OpenApp)?.app == app,
                onSelect = { onChoose(QuickAction.OpenApp(app)) }
            )
        }
    }
}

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
