package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuTextButton
import dev.migpbor.breu.ui.theme.BreuTheme

/** The settings of the whole launcher. Each module has its own in edit mode. */
@Composable
fun SettingsScreen(
    navigation: NavigationStyle,
    onNavigationChange: (NavigationStyle) -> Unit,
    theme: ThemeStyle,
    onThemeChange: (ThemeStyle) -> Unit,
    motion: Motion,
    motionRemoved: Boolean,
    onMotionChange: (Motion) -> Unit,
    index: IndexEdge,
    onIndexChange: (IndexEdge) -> Unit,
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
    onOpenButtonSettings: () -> Unit,
    isDefaultLayout: Boolean,
    onRestoreLayout: () -> Unit,
    canUndoRestore: Boolean,
    onUndoRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    var question by rememberSaveable { mutableStateOf<LayoutQuestion?>(null) }
    // Kept here, so that an answer returns to the buttons that asked.
    val scroll = rememberScrollState()
    ScreenFrame(saveFailures, modifier) {
        val asked = question
        if (asked != null) {
            BackHandler { question = null }
            ScreenColumn {
                LayoutQuestionForm(
                    question = asked,
                    losesOlder = canUndoRestore,
                    onConfirm = {
                        question = null
                        if (asked == LayoutQuestion.Restore) onRestoreLayout() else onUndoRestore()
                    },
                    onCancel = { question = null }
                )
            }
            return@ScreenFrame
        }
        ScreenColumn(scroll) {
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
            Section(R.string.motion, note = if (motionRemoved) R.string.motion_removed else null) {
                Motion.entries.forEach { choice ->
                    Option(
                        label = stringResource(choice.label),
                        selected = choice == motion,
                        onSelect = { onMotionChange(choice) },
                        note = if (choice == Motion.Subtle) stringResource(R.string.battery_note) else null
                    )
                }
            }
            Section(R.string.alphabet_index, note = R.string.alphabet_index_note) {
                IndexEdge.entries.forEach { edge ->
                    Option(
                        label = stringResource(edge.label),
                        selected = edge == index,
                        onSelect = { onIndexChange(edge) }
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
                BreuTextButton(onClick = onOpenSearch) { Text(text = stringResource(R.string.search_apps)) }
            }
            Column {
                Text(
                    text = stringResource(R.string.shortcut_button),
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.semantics { heading() }
                )
                Note(stringResource(R.string.shortcut_button_note))
                BreuTextButton(onClick = onOpenButtonSettings) { Text(text = stringResource(R.string.set_up_button)) }
            }
            Column {
                Text(
                    text = stringResource(R.string.layout),
                    style = BreuTheme.typography.sectionTitle,
                    modifier = Modifier.semantics { heading() }
                )
                BreuTextButton(onClick = { question = LayoutQuestion.Restore }, enabled = !isDefaultLayout) {
                    Text(text = stringResource(R.string.restore_layout))
                }
                if (canUndoRestore) {
                    BreuTextButton(onClick = { question = LayoutQuestion.Undo }) {
                        Text(text = stringResource(R.string.undo_restore))
                    }
                    Note(stringResource(R.string.undo_restore_note))
                }
            }
            if (!isHomeApp) {
                BreuButton(onClick = onSetAsHomeApp) { Text(text = stringResource(R.string.set_as_home_app)) }
            }
        }
    }
}

private enum class LayoutQuestion { Restore, Undo }

/** @param losesOlder whether a layout is already kept, which a new restore replaces. */
@Composable
private fun LayoutQuestionForm(
    question: LayoutQuestion,
    losesOlder: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val restoring = question == LayoutQuestion.Restore
    Text(
        text = stringResource(if (restoring) R.string.restore_layout_question else R.string.undo_restore_question),
        style = BreuTheme.typography.pageTitle,
        modifier = Modifier.semantics { heading() }
    )
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        Text(
            text = stringResource(if (restoring) R.string.restore_layout_effect else R.string.undo_restore_effect),
            style = BreuTheme.typography.body
        )
        if (restoring) {
            Note(stringResource(R.string.restore_layout_note))
            if (losesOlder) Note(stringResource(R.string.restore_layout_loses_older))
        }
    }
    Column {
        BreuButton(onClick = onConfirm) {
            Text(stringResource(if (restoring) R.string.restore else R.string.undo_restore))
        }
        BreuTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/** A title, the [options] to choose one from, and a [note] about them. */
@Composable
private fun Section(@StringRes title: Int, @StringRes note: Int? = null, options: @Composable ColumnScope.() -> Unit) =
    Column {
        Text(
            text = stringResource(title),
            style = BreuTheme.typography.sectionTitle,
            modifier = Modifier.semantics { heading() }
        )
        Column(modifier = Modifier.selectableGroup(), content = options)
        if (note != null) Note(stringResource(note))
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

private val Motion.label: Int
    get() = when (this) {
        Motion.Subtle -> R.string.motion_subtle
        Motion.None -> R.string.motion_none
    }

private val IndexEdge.label: Int
    get() = when (this) {
        IndexEdge.Right -> R.string.index_right
        IndexEdge.Left -> R.string.index_left
        IndexEdge.Off -> R.string.index_off
    }
