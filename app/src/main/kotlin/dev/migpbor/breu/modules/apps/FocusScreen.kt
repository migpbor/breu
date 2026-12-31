package dev.migpbor.breu.modules.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.focus.FocusGroup
import dev.migpbor.breu.data.focus.FocusGroups
import dev.migpbor.breu.data.focus.PauseLength
import dev.migpbor.breu.ui.settings.Choice
import dev.migpbor.breu.ui.settings.ChoiceButtons
import dev.migpbor.breu.ui.settings.GroupTitle
import dev.migpbor.breu.ui.settings.Note
import dev.migpbor.breu.ui.settings.OpenEntry
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.settings.ScreenHeader
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * Which apps stay in focus mode, which ones open after a pause and how long it is.
 *
 * @param groups null until they are read.
 * @param onMark puts an app in a group, out of the other one, or in none.
 */
@Composable
fun FocusScreen(
    groups: DataResult<FocusGroups>?,
    picker: AppPicker,
    onMark: (App, FocusGroup?) -> Unit,
    onPauseChange: (PauseLength) -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var choosing by rememberSaveable { mutableStateOf<FocusGroup?>(null) }
    val group = choosing
    if (group != null && groups != null) {
        val leave = { choosing = null }
        BackHandler(onBack = leave)
        return GroupPicker(group, (groups as? DataResult.Ok)?.value, picker, onMark, saveFailures > 0, leave, modifier)
    }
    ScreenFrame(saveFailures, modifier) {
        // The list of apps is about to come back, and nothing must be marked before that.
        if (group != null) return@ScreenFrame
        BackHandler(onBack = onClose)
        ScreenColumn {
            ScreenHeader(stringResource(R.string.focus), back = stringResource(R.string.settings), onClose)
            if ((groups as? DataResult.Ok)?.value?.isDamaged == true) Note(stringResource(R.string.focus_unreadable))
            Column {
                FocusGroup.entries.forEachIndexed { index, one ->
                    OpenEntry(
                        label = stringResource(one.label),
                        value = groups.inWords(one),
                        onClick = { choosing = one },
                        modifier = if (index == 0) Modifier.mattersNow(MattersNow.Focus) else Modifier
                    )
                }
            }
            // Without the apps nothing can be opened.
            if (groups == null || groups is DataResult.Ok) {
                PauseChoice((groups as? DataResult.Ok)?.value?.pause, onPauseChange)
            }
        }
    }
}

/** @param chosen null until it is read. */
@Composable
private fun PauseChoice(chosen: PauseLength?, onChange: (PauseLength) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
        GroupTitle(stringResource(R.string.pause_length))
        ChoiceButtons(
            PauseLength.entries.map { length ->
                Choice(stringResource(R.string.seconds_short, length.seconds), length == chosen) { onChange(length) }
            }
        )
        Note(stringResource(R.string.pause_only_from_breu))
    }

/** Every app, with the ones of [group] checked. What an app is in the other one is below its name. */
@Composable
private fun GroupPicker(
    group: FocusGroup,
    groups: FocusGroups?,
    picker: AppPicker,
    onMark: (App, FocusGroup?) -> Unit,
    saveFailed: Boolean,
    onDone: () -> Unit,
    modifier: Modifier
) {
    val chosen = groups?.appsOf(group).orEmpty()
    val always = groups?.always.orEmpty()
    val inOther = FocusGroup.entries.filter { it != group }
        .flatMap { other -> groups?.appsOf(other).orEmpty().map { it to stringResource(other.ofOneApp) } }.toMap()
    val alwaysEssential = stringResource(R.string.always_essential)
    picker.Several(
        title = stringResource(group.label),
        chosen = chosen,
        onToggle = { app -> onMark(app, group.takeUnless { app in chosen }) },
        onDone = onDone,
        modifier = modifier,
        note = stringResource(
            when {
                saveFailed -> R.string.save_failed
                groups?.isDamaged == true -> R.string.focus_unreadable
                else -> group.note
            }
        ),
        fixed = always,
        lineOf = { app -> if (app in always) alwaysEssential else inOther[app] }
    )
}

private fun FocusGroups.appsOf(group: FocusGroup): List<App> = when (group) {
    FocusGroup.Essential -> essential
    FocusGroup.Paused -> paused
}

/** How many apps there are. Empty until they are read. */
@Composable
private fun DataResult<FocusGroups>?.inWords(group: FocusGroup): String = when (this) {
    null -> ""

    is DataResult.Ok -> {
        val count = value.appsOf(group).size
        if (count ==
            0
        ) {
            stringResource(R.string.no_focus_apps)
        } else {
            pluralStringResource(R.plurals.focus_apps_count, count, count)
        }
    }

    else -> stringResource(R.string.apps_unreadable)
}

private val FocusGroup.label: Int
    get() = when (this) {
        FocusGroup.Essential -> R.string.essential_apps
        FocusGroup.Paused -> R.string.paused_apps
    }

private val FocusGroup.note: Int
    get() = when (this) {
        FocusGroup.Essential -> R.string.essential_apps_note
        FocusGroup.Paused -> R.string.paused_apps_note
    }

private val FocusGroup.ofOneApp: Int
    get() = when (this) {
        FocusGroup.Essential -> R.string.app_is_essential
        FocusGroup.Paused -> R.string.app_is_paused
    }
