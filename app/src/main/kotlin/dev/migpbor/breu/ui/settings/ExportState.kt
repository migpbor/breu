package dev.migpbor.breu.ui.settings

import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.data.export.ExportResult
import dev.migpbor.breu.data.export.ExportSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The export that is going on, and how the last one ended. All of it is on the main thread.
 *
 * @param scope where the file is written to its end, also after the screen is gone.
 */
class ExportState(private val source: ExportSource, private val scope: CoroutineScope) {
    /** Null until an export ends, and again once its screen is left. */
    var result by mutableStateOf<ExportResult?>(null)
        private set

    private var check: Job? = null
    private var saving: Job? = null

    /** Whether the picker is on screen, so that a second tap before it covers the button opens no other. */
    private var isChoosing = false

    /** Whether a file is being written now, from data that must not be replaced meanwhile. */
    val isSaving: Boolean
        get() = saving?.isActive == true

    /**
     * Checks that everything can be read, so that no file is made in vain, and only then asks for a place.
     *
     * @param choose opens the picker, whose answer goes to [onChosen]. Returns false when there is none.
     */
    fun start(choose: () -> Boolean) {
        if (isChoosing || check?.isActive == true || isSaving) return
        result = null
        check = scope.launch {
            val unreadable = source.unreadable()
            if (unreadable.isNotEmpty()) {
                result = ExportResult.Unreadable(unreadable)
            } else {
                isChoosing = choose()
                if (!isChoosing) result = ExportResult.NoPicker
            }
        }
    }

    /** @param file null when the user chose none. */
    fun onChosen(file: Uri?) {
        isChoosing = false
        if (file == null) {
            result = ExportResult.Cancelled
        } else {
            saving = scope.launch { result = source.save(file) }
        }
    }

    /** The picker must not open over something else. */
    fun cancelCheck() {
        check?.cancel()
    }

    /** Waits for the end of the check, also when it was cancelled. */
    @VisibleForTesting
    internal suspend fun join() {
        check?.join()
    }

    /** The screen was left. A file that is being written goes on. */
    fun forget() {
        cancelCheck()
        isChoosing = false
        result = null
    }
}
