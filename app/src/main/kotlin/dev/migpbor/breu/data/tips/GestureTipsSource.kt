package dev.migpbor.breu.data.tips

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** What a finger does on any page, in the order to show it. The [id] is saved, so it must never change once released. */
enum class Gesture(val id: String) {
    Search("search"),
    Index("index"),
    LongPress("long_press")
}

/**
 * Which gestures the user already knows, saved in [file]. Reads and writes in [scope]. Create only one per file.
 */
class GestureTipsSource(file: File, private val scope: CoroutineScope) : SavedChoices {
    private val file = JsonFile(file, scope, Tips.serializer(), default = Tips(), ifDamaged = AllKnown)

    /** Every read and change of the file, in the order of the calls. [state] is set only while it is held. */
    private val changes = Mutex()

    private val state = MutableStateFlow(State())

    /** The gesture to show now. Missing when the user knows them all, or when that cannot be read. */
    val next: Flow<DataResult<Gesture>> = flow {
        changes.withLock {
            val known = this@GestureTipsSource.file.values.first().known
            state.update { it.copy(known = known) }
        }
        emitAll(state.mapNotNull { it.next() })
    }.distinctUntilChanged()

    /** The user made the gesture or dismissed its tip, so it is never shown again. */
    fun done(gesture: Gesture) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            changes.withLock {
                if (gesture.id in state.value.done) return@withLock
                state.update { it.copy(done = it.done + gesture.id) }
                file.update { it.copy(known = it.known + gesture.id) }
            }
        }
    }

    /** With every gesture that was done before. */
    override suspend fun saved(): DataResult<String> = changes.withLock { file.saved() }

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    /**
     * What was done before counts only if it is in the new file too. Goes on even if who asked is gone, so that the
     * state always follows the file.
     */
    override suspend fun replace(saved: String): Boolean = scope.async(start = CoroutineStart.UNDISPATCHED) {
        changes.withLock {
            file.replace(saved).also { isSaved ->
                if (isSaved) state.value = State(known = file.values.first().known)
            }
        }
    }.await()

    /**
     * @param known the ones in the file, or null until it is read.
     * @param done the ones done since Breu started, also when they could not be saved.
     */
    private data class State(val known: Set<String>? = null, val done: Set<String> = emptySet()) {
        /** Null until the file is read. */
        fun next(): DataResult<Gesture>? = known?.let {
            Gesture.entries.find { it.id !in known && it.id !in done }?.let { DataResult.Ok(it) } ?: DataResult.Missing
        }
    }
}

@Serializable
private data class Tips(val known: Set<String> = emptySet())

private val AllKnown = Tips(Gesture.entries.map { it.id }.toSet())
