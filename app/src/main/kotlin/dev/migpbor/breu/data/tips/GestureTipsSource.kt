package dev.migpbor.breu.data.tips

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What a finger does on any page, in the order to show it. The [id] is saved, so it must never change once released. */
enum class Gesture(val id: String) {
    Search("search"),
    Index("index"),
    LongPress("long_press")
}

/**
 * Which gestures the user already knows, saved in [file]. Reads and writes in [scope]. Create only one per file.
 */
class GestureTipsSource(file: File, private val scope: CoroutineScope) {
    private val dataStore = DataStoreFactory.create(serializer = TipsSerializer, scope = scope, produceFile = { file })

    /** The ones done since Breu started, also when they could not be saved. */
    private val done = MutableStateFlow(emptySet<String>())

    /** The gesture to show now. Missing when the user knows them all, or when that cannot be read. */
    val next: Flow<DataResult<Gesture>> = combine(
        dataStore.data.catch {
            Log.w("Breu", "The known gestures could not be read", it)
            emit(AllKnown)
        },
        done
    ) { saved, done ->
        Gesture.entries.find { it.id !in saved.known && it.id !in done }?.let { DataResult.Ok(it) }
            ?: DataResult.Missing
    }.distinctUntilChanged()

    /** The user made the gesture or dismissed its tip, so it is never shown again. */
    fun done(gesture: Gesture) {
        if (gesture.id in done.value) return
        done.update { it + gesture.id }
        scope.launch {
            try {
                dataStore.updateData { it.copy(known = it.known + gesture.id) }
            } catch (e: IOException) {
                Log.w("Breu", "The known gestures could not be saved", e)
            }
        }
    }
}

@Serializable
private data class Tips(val known: Set<String> = emptySet())

private val AllKnown = Tips(Gesture.entries.map { it.id }.toSet())

private val TipsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object TipsSerializer : Serializer<Tips> {
    override val defaultValue = Tips()

    override suspend fun readFrom(input: InputStream): Tips = try {
        TipsJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The saved gestures are not valid", e)
        AllKnown
    }

    override suspend fun writeTo(t: Tips, output: OutputStream) =
        output.write(TipsJson.encodeToString(t).encodeToByteArray())
}
