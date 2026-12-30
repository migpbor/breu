package dev.migpbor.breu.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.nav.AppLooks
import dev.migpbor.breu.core.nav.buttonApp
import dev.migpbor.breu.data.apps.ButtonColor
import dev.migpbor.breu.data.apps.ButtonDistance
import dev.migpbor.breu.data.apps.ButtonGesture
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.ButtonSize
import dev.migpbor.breu.data.apps.ButtonStyle
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.ui.theme.BreuAppMarker
import dev.migpbor.breu.ui.theme.BreuPicture
import dev.migpbor.breu.ui.theme.BreuPictureChoice
import dev.migpbor.breu.ui.theme.BreuShortcutButtonPicture
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.CheckboxKind
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow

/**
 * What the shortcut button does, how it looks and where it is.
 *
 * @param looks where it gets the icons and the colors of the apps.
 * @param back the name of the screen that [onClose] goes to: the settings of Breu, or the page with the button.
 * @param picker chooses what a gesture does. It fills the screen, and gets the name of the gesture, what it does now and
 * what to call with the choice.
 */
@Composable
fun ButtonSettingsScreen(
    button: ShortcutButton,
    onSideChange: (ButtonSide) -> Unit,
    onActionChange: (ButtonGesture, QuickAction) -> Unit,
    saveFailures: Int,
    back: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onStyleChange: (change: (ButtonStyle) -> ButtonStyle) -> Unit = {},
    looks: AppLooks? = null,
    picker: @Composable (String, QuickAction, onChoose: (QuickAction) -> Unit) -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf<ButtonGesture?>(null) }
    // Kept here, so that a choice returns to the row that asked.
    val scroll = rememberScrollState()
    choosing?.let { gesture ->
        BackHandler { choosing = null }
        return picker(stringResource(gesture.label), button.actionOf(gesture)) {
            choosing = null
            onActionChange(gesture, it)
        }
    }
    ScreenFrame(saveFailures, modifier) {
        BackHandler(onBack = onClose)
        ScreenColumn(scroll) {
            Column(verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
                ScreenHeader(stringResource(R.string.shortcut_button), back, onClose)
                Note(stringResource(R.string.shortcut_button_note))
            }
            val isOn = button.side != ButtonSide.Off
            if (isOn) {
                Column {
                    ButtonGesture.entries.forEach { ActionRow(it, button.actionOf(it), looks) { choosing = it } }
                }
                LookGroup(button, looks) { look -> onStyleChange { it.copy(look = look) } }
                if (button.style.look.hasColor) {
                    Choices(R.string.button_color, ButtonColor.entries, button.style.color, { it.label }) { color ->
                        onStyleChange { it.copy(color = color) }
                    }
                }
            }
            SideGroup(button.side, onSideChange, if (isOn) Modifier else Modifier.mattersNow(MattersNow.Focus))
            // In the center there is no side to be near or far from.
            if (isOn && button.side != ButtonSide.Center) {
                Choices(R.string.button_distance, ButtonDistance.entries, button.style.distance, { it.label }) { far ->
                    onStyleChange { it.copy(distance = far) }
                }
            }
            if (isOn && button.style.look != ButtonLook.Invisible) {
                Choices(R.string.button_size, ButtonSize.entries, button.style.size, { it.label }) { size ->
                    onStyleChange { it.copy(size = size) }
                }
            }
        }
    }
}

/** Off is apart from the places, in a line of its own. */
@Composable
private fun SideGroup(side: ButtonSide, onChange: (ButtonSide) -> Unit, modifier: Modifier) =
    Group(stringResource(R.string.button_position)) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(BreuTheme.spacing.small)) {
            listOf(listOf(ButtonSide.Left, ButtonSide.Center, ButtonSide.Right), listOf(ButtonSide.Off)).forEach {
                ChoiceButtons(it.map { one -> Choice(stringResource(one.label), one == side) { onChange(one) } })
            }
        }
    }

@Composable
private fun <T> Choices(@StringRes title: Int, options: List<T>, chosen: T, label: (T) -> Int, onChoose: (T) -> Unit) =
    Group(stringResource(title)) {
        ChoiceButtons(options.map { Choice(stringResource(label(it)), it == chosen) { onChoose(it) } })
    }

/** Four pictures in a line. With large text each look has a line of its own, with what it is in words. */
@Composable
private fun LookGroup(button: ShortcutButton, looks: AppLooks?, onChoose: (ButtonLook) -> Unit) =
    Group(stringResource(R.string.button_look)) {
        val tap = button.tap.buttonApp(looks, withColor = true, withIcon = true)
        val swipeUp = button.swipeUp.buttonApp(looks, withColor = true, withIcon = false)
        val name = button.tap.label()
        val picture = @Composable { look: ButtonLook ->
            val colors = looks?.colorPolicy ?: BreuTheme.colorPolicy
            BreuShortcutButtonPicture(look, button.style, tap, swipeUp, name, colors)
        }
        val largeText = LocalDensity.current.fontScale >= LARGE_TEXT
        Column(
            (if (largeText) Modifier else Modifier.mattersNow(MattersNow.Focus)).fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small)
        ) {
            ButtonLook.entries.chunked(if (largeText) 1 else LOOKS_IN_A_LINE).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small)) {
                    line.forEach { look ->
                        val chosen = look == button.style.look
                        val place = Modifier.weight(1f).choice(chosen, CheckboxKind.OneOfSeveral, { onChoose(look) })
                        if (largeText) {
                            val focus = if (chosen) Modifier.mattersNow(MattersNow.Focus) else Modifier
                            LookLine(look, chosen, place.then(focus)) { picture(look) }
                        } else {
                            BreuPictureChoice(stringResource(look.label), chosen, place) { picture(look) }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun LookLine(look: ButtonLook, chosen: Boolean, modifier: Modifier, picture: @Composable () -> Unit) = Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        val type = BreuTheme.typography
        Text(text = stringResource(look.label), style = if (chosen) type.strongEntry else type.entry)
        Note(stringResource(look.description))
    }
    BreuPicture(chosen, Modifier.width(PictureWidth), picture)
}

/** A gesture and what it does now, or why it does nothing. With large text the second goes below the first. */
@Composable
private fun ActionRow(gesture: ButtonGesture, action: QuickAction, looks: AppLooks?, onClick: () -> Unit) = Column(
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.choose_action),
                role = Role.Button,
                onClick = onClick
            )
            .heightIn(min = LocalMinimumInteractiveComponentSize.current)
            .padding(vertical = BreuTheme.spacing.small),
    verticalArrangement = Arrangement.Center
) {
    val name = @Composable { modifier: Modifier ->
        Text(text = stringResource(gesture.label), style = BreuTheme.typography.body, modifier = modifier)
    }
    val value = @Composable {
        Row(
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            action.buttonApp(looks, withColor = true, withIcon = false)?.let {
                BreuAppMarker(it.color, colorPolicy = looks?.colorPolicy ?: BreuTheme.colorPolicy)
            }
            Text(
                text = action.label(),
                style = BreuTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    val problem = action.problem()
    when {
        problem != null -> {
            name(Modifier)
            Text(
                text = problem,
                style = BreuTheme.typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LocalDensity.current.fontScale >= LARGE_TEXT -> {
            name(Modifier)
            value()
        }

        else -> Row(
            horizontalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            name(Modifier)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { value() }
        }
    }
}

private const val LOOKS_IN_A_LINE = 4

/** As in docs/design/use/button-settings, where they share the width. */
private val PictureWidth = 62.dp

private val ButtonLook.label: Int
    get() = when (this) {
        ButtonLook.AsTheme -> R.string.space_as_theme
        ButtonLook.Line -> R.string.button_line
        ButtonLook.Dot -> R.string.button_dot
        ButtonLook.Arrow -> R.string.button_arrow
        ButtonLook.Ring -> R.string.button_ring
        ButtonLook.Name -> R.string.button_name
        ButtonLook.Icon -> R.string.button_icon
        ButtonLook.Invisible -> R.string.button_invisible
    }

private val ButtonLook.description: Int
    get() = when (this) {
        ButtonLook.AsTheme -> R.string.button_as_theme_note
        ButtonLook.Line -> R.string.button_line_note
        ButtonLook.Dot -> R.string.button_dot_note
        ButtonLook.Arrow -> R.string.button_arrow_note
        ButtonLook.Ring -> R.string.button_ring_note
        ButtonLook.Name -> R.string.button_name_note
        ButtonLook.Icon -> R.string.button_icon_note
        ButtonLook.Invisible -> R.string.button_invisible_note
    }

private val ButtonColor.label: Int
    get() = when (this) {
        ButtonColor.App -> R.string.button_color_app
        ButtonColor.White -> R.string.button_color_white
        ButtonColor.Gray -> R.string.button_color_gray
    }

private val ButtonDistance.label: Int
    get() = when (this) {
        ButtonDistance.Near -> R.string.button_near
        ButtonDistance.AsTheme -> R.string.space_as_theme
        ButtonDistance.Far -> R.string.button_far
    }

private val ButtonSize.label: Int
    get() = when (this) {
        ButtonSize.Smaller -> R.string.button_smaller
        ButtonSize.AsTheme -> R.string.space_as_theme
        ButtonSize.Larger -> R.string.button_larger
    }

private val ButtonSide.label: Int
    get() = when (this) {
        ButtonSide.Off -> R.string.button_off
        ButtonSide.Right -> R.string.button_right
        ButtonSide.Left -> R.string.button_left
        ButtonSide.Center -> R.string.button_center
    }

private val ButtonGesture.label: Int
    get() = when (this) {
        ButtonGesture.Tap -> R.string.button_tap
        ButtonGesture.SwipeUp -> R.string.button_swipe_up
    }
