package dev.migpbor.breu.ui.settings

import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.data.export.ExportedData
import dev.migpbor.breu.data.export.ImportCheck
import dev.migpbor.breu.data.export.ImportSource
import dev.migpbor.breu.data.export.ReplaceResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the screen says after an import, or after its way back. Except for the first two, nothing was replaced. */
sealed interface ImportResult {
    data object Imported : ImportResult

    /** What was there before the import is back. */
    data object Undone : ImportResult

    /** The user chose no file. */
    data object Cancelled : ImportResult

    /** The phone has nothing to choose a file with. */
    data object NoPicker : ImportResult

    /** The file could not be used. */
    data class BadFile(val check: ImportCheck) : ImportResult

    /** [data] could not be read, so it could not be kept. */
    data class Unreadable(val data: List<ExportedData>) : ImportResult

    /** There is nothing to bring back any more. */
    data object NothingKept : ImportResult

    data class NotSaved(val isPutBack: Boolean) : ImportResult
}

/**
 * The import that is going on, and how the last one ended. All of it is on the main thread.
 *
 * @param scope where the data is replaced to the end, also after the screen is gone.
 */
class ImportState(private val source: ImportSource, private val scope: CoroutineScope) {
    /** Null until one ends, and again once its screen is left. */
    var result by mutableStateOf<ImportResult?>(null)
        private set

    /** The file that waits for the answer of the user, or null. */
    var asked by mutableStateOf<ImportCheck.Valid?>(null)
        private set

    private var reading: Job? = null
    private var replacing: Job? = null

    /** Whether the picker is on screen, so that a second tap before it covers the button opens no other. */
    private var isChoosing = false

    /** Whether data is being replaced now, so that nothing else reads it halfway. */
    val isReplacing: Boolean
        get() = replacing?.isActive == true

    /** @param open opens the picker, whose answer goes to [onChosen]. Returns false when there is none. */
    fun start(open: () -> Boolean) {
        if (isChoosing || reading?.isActive == true || isReplacing) return
        result = null
        isChoosing = open()
        if (!isChoosing) result = ImportResult.NoPicker
    }

    /** @param file null when the user chose none. */
    fun onChosen(file: Uri?) {
        isChoosing = false
        if (file == null) {
            result = ImportResult.Cancelled
            return
        }
        reading = scope.launch {
            when (val check = source.examine(file)) {
                is ImportCheck.Valid -> asked = check
                else -> result = ImportResult.BadFile(check)
            }
        }
    }

    /** Yes to the question about [asked]. */
    fun confirm() {
        val file = asked ?: return
        asked = null
        replace(ImportResult.Imported) { source.replaceWith(file) }
    }

    /** No to the same question. */
    fun giveUp() {
        asked = null
    }

    fun undo() = replace(ImportResult.Undone) { source.undo() }

    private fun replace(done: ImportResult, change: suspend () -> ReplaceResult) {
        if (isReplacing) return
        result = null
        replacing = scope.launch {
            result = when (val end = change()) {
                ReplaceResult.Done -> done
                ReplaceResult.NothingKept -> ImportResult.NothingKept
                is ReplaceResult.Unreadable -> ImportResult.Unreadable(end.data)
                is ReplaceResult.NotSaved -> ImportResult.NotSaved(end.isPutBack)
            }
        }
    }

    /** The question must not come after Breu was left. */
    fun cancelReading() {
        reading?.cancel()
    }

    /** Waits for the end of the reading, also when it was cancelled. */
    @VisibleForTesting
    internal suspend fun join() {
        reading?.join()
    }

    /** The screen was left. What is being replaced goes on. */
    fun forget() {
        cancelReading()
        isChoosing = false
        asked = null
        result = null
    }
}
