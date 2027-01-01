package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.edit.NameField
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.themes.SavedTheme
import dev.migpbor.breu.ui.theme.BreuButton
import dev.migpbor.breu.ui.theme.BreuCheckbox
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.BreuThemePreview
import dev.migpbor.breu.ui.theme.BuiltInThemes
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Persiana
import dev.migpbor.breu.ui.theme.Reticula
import dev.migpbor.breu.ui.theme.SlatModuleFrame
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.isBuiltIn
import dev.migpbor.breu.ui.theme.redrawsCovers
import java.text.Collator

/** What takes the place of the list of themes. */
private enum class ThemeStep { Copy, Rename, Delete }

/**
 * The theme and its dark or paper version. A tap changes the whole launcher at once. Any theme can be copied, and the
 * ones of the user can be renamed and deleted.
 *
 * @param themeId as it is saved. One that this version does not know is shown as the default theme, which is what the
 * launcher then draws.
 * @param customThemes the ones of the user, also those that cannot be drawn.
 * @param onCopy gets the theme and the name of the copy, which is never empty.
 * @param onRename gets each name while it is typed, except an empty one.
 * @param coversInDots is only shown for a theme that draws covers in dots.
 */
@Composable
fun ThemeScreen(
    themeId: String,
    onThemeChange: (themeId: String) -> Unit,
    customThemes: List<SavedTheme<Theme>>,
    onCopy: (theme: Theme, name: String) -> Unit,
    onRename: (themeId: String, name: String) -> Unit,
    onDelete: (themeId: String) -> Unit,
    coversInDots: Boolean,
    onCoversInDotsChange: (Boolean) -> Unit,
    style: ThemeStyle,
    onStyleChange: (ThemeStyle) -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val valid = customThemes.valid()
    val damaged = customThemes.filter { it.theme !is DataResult.Ok }
    // Kept here, so that leaving a step returns to the same place of the list.
    val scroll = rememberScrollState()
    var step by rememberSaveable { mutableStateOf<ThemeStep?>(null) }
    var aboutId by rememberSaveable { mutableStateOf("") }
    val toTheList = { step = null }
    ScreenFrame(saveFailures, modifier) { size ->
        val about = (BuiltInThemes + valid).find { it.id == aboutId }
        val asked = step.takeIf { about != null || damaged.any { it.id == aboutId } }
        if (asked != null) {
            BackHandler(onBack = toTheList)
            ScreenColumn {
                when {
                    asked == ThemeStep.Delete -> DeleteThemeQuestion(
                        theme = about,
                        inUse = aboutId == themeId,
                        onDelete = {
                            toTheList()
                            onDelete(aboutId)
                        },
                        onCancel = toTheList
                    )

                    about == null -> Unit

                    asked == ThemeStep.Copy -> CopyForm(
                        suggested = copyName(about.label(), taken = valid.map { it.label() }),
                        onCopy = { name ->
                            toTheList()
                            onCopy(about, name)
                        },
                        onBack = toTheList
                    )

                    else -> RenameForm(about, onRename = { onRename(about.id, it) }, onDone = toTheList)
                }
            }
            return@ScreenFrame
        }
        BackHandler(onBack = onClose)
        val open = { next: ThemeStep, id: String ->
            aboutId = id
            step = next
        }
        ScreenColumn(scroll) {
            ScreenHeader(stringResource(R.string.theme), back = stringResource(R.string.appearance), onClose)
            ThemeChoices(
                themeId = themeId,
                onThemeChange = onThemeChange,
                style = style,
                onStyleChange = onStyleChange,
                coversInDots = coversInDots,
                textBeside = hasRoomBesidePreview(size.width),
                customThemes = valid
            ) { theme, isChosen ->
                if (isChosen && theme.redrawsCovers) {
                    Toggle(stringResource(R.string.covers_in_dots), coversInDots, onCoversInDotsChange)
                }
                ThemeActions(theme, onOpen = { open(it, theme.id) })
            }
            if (damaged.isNotEmpty()) {
                Column {
                    damaged.forEach { DamagedTheme(onDelete = { open(ThemeStep.Delete, it.id) }) }
                }
            }
        }
    }
}

/**
 * Dark or paper, and the themes with a small page of each.
 *
 * @param textBeside whether the names go beside the previews, or else above them.
 * @param customThemes the ones of the user that can be drawn, below the ones of Breu.
 * @param below what can be done with a theme, and what the chosen one has to set.
 */
@Composable
internal fun ThemeChoices(
    themeId: String,
    onThemeChange: (themeId: String) -> Unit,
    style: ThemeStyle,
    onStyleChange: (ThemeStyle) -> Unit,
    coversInDots: Boolean,
    textBeside: Boolean,
    customThemes: List<Theme> = emptyList(),
    below: @Composable (theme: Theme, isChosen: Boolean) -> Unit = { _, _ -> }
) {
    val themes = BuiltInThemes + customThemes
    val shown = themes.find { it.id == themeId } ?: DefaultTheme
    Column(Modifier.selectableGroup()) {
        ThemeStyle.entries.forEach {
            Option(
                label = stringResource(it.label),
                selected = it == style,
                onSelect = { onStyleChange(it) },
                // Light pixels cost battery on an OLED screen.
                note = if (it == ThemeStyle.Light) stringResource(R.string.battery_note) else null
            )
        }
    }
    Column(Modifier.selectableGroup()) {
        themes.forEachIndexed { index, theme ->
            if (index == BuiltInThemes.size) {
                GroupTitle(
                    stringResource(R.string.custom_themes),
                    Modifier.padding(top = BreuTheme.spacing.large)
                )
            }
            PreviewChoice(
                label = theme.label(),
                chosen = theme.id == shown.id,
                textBeside = textBeside,
                onChoose = { onThemeChange(theme.id) },
                // Its open slat has the light pixels of the other version.
                note = if (theme.slots.moduleFrame ==
                    SlatModuleFrame.id
                ) {
                    stringResource(R.string.battery_note)
                } else {
                    null
                },
                labelMaxLines = MOST_NAME_LINES
            ) {
                BreuThemePreview(theme, darkTheme = style == ThemeStyle.Dark, coversInDots = coversInDots)
            }
            below(theme, theme.id == shown.id)
        }
    }
}

/** What can be done with [theme] besides choosing it. The ones of Breu never change. */
@Composable
private fun ThemeActions(theme: Theme, onOpen: (ThemeStep) -> Unit) {
    val name = theme.label()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(BreuTheme.spacing.large)) {
        QuietAction(R.string.copy, stringResource(R.string.copy_theme, name)) { onOpen(ThemeStep.Copy) }
        if (!theme.isBuiltIn) {
            QuietAction(R.string.rename, stringResource(R.string.rename_theme, name)) { onOpen(ThemeStep.Rename) }
            QuietAction(R.string.delete, stringResource(R.string.delete_theme_named, name)) {
                onOpen(ThemeStep.Delete)
            }
        }
    }
}

/** @param description what screen readers say, because many themes have the same action. */
@Composable
private fun QuietAction(@StringRes label: Int, description: String, onClick: () -> Unit) = Box(
    modifier =
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .sizeIn(
                minWidth = LocalMinimumInteractiveComponentSize.current,
                minHeight = LocalMinimumInteractiveComponentSize.current
            ),
    contentAlignment = Alignment.CenterStart
) {
    Text(
        text = stringResource(label),
        style = BreuTheme.typography.filter,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { contentDescription = description }
    )
}

/** A theme of the user that cannot be drawn. Nothing of it can be shown, so it can only be deleted. */
@Composable
private fun DamagedTheme(onDelete: () -> Unit) = Column(Modifier.padding(vertical = BreuTheme.spacing.small)) {
    Text(stringResource(R.string.damaged_theme), style = BreuTheme.typography.body)
    Note(stringResource(R.string.damaged_theme_note))
    QuietAction(R.string.delete, stringResource(R.string.delete_damaged_theme), onDelete)
}

/** The name of a copy, with the keyboard ready. Nothing is made before the user is done. */
@Composable
private fun CopyForm(suggested: String, onCopy: (String) -> Unit, onBack: () -> Unit) {
    val typed = rememberTextFieldState(suggested)
    val done = {
        val name = typed.text.trim().toString()
        if (name.isEmpty()) onBack() else onCopy(name)
    }
    ScreenHeader(stringResource(R.string.new_theme), back = stringResource(R.string.theme), onBack, onDone = done)
    NameField(
        name = suggested,
        automaticName = stringResource(R.string.theme_name),
        description = stringResource(R.string.theme_name),
        startsFocused = true,
        onRename = {},
        onDone = done,
        state = typed
    )
}

/** Each change is saved at once, so leaving in any way keeps it. An empty name changes nothing. */
@Composable
private fun RenameForm(theme: Theme, onRename: (String) -> Unit, onDone: () -> Unit) {
    val before = rememberSaveable { theme.name.orEmpty() }
    ScreenHeader(stringResource(R.string.theme_name), back = stringResource(R.string.theme), onDone, onDone = onDone)
    NameField(
        name = before,
        automaticName = before,
        description = stringResource(R.string.theme_name),
        startsFocused = true,
        onRename = { typed -> typed.trim().let { if (it.isNotEmpty()) onRename(it) } },
        onDone = onDone
    )
}

/** @param theme null for one that is damaged. */
@Composable
private fun DeleteThemeQuestion(theme: Theme?, inUse: Boolean, onDelete: () -> Unit, onCancel: () -> Unit) {
    ScreenTitle(
        if (theme == null) {
            stringResource(R.string.delete_damaged_theme_question)
        } else {
            stringResource(R.string.delete_question, theme.label())
        },
        maxLines = MOST_NAME_LINES
    )
    Column {
        Text(
            stringResource(if (inUse) R.string.delete_theme_in_use_note else R.string.delete_theme_note),
            style = BreuTheme.typography.body
        )
        if (theme == null) Note(stringResource(R.string.delete_damaged_theme_note))
    }
    Column {
        BreuButton(onClick = onDelete) { Text(stringResource(R.string.delete_theme)) }
        Entry(stringResource(R.string.cancel), onCancel)
    }
}

/** The first name for a copy that no other theme has. */
@Composable
private fun copyName(original: String, taken: List<String>): String {
    val name = stringResource(R.string.copy_of, original)
    return (sequenceOf(name) + generateSequence(2) { it + 1 }.map { "$name $it" }).first { it !in taken }
}

/** The ones that can be drawn, by name. */
private fun List<SavedTheme<Theme>>.valid(): List<Theme> = mapNotNull { (it.theme as? DataResult.Ok)?.value }
    .sortedWith(compareBy<Theme, String>(Collator.getInstance()) { it.name.orEmpty() }.thenBy { it.id })

/**
 * One of several values, with a small page that shows it.
 *
 * @param textBeside whether the name goes beside the [preview], or else above it.
 */
@Composable
internal fun PreviewChoice(
    label: String,
    chosen: Boolean,
    textBeside: Boolean,
    onChoose: () -> Unit,
    note: String? = null,
    labelMaxLines: Int = Int.MAX_VALUE,
    preview: @Composable () -> Unit
) {
    val space = BreuTheme.spacing
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .choice(chosen, CheckboxKind.OneOfSeveral, onChoose)
                .padding(vertical = space.small),
        verticalArrangement = Arrangement.spacedBy(space.small)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BreuCheckbox(checked = chosen, kind = CheckboxKind.OneOfSeveral)
            if (textBeside) preview()
            Column {
                Text(
                    text = label,
                    style = BreuTheme.typography.body,
                    maxLines = labelMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (note != null) Note(note)
            }
        }
        if (!textBeside) preview()
    }
}

/** Whether a screen of this [width] has room for a preview and its text side by side. */
@Composable
internal fun hasRoomBesidePreview(width: Dp): Boolean = width / BreuTheme.fontScale >= RoomForTextBeside

/** A built-in theme takes its name from the app, and one of the user has its own. */
@Composable
internal fun Theme.label(): String = when (id) {
    Reticula.id -> stringResource(R.string.theme_reticula)
    Persiana.id -> stringResource(R.string.theme_persiana)
    else -> name ?: stringResource(R.string.theme_fresta)
}

internal val ThemeStyle.label: Int
    get() = when (this) {
        ThemeStyle.Dark -> R.string.theme_dark
        ThemeStyle.Light -> R.string.theme_light
    }

/** Of the name of a theme, which can be as long as the user wants. */
private const val MOST_NAME_LINES = 4

/** The width of a screen that has room for a preview and its text side by side, with text of the usual size. */
private val RoomForTextBeside = 340.dp
