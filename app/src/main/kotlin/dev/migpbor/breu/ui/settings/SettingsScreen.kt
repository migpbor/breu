package dev.migpbor.breu.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.ui.theme.BreuTheme

/** The settings of the whole launcher. Each module has its own in edit mode. */
@Composable
fun SettingsScreen(
    navigation: NavigationStyle,
    onNavigationChange: (NavigationStyle) -> Unit,
    theme: ThemeStyle,
    onThemeChange: (ThemeStyle) -> Unit,
    saveFailures: Int,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    isHomeApp: Boolean,
    onSetAsHomeApp: () -> Unit,
    suggestsApps: Boolean,
    onSuggestAppsChange: (Boolean) -> Unit,
    searchesWeb: Boolean,
    canSearchWeb: Boolean,
    onSearchWebChange: (Boolean) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    ScreenFrame(saveFailures, modifier) {
        ScreenColumn {
            Text(
                text = stringResource(R.string.settings),
                style = BreuTheme.typography.pageTitle,
                modifier = Modifier.semantics { heading() }
            )
            if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
            Section(R.string.navigation) {
                NavigationStyle.entries.forEach { style ->
                    Option(
                        label = stringResource(style.label),
                        selected = style == navigation,
                        onSelect = { onNavigationChange(style) }
                    )
                }
            }
            Section(R.string.theme) {
                ThemeStyle.entries.forEach { style ->
                    Option(
                        label = stringResource(style.label),
                        selected = style == theme,
                        onSelect = { onThemeChange(style) },
                        // Light pixels cost battery on an OLED screen.
                        note = if (style == ThemeStyle.Light) stringResource(R.string.battery_note) else null
                    )
                }
            }
            Column {
                Text(
                    text = stringResource(R.string.search),
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.semantics { heading() }
                )
                Toggle(stringResource(R.string.suggest_apps), checked = suggestsApps, onChange = onSuggestAppsChange)
                Note(stringResource(R.string.suggest_apps_note))
                Toggle(stringResource(R.string.search_web), checked = searchesWeb, onChange = onSearchWebChange)
                Note(stringResource(if (canSearchWeb) R.string.search_web_note else R.string.search_web_missing))
                TextButton(onClick = onOpenSearch) { Text(text = stringResource(R.string.search_apps)) }
            }
            if (!isHomeApp) {
                Button(onClick = onSetAsHomeApp) { Text(text = stringResource(R.string.set_as_home_app)) }
            }
        }
    }
}

/** A title and the [options] to choose one from. */
@Composable
private fun Section(@StringRes title: Int, options: @Composable ColumnScope.() -> Unit) = Column {
    Text(
        text = stringResource(title),
        style = BreuTheme.typography.sectionTitle,
        modifier = Modifier.semantics { heading() }
    )
    Column(modifier = Modifier.selectableGroup(), content = options)
}

private val NavigationStyle.label: Int
    get() = when (this) {
        NavigationStyle.Pages -> R.string.navigation_pages
        NavigationStyle.Tabs -> R.string.navigation_tabs
    }

private val ThemeStyle.label: Int
    get() = when (this) {
        ThemeStyle.Dark -> R.string.theme_dark
        ThemeStyle.Light -> R.string.theme_light
    }
