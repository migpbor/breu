package dev.migpbor.breu.modules.tasks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** What the user changed here and waits for its save, only to show how that ended. The save itself goes on without it. */
@Stable
internal class Saves(private val scope: CoroutineScope) {
    private val waiting = SupervisorJob(scope.coroutineContext.job)

    /** Whether the last one could not be saved. */
    var failed by mutableStateOf(false)
        private set

    /**
     * At once, so that the order is the one of the taps and leaving loses nothing.
     *
     * @param save says whether it worked.
     */
    fun start(onFailed: () -> Unit = {}, save: suspend () -> Boolean) {
        scope.launch(waiting, CoroutineStart.UNDISPATCHED) {
            failed = !save()
            if (failed) onFailed()
        }
    }

    fun stopWaiting() = waiting.cancelChildren()

    fun forget() {
        failed = false
    }
}

/** They stop waiting when the page or the screen that this is called in is left, and when Breu is paused. */
@Composable
internal fun rememberSaves(): Saves {
    val scope = rememberCoroutineScope()
    val saves = remember(scope) { Saves(scope) }
    // Before the page is left too, which stays composed beside the one that is open.
    LifecycleResumeEffect(saves) { onPauseOrDispose { saves.stopWaiting() } }
    LifecycleStartEffect(saves) { onStopOrDispose { saves.forget() } }
    return saves
}
