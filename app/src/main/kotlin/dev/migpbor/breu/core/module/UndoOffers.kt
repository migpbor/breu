package dev.migpbor.breu.core.module

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * @param text what was done.
 * @param name what it was done to, for a [text] that has a place for it.
 */
internal class UndoOffer(@param:StringRes val text: Int, val name: String?, val onUndo: () -> Unit)

/**
 * The one line that offers to undo the last removal, whatever it was: a module, a page, or an app that left the
 * favorites or a folder. It stays when the user goes to another screen of Breu.
 *
 * @param scope where the time to undo passes, on the main thread.
 */
class UndoOffers(private val scope: CoroutineScope) {
    private var offering: Job? = null

    /** How long the line stays. Whoever draws it makes it longer for who asked Android for more time. */
    var millis = UNDO_MILLIS
        internal set

    internal var current by mutableStateOf<UndoOffer?>(null)
        private set

    /**
     * Shows [text] with a button to undo it, once [isDone] returns true. The line that was there ends now: only the last
     * removal can be undone.
     */
    fun offer(@StringRes text: Int, isDone: suspend () -> Boolean, name: String? = null, onUndo: () -> Unit) {
        end()
        offering = scope.launch {
            if (!isDone()) return@launch
            current = UndoOffer(text, name, onUndo)
            delay(millis)
            current = null
        }
    }

    internal fun undo() {
        val offer = current
        end()
        offer?.onUndo?.invoke()
    }

    /** Only the one that still waits for its change to be saved, so that none appears after Breu was left. */
    internal fun endWaiting() {
        if (current == null) offering?.cancel()
    }

    fun end() {
        offering?.cancel()
        current = null
    }

    internal companion object {
        /** Long enough to read the line and reach it. */
        const val UNDO_MILLIS = 6_000L
    }
}

/** For whatever removes something that can come back. */
val LocalUndoOffers = staticCompositionLocalOf { UndoOffers(MainScope()) }
