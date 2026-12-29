package dev.migpbor.breu.data.tips

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

    /** The ones done since Breu started, also when they could not be saved. */
    private val done = MutableStateFlow(emptySet<String>())

    /** The gesture to show now. Missing when the user knows them all, or when that cannot be read. */
    val next: Flow<DataResult<Gesture>> = combine(this.file.values, done) { saved, done ->
        Gesture.entries.find { it.id !in saved.known && it.id !in done }?.let { DataResult.Ok(it) }
            ?: DataResult.Missing
    }.distinctUntilChanged()

    /** The user made the gesture or dismissed its tip, so it is never shown again. */
    fun done(gesture: Gesture) {
        if (gesture.id in done.value) return
        done.update { it + gesture.id }
        scope.launch { file.update { it.copy(known = it.known + gesture.id) } }
    }

    override suspend fun saved(): DataResult<String> = file.saved()

    override suspend fun replace(saved: String): Boolean {
        val before = done.value
        val isSaved = file.replace(saved)
        // What was done before counts only if it is in the new file too.
        if (isSaved) done.update { it - before }
        return isSaved
    }
}

@Serializable
private data class Tips(val known: Set<String> = emptySet())

private val AllKnown = Tips(Gesture.entries.map { it.id }.toSet())
