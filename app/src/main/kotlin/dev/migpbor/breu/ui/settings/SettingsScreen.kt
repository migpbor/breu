package dev.migpbor.breu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Spacing

/** The settings of the whole launcher. Each module has its own in edit mode. */
@Composable
fun SettingsScreen(
    navigation: NavigationStyle,
    onNavigationChange: (NavigationStyle) -> Unit,
    saveFailed: Boolean,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    isHomeApp: Boolean,
    onSetAsHomeApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier =
                Modifier
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.large)
        ) {
            Text(
                text = stringResource(R.string.settings),
                style = BreuTheme.typography.pageTitle,
                modifier = Modifier.semantics { heading() }
            )
            if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
            Column {
                Text(
                    text = stringResource(R.string.navigation),
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.semantics { heading() }
                )
                Column(modifier = Modifier.selectableGroup()) {
                    NavigationStyle.entries.forEach { style ->
                        Option(
                            label = stringResource(style.label),
                            selected = style == navigation,
                            onSelect = { onNavigationChange(style) }
                        )
                    }
                }
                if (saveFailed) Note(stringResource(R.string.save_failed))
            }
            if (!isHomeApp) {
                Button(onClick = onSetAsHomeApp) { Text(text = stringResource(R.string.set_as_home_app)) }
            }
        }
    }
}

private val NavigationStyle.label: Int
    get() = when (this) {
        NavigationStyle.Pages -> R.string.navigation_pages
        NavigationStyle.Tabs -> R.string.navigation_tabs
    }
