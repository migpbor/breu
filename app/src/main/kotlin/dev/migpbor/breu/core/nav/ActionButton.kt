package dev.migpbor.breu.core.nav

import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.ui.settings.label
import dev.migpbor.breu.ui.theme.BreuTheme

/** Tells the page, which decides what every swipe is, whether one began on the shortcut button. */
internal class ButtonTouch {
    private var touched: PointerId? = null

    /** The finger went down on the button, before the page gets the same event. */
    fun touch(pointer: PointerId) {
        touched = pointer
    }

    fun began(pointer: PointerId): Boolean = touched == pointer
}

/** The room that the button takes at its end of the bar. Its outline lines up with the margin of the page. */
internal val buttonRoom: Dp
    @Composable
    get() = LocalMinimumInteractiveComponentSize.current + BreuTheme.spacing.small

/**
 * The shortcut button. It handles the tap and the long press; a swipe belongs to the page, which asks [touch]. Screen
 * readers read both actions and offer the one of the swipe up in their menu.
 *
 * @param onLongPress opens the settings of the button.
 */
@Composable
internal fun ActionButton(
    button: ShortcutButton,
    touch: ButtonTouch,
    onAction: (QuickAction) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description =
        stringResource(R.string.shortcut_button_actions, button.tap.spoken(), button.swipeUp.spoken())
    val swipeUp = button.swipeUp.does()?.let { label ->
        CustomAccessibilityAction(label) {
            onAction(button.swipeUp)
            true
        }
    }
    val margin = BreuTheme.spacing.small
    val right = button.side == ButtonSide.Right
    Box(
        modifier =
            modifier
                .absolutePadding(left = if (right) 0.dp else margin, right = if (right) margin else 0.dp)
                .size(LocalMinimumInteractiveComponentSize.current)
                .pointerInput(touch) {
                    awaitEachGesture { touch.touch(awaitFirstDown(requireUnconsumed = false).id) }
                }
                .semantics {
                    contentDescription = description
                    customActions = listOfNotNull(swipeUp)
                }
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = button.tap.does(),
                    onLongClickLabel = stringResource(R.string.set_up_button),
                    onLongClick = onLongPress,
                    onClick = { onAction(button.tap) }
                ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier =
                Modifier
                    .size(BreuTheme.spacing.extraLarge)
                    .border(BreuTheme.spacing.line, MaterialTheme.colorScheme.outline, BreuTheme.shapes.button),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_shortcut),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QuickAction.spoken(): String =
    if (this is QuickAction.OpenApp && app == null) stringResource(R.string.app_not_installed, name) else label()

/** What to call the action, or null when it does nothing. */
@Composable
private fun QuickAction.does(): String? = when (this) {
    QuickAction.Nothing -> null
    is QuickAction.OpenApp -> app?.let { stringResource(R.string.open_app, name) }
    else -> label()
}
