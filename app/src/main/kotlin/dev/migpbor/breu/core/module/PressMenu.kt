package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntRect
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * One line of the menu. With [more], a tap on it shows those in place of the menu instead of calling [onClick]. With a
 * [question], it asks for that name there.
 */
class MenuItem private constructor(
    @param:StringRes private val resource: Int,
    private val text: String?,
    internal val more: List<MenuItem>,
    internal val question: NameQuestion?,
    internal val onClick: () -> Unit
) {
    constructor(@StringRes label: Int, onClick: () -> Unit) : this(label, null, emptyList(), null, onClick)

    constructor(@StringRes label: Int, more: List<MenuItem>) : this(label, null, more, null, {})

    constructor(@StringRes label: Int, question: NameQuestion) : this(label, null, emptyList(), question, {})

    /** With a name that comes from another app or from the user. */
    constructor(label: String, onClick: () -> Unit) : this(0, label, emptyList(), null, onClick)

    internal val label: String
        @Composable
        get() = text ?: stringResource(resource)
}

/**
 * Asks how to name something new, before it is made. Closing the question makes nothing.
 *
 * @param description what the name is for.
 * @param automaticName what is used when the name is left empty.
 * @param onName gets the name as typed, which can be blank.
 */
class NameQuestion(
    @param:StringRes internal val description: Int,
    @param:StringRes internal val automaticName: Int,
    internal val onName: (String) -> Unit
)

/** Draws the menus of one screen, and the line that offers to undo what was chosen in one. */
internal interface PressMenuWindow {
    /** The menu of the part of the screen under the finger. */
    fun open(items: () -> List<MenuItem>)

    /** The menu of one thing there, whose [items] come before the ones of the page. */
    fun openFor(items: suspend () -> List<MenuItem>)

    fun offerUndo(@StringRes text: Int, isDone: suspend () -> Boolean, onUndo: () -> Unit)
}

/** The menu that a long press opens near the finger, for the part of the screen being drawn. */
class PressMenu internal constructor(
    internal val press: Press,
    private val window: PressMenuWindow?,
    private val items: () -> List<MenuItem>
) {
    /** From now until the finger is lifted, nothing else reacts to it. */
    fun open() {
        press.openedMenu = true
        window?.open(items)
    }

    /**
     * Like [open], for something with a menu of its own, such as an app. The [items] come first, and the ones that lead
     * to edit mode and to the settings of Breu are below them. The menu opens once they are read.
     */
    fun openFor(items: suspend () -> List<MenuItem>) {
        press.openedMenu = true
        window?.openFor(items)
    }

    /** Shows [text] with a button to undo it for a few seconds, once [isDone] returns true. */
    fun offerUndo(@StringRes text: Int, isDone: suspend () -> Boolean, onUndo: () -> Unit) {
        window?.offerUndo(text, isDone, onUndo)
    }
}

/** The finger that is on the screen. */
class Press {
    /** Where it went down, on the screen, or null while there is none, as when a screen reader opens the menu. */
    internal var place: Offset? = null
    internal var openedMenu = false
}

/**
 * The page takes by itself a long press that no module keeps, so this is only for a module that would: one with views
 * of another app, or with an area that reacts to a tap. Whoever recognizes the press also vibrates, which
 * `combinedClickable` does by itself.
 */
val LocalPressMenu = staticCompositionLocalOf { PressMenu(Press(), window = null) { emptyList() } }

/**
 * Tells the [LocalPressMenu] where the finger is, and keeps the finger that opened it from doing anything else here. A
 * window over the page, such as an open folder, needs its own.
 */
@Composable
internal fun Modifier.followsPress(): Modifier {
    val press = LocalPressMenu.current.press
    val area = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { area[0] = it }.pointerInput(press) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            press.openedMenu = false
            press.place = area[0]?.takeIf { it.isAttached }?.localToScreen(down.position)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (press.openedMenu) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            } finally {
                press.place = null
            }
        }
    }
}

/** Where a window over the page may be, in pixels: clear of the system bars and the keyboard, with a margin. */
@Composable
internal fun popupArea(): IntRect {
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.safeDrawing
    val direction = LocalLayoutDirection.current
    val space = BreuTheme.spacing.medium
    val margin = with(density) { space.roundToPx() }
    return IntRect(
        left = insets.getLeft(density, direction) + margin,
        top = insets.getTop(density) + margin,
        right = screen.width - insets.getRight(density, direction) - margin,
        bottom = screen.height - insets.getBottom(density) - margin
    )
}
