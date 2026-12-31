package dev.migpbor.breu.data.start

import dev.migpbor.breu.data.ChoicesJson
import dev.migpbor.breu.data.JsonFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The screens of the first-run setup, in their order. Saved by name, so a name must never change once released. */
@Serializable
enum class FirstRunStep { Theme, Navigation, Apps, Color }

/**
 * How far the setup of a new install went, saved in [file]. What the user chooses there is in the layout. Reads and
 * writes in [scope]. Create only one per file.
 *
 * Every change counts at once, also when it could not be saved, so a full phone never keeps the user in the setup. The
 * next start then goes on from what was saved last.
 */
class FirstRunSource(file: File, private val scope: CoroutineScope) {
    private val file =
        JsonFile(file, scope, SavedFirstRun.serializer(), default = SavedFirstRun(), json = FirstRunJson)

    /** Every read and change of the file, in the order of the calls. [saved] and [step] are set only while it is held. */
    private val changes = Mutex()

    /** Null until the file is read. */
    private var saved: SavedFirstRun? = null
    private val mutableStep = MutableStateFlow<FirstRunStep?>(null)

    /** The screen to show now, or null when there is none. Known after [load] or any change. */
    val step: StateFlow<FirstRunStep?> = mutableStep.asStateFlow()

    suspend fun load() {
        change { it }
    }

    /** Only for an install that has no layout yet. Changes nothing when the setup began before, also when it is over. */
    suspend fun begin(): Boolean = change {
        if (it == SavedFirstRun()) SavedFirstRun(FirstRunStep.entries.first()) else it
    }

    /** Changes nothing when the setup is not open, as after a late tap. */
    suspend fun goTo(step: FirstRunStep): Boolean = change { if (it.step == null) it else SavedFirstRun(step) }

    /** The setup is never shown again. */
    suspend fun finish(): Boolean = change { if (it.step == null) it else SavedFirstRun(isOver = true) }

    /** Goes on even if who asked is gone, so that [step] always follows the file. Returns false when it was not saved. */
    private suspend fun change(change: (SavedFirstRun) -> SavedFirstRun): Boolean =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            changes.withLock {
                val before = saved ?: file.values.first()
                val after = change(before)
                saved = after
                mutableStep.value = after.step
                after == before || file.update { after }
            }
        }.await()
}

/** @param step null before the setup begins, after it is over, and for one that this version does not know. */
@Serializable
private data class SavedFirstRun(val step: FirstRunStep? = null, val isOver: Boolean = false)

private val FirstRunJson = Json(ChoicesJson) {
    coerceInputValues = true
}
