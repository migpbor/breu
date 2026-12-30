package dev.migpbor.breu.core.module

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.ui.theme.MattersNow
import dev.migpbor.breu.ui.theme.mattersNow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/** What a module with a field and its page tell each other while the user types. In pixels. */
@Stable
internal class TypingPlace {
    private var module: LayoutCoordinates? = null

    /** From the top of the module, so it stays the same while the page moves. Null for a module without a [PageField]. */
    var fieldBottom by mutableStateOf<Int?>(null)
        private set

    /** How much of the place of the module, from its bottom up, is under the keyboard. */
    var covered by mutableIntStateOf(0)

    fun placeModule(coordinates: LayoutCoordinates) {
        module = coordinates
    }

    fun placeField(coordinates: LayoutCoordinates) {
        val around = module?.takeIf { it.isAttached } ?: return
        fieldBottom = around.localBoundingBoxOf(coordinates, clipBounds = false).bottom.roundToInt()
    }
}

/** The page provides it to each module. */
internal val LocalTypingPlace = staticCompositionLocalOf { TypingPlace() }

/**
 * Around the only field of a module, so that the page keeps it in sight while the user types and the theme marks it. The
 * typing ends with the keyboard, and when the page or Breu is left, so that no cursor goes on blinking.
 *
 * @param atRest why the field matters while nobody types in it, or null.
 */
@Composable
fun PageField(atRest: MattersNow? = null, content: @Composable () -> Unit) {
    val place = LocalTypingPlace.current
    val focus = LocalFocusManager.current
    var typing by remember { mutableStateOf(false) }
    // Another screen may already have the focus, and must keep it.
    LifecycleResumeEffect(focus) { onPauseOrDispose { if (typing) focus.clearFocus() } }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    if (typing) {
        LaunchedEffect(keyboard, density) {
            snapshotFlow { keyboard.getBottom(density) > 0 }.dropWhile { !it }.first { !it }
            focus.clearFocus()
        }
    }
    Box(
        Modifier
            .mattersNow(if (typing) MattersNow.Typing else atRest)
            .onGloballyPositioned(place::placeField)
            .onFocusChanged { typing = it.hasFocus }
    ) { content() }
}

/** For the list at the end of a module that fills its place: it ends where the keyboard begins, so all of it can be reached. */
@Composable
fun Modifier.endsAboveKeyboard(): Modifier {
    val place = LocalTypingPlace.current
    return layout { measurable, constraints ->
        val height = (constraints.maxHeight - place.covered).coerceAtLeast(0)
        val content = measurable.measure(constraints.copy(minHeight = 0, maxHeight = height))
        layout(content.width, constraints.maxHeight) { content.place(0, 0) }
    }
}
