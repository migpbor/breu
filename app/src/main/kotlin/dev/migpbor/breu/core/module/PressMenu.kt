package dev.migpbor.breu.core.module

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
import androidx.compose.ui.unit.IntRect
import dev.migpbor.breu.ui.theme.BreuTheme

/** The menu that a long press opens near the finger, for the part of the screen being drawn. */
class PressMenu(internal val press: Press, private val show: () -> Unit) {
    /** From now until the finger is lifted, nothing else reacts to it. */
    fun open() {
        press.openedMenu = true
        show()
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
val LocalPressMenu = staticCompositionLocalOf { PressMenu(Press()) {} }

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
