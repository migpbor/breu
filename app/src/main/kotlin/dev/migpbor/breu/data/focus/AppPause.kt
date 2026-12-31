package dev.migpbor.breu.data.focus

import dev.migpbor.breu.data.apps.App
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** An [app] that waits to be opened. @param isReady whether the [pause] is over, so that the user can open it. */
data class PausedApp(val app: App, val pause: PauseLength, val isReady: Boolean = false)

/**
 * Holds back the apps of [FocusGroup.Paused] that the user opens from Breu, one at a time. It never opens one by itself:
 * the user does, with [open], once the pause is over. Everything here runs on the main thread, which [scope] has.
 */
class AppPause(private val focus: FocusSource, private val scope: CoroutineScope) {
    private val mutableWaiting = MutableStateFlow<PausedApp?>(null)

    /** The app that waits, or null. */
    val waiting: StateFlow<PausedApp?> = mutableWaiting.asStateFlow()

    private var start: (() -> Unit)? = null
    private var work: Job? = null

    /** Calls [start] at once when [app] has no pause, and otherwise keeps it for [open]. Takes the place of the one before. */
    fun before(app: App, start: () -> Unit) {
        giveUp()
        work = scope.launch {
            val pause = focus.pauseBefore(app) ?: return@launch start()
            this@AppPause.start = start
            mutableWaiting.value = PausedApp(app, pause)
            delay(pause.seconds.seconds)
            mutableWaiting.value = PausedApp(app, pause, isReady = true)
        }
    }

    /** Opens the app that waits, and does nothing before its pause is over. */
    fun open() {
        val start = start.takeIf { waiting.value?.isReady == true } ?: return
        giveUp()
        start()
    }

    /** Forgets the app and ends its wait, which starts again the next time. */
    fun giveUp() {
        work?.cancel()
        work = null
        start = null
        mutableWaiting.value = null
    }
}
