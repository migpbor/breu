package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.core.nav.SettingsPage
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.folders.Folders
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.mattersNow
import dev.migpbor.breu.ui.theme.themeWithId

/**
 * The settings of the whole launcher, as a list of subjects with what is chosen in each. Which modules are on a page is
 * in edit mode, and what one module shows is in its own settings.
 *
 * @param button null until it is read, as [folders].
 * @param onOpen opens the screen of a subject.
 * @param onOpenFolders starts the choice of the reading folders, which is the whole subject for now.
 * @param theme the one on screen, which can be a custom one.
 * @param onOpenTasks starts the setup of the tasks, whose entry is there only while a page has them.
 */
@Composable
fun SettingsScreen(
    layout: Layout,
    registry: ModuleRegistry,
    button: ShortcutButton?,
    folders: DataResult<Folders>?,
    saveFailures: Int,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    isHomeApp: Boolean,
    onSetAsHomeApp: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTasks: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    theme: Theme = themeWithId(layout.themeId)
) = ScreenFrame(saveFailures, modifier) {
    BackHandler(onBack = onClose)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.settings), back = stringResource(R.string.back), onClose)
        if (layoutWasReset) DismissibleNote(stringResource(R.string.layout_reset), onDismissReset)
        if (!isHomeApp) {
            BreuButton(onClick = onSetAsHomeApp) { Text(text = stringResource(R.string.set_as_home_app)) }
        }
        Column {
            OpenEntry(
                label = stringResource(R.string.pages),
                value = layout.pagesInWords(),
                onClick = { onOpen(SettingsPage.Pages) },
                modifier = Modifier.mattersNow(MattersNow.Focus)
            )
            OpenEntry(
                label = stringResource(R.string.appearance),
                value = layout.appearanceInWords(registry, theme),
                onClick = { onOpen(SettingsPage.Appearance) }
            )
            OpenEntry(
                label = stringResource(R.string.apps),
                value = stringResource(R.string.apps_subjects),
                onClick = { onOpen(SettingsPage.Apps) }
            )
            OpenEntry(
                label = stringResource(R.string.focus),
                value = stringResource(R.string.focus_subjects),
                onClick = { onOpen(SettingsPage.Focus) }
            )
            OpenEntry(
                label = stringResource(R.string.shortcut_button),
                value = button.inWords(),
                onClick = { onOpen(SettingsPage.Button) }
            )
            OpenEntry(
                label = stringResource(R.string.page_reading),
                value = folders.inWords(),
                onClick = onOpenFolders
            )
            if (layout.pageWith(ModuleIds.TASKS) != null) {
                registry.find(ModuleIds.TASKS)?.setup?.let {
                    OpenEntry(label = stringResource(R.string.tasks), value = it.status(), onClick = onOpenTasks)
                }
            }
            OpenEntry(
                label = stringResource(R.string.restore),
                value = stringResource(R.string.restore_subject),
                onClick = { onOpen(SettingsPage.Restore) }
            )
            OpenEntry(
                label = stringResource(R.string.help),
                value = stringResource(R.string.help_subject),
                onClick = { onOpen(SettingsPage.Help) }
            )
        }
    }
}

@Composable
private fun Layout.pagesInWords(): String {
    val start = pages.getOrNull(startIndex)?.label(startIndex).orEmpty()
    return pluralStringResource(R.plurals.pages_and_start, pages.size, pages.size, start)
}

@Composable
private fun Layout.appearanceInWords(registry: ModuleRegistry, shown: Theme): String {
    val theme = themeInWords(shown)
    val colors = colors(registry)
    return when {
        colors.isEmpty() -> theme
        colors.any { it.color.isOn } -> stringResource(R.string.theme_with_color, theme)
        else -> stringResource(R.string.theme_without_color, theme)
    }
}

/** The theme on screen, which is [shown], and whether it is the dark or the paper version. */
@Composable
internal fun Layout.themeInWords(shown: Theme): String = stringResource(
    if (theme == ThemeStyle.Dark) R.string.theme_in_dark else R.string.theme_in_paper,
    shown.label()
)

@Composable
private fun ShortcutButton?.inWords(): String = when {
    this == null -> ""
    side == ButtonSide.Off -> stringResource(R.string.button_off)
    else -> stringResource(R.string.button_in_words, tap.label(), swipeUp.label())
}

@Composable
private fun DataResult<Folders>?.inWords(): String = when (this) {
    null -> ""
    is DataResult.Ok -> pluralStringResource(R.plurals.books_folders_chosen, value.books.size, value.books.size)
    else -> stringResource(R.string.no_folders_chosen)
}
