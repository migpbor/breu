package dev.migpbor.breu.core.nav

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.migpbor.breu.R
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.ui.settings.label
import dev.migpbor.breu.ui.theme.BreuShortcutButton
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ButtonPlace
import kotlinx.coroutines.CoroutineScope

/** Tells the page, which decides what every swipe is, whether one began on the shortcut button. */
internal class ButtonTouch {
    private var touched: PointerId? = null

    /** The finger went down on the button, before the page gets the same event. */
    fun touch(pointer: PointerId) {
        touched = pointer
    }

    fun began(pointer: PointerId): Boolean = touched == pointer
}

/** How far the finger that began on the button went up, from 0 to 1. The upper part of the button follows it. */
@Stable
internal class ButtonPull(scope: CoroutineScope) {
    private val place = Settling(scope, 0f)
    private var held = false
    val value: Float
        get() = place.value

    fun follow(share: Float) {
        if (share == 0f && !held) return
        held = true
        place.moveTo(share)
    }

    fun letGo() {
        if (held) place.settleTo(0f)
        held = false
    }

    fun rest() {
        held = false
        place.moveTo(0f)
    }
}

@Composable
internal fun rememberButtonPull(): ButtonPull {
    val scope = rememberCoroutineScope()
    val pull = remember { ButtonPull(scope) }
    // Nothing goes on moving when Breu comes back.
    LifecycleStartEffect(pull) { onStopOrDispose { pull.rest() } }
    return pull
}

/**
 * The shortcut button. It handles the tap and the long press; a swipe belongs to the page, which asks [touch]. Screen
 * readers read both actions and offer the one of the swipe up in their menu. All of its [place] reacts to the finger,
 * whatever is drawn there.
 *
 * @param looks where the apps get their icons and colors.
 * @param swiped how far the finger went up, from 0 to 1.
 * @param onLongPress opens the settings of the button.
 */
@Composable
internal fun ActionButton(
    button: ShortcutButton,
    place: ButtonPlace,
    touch: ButtonTouch,
    looks: AppLooks?,
    swiped: () -> Float,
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
    val asTheme = button.style.look == ButtonLook.AsTheme
    Box(
        modifier =
            modifier
                .size(place.size)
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
                )
                .padding(bottom = if (asTheme) place.spaceBelow else 0.dp),
        contentAlignment = if (asTheme) Alignment.BottomCenter else Alignment.Center
    ) {
        BreuShortcutButton(
            style = button.style,
            tap = button.tap.buttonApp(
                looks,
                withColor = button.style.showsAppColor,
                withIcon = button.style.look == ButtonLook.Icon
            ),
            swipeUp = button.swipeUp.buttonApp(looks, withColor = asTheme, withIcon = false),
            name = button.tap.label(),
            colorPolicy = looks?.colorPolicy ?: BreuTheme.colorPolicy,
            swiped = swiped
        )
    }
}

/** Whether there is something to do, so that the button may show that it comes. */
internal val QuickAction.doesSomething: Boolean
    get() = this != QuickAction.Nothing && (this !is QuickAction.OpenApp || app != null)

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
