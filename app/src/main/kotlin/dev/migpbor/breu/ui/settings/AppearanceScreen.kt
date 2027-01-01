package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.PlacedColor
import dev.migpbor.breu.core.module.coloring
import dev.migpbor.breu.core.module.colors
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.theme.BreuTextSizePreview
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.TextSize
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.mattersNow
import dev.migpbor.breu.ui.theme.themeWithId

/**
 * How Breu looks: the theme, the text size, the motion and what shows its colors. Each checkbox is the setting of one module, so both
 * places change the same saved answer.
 *
 * @param motionRemoved whether animations are off in Android, which comes before the choice.
 * @param theme the one on screen, which can be a custom one.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 */
@Composable
fun AppearanceScreen(
    layout: Layout,
    registry: ModuleRegistry,
    motion: Motion,
    motionRemoved: Boolean,
    onMotionChange: (Motion) -> Unit,
    onOpenThemes: () -> Unit,
    onOpenPosition: () -> Unit,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    saveFailures: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    theme: Theme = themeWithId(layout.themeId)
) {
    var choosingMotion by rememberSaveable { mutableStateOf(false) }
    var choosingTextSize by rememberSaveable { mutableStateOf(false) }
    // The modules that had color before the last "Make everything gray".
    var madeGray by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val scroll = rememberScrollState()
    ScreenFrame(saveFailures, modifier) {
        if (choosingMotion) {
            return@ScreenFrame ChoiceColumn(
                title = stringResource(R.string.motion),
                back = stringResource(R.string.appearance),
                onBack = { choosingMotion = false }
            ) {
                MotionOptions(motion, motionRemoved, onMotionChange)
            }
        }
        if (choosingTextSize) {
            return@ScreenFrame ChoiceColumn(
                title = stringResource(R.string.text_size),
                back = stringResource(R.string.appearance),
                onBack = { choosingTextSize = false }
            ) {
                BreuTextSizePreview(layout.textSize, layout.samplePositions(registry), layout.spaces)
                TextSizeOptions(layout.textSize) { size -> onChange({ it.copy(textSize = size) }, {}) }
            }
        }
        BackHandler(onBack = onClose)
        ScreenColumn(scroll) {
            ScreenHeader(stringResource(R.string.appearance), back = stringResource(R.string.settings), onClose)
            Column {
                OpenEntry(
                    label = stringResource(R.string.theme),
                    value = layout.themeInWords(theme),
                    onClick = onOpenThemes,
                    modifier = Modifier.mattersNow(MattersNow.Focus)
                )
                OpenEntry(
                    label = stringResource(R.string.text_size),
                    value = stringResource(layout.textSize.label),
                    onClick = { choosingTextSize = true }
                )
                OpenEntry(
                    label = stringResource(R.string.motion),
                    value = stringResource(if (motionRemoved) R.string.motion_none else motion.label),
                    onClick = { choosingMotion = true }
                )
                OpenEntry(
                    label = stringResource(R.string.position_and_space),
                    value = stringResource(
                        if (layout.hasOwnPositions(registry)) {
                            R.string.position_or_space_chosen
                        } else {
                            R.string.everything_as_theme
                        }
                    ),
                    onClick = onOpenPosition
                )
                val colors = layout.colors(registry)
                if (colors.isNotEmpty()) {
                    GroupTitle(
                        stringResource(R.string.show_in_color),
                        Modifier.padding(top = BreuTheme.spacing.medium)
                    )
                    Note(stringResource(R.string.battery_note))
                    ColorToggles(layout, colors) { id, on -> onChange({ it.coloring(listOf(id), on, registry) }, {}) }
                    val inColor = colors.filter { it.color.isOn }.map { it.placed.instance.id }
                    Entry(
                        label = stringResource(R.string.make_all_gray),
                        onClick = {
                            madeGray = inColor
                            onChange({ it.coloring(inColor, on = false, registry) }, { madeGray = emptyList() })
                        },
                        enabled = inColor.isNotEmpty(),
                        strong = true
                    )
                    if (madeGray.isNotEmpty()) {
                        Entry(
                            label = stringResource(R.string.undo),
                            onClick = {
                                val before = madeGray
                                madeGray = emptyList()
                                onChange({ it.coloring(before, on = true, registry) }, { madeGray = before })
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorToggles(layout: Layout, colors: List<PlacedColor>, onChange: (instanceId: String, Boolean) -> Unit) {
    val names = colors.map { item ->
        val (instance, module) = item.placed
        val name = key(instance.id) { module.nameOf(instance.settings) } ?: stringResource(item.color.label)
        name to layout.pages[item.pageIndex].label(item.pageIndex)
    }
    val places = placesOf(names)
    colors.forEachIndexed { index, item ->
        val id = item.placed.instance.id
        key(id) {
            Toggle(
                label = names[index].first,
                checked = item.color.isOn,
                onChange = { onChange(id, it) },
                note = places[index]
            )
        }
    }
}

@Composable
private fun TextSizeOptions(chosen: TextSize, onChoose: (TextSize) -> Unit) {
    Column(Modifier.selectableGroup()) {
        TextSize.entries.forEach { size ->
            Option(label = stringResource(size.label), selected = size == chosen, onSelect = { onChoose(size) })
        }
    }
    Note(stringResource(R.string.text_size_note))
}

private val TextSize.label: Int
    get() = when (this) {
        TextSize.Small -> R.string.text_size_small
        TextSize.Normal -> R.string.text_size_normal
        TextSize.Large -> R.string.text_size_large
        TextSize.VeryLarge -> R.string.text_size_very_large
    }

@Composable
private fun MotionOptions(motion: Motion, removed: Boolean, onChange: (Motion) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Motion.entries.forEach { choice ->
            Option(
                label = stringResource(choice.label),
                selected = choice == motion,
                onSelect = { onChange(choice) },
                note = if (choice == Motion.Subtle) stringResource(R.string.battery_note) else null
            )
        }
    }
    if (removed) Note(stringResource(R.string.motion_removed))
}

private val Motion.label: Int
    get() = when (this) {
        Motion.Subtle -> R.string.motion_subtle
        Motion.None -> R.string.motion_none
    }
