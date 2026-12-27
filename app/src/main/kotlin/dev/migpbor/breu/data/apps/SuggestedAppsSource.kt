package dev.migpbor.breu.data.apps

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the search offers before the user types. Saves in [file] only which apps were opened from it, never what was
 * typed, and nothing at all while it is off. Reads and writes in [scope]. Create only one per file.
 */
class SuggestedAppsSource(private val apps: AppsSource, file: File, private val scope: CoroutineScope) {
    private val dataStore =
        DataStoreFactory.create(serializer = SuggestionsSerializer, scope = scope, produceFile = { file })

    private val saved: Flow<Suggestions> = dataStore.data.catch {
        Log.w("Breu", "The suggested apps could not be read", it)
        emit(Unreadable)
    }

    /** Whether the user wants suggestions. */
    val enabled: Flow<Boolean> = saved.map { it.enabled }.distinctUntilChanged()

    /** Up to [COUNT] apps: the last opened from the search, then the last installed. Missing when there is none to show. */
    val suggestions: Flow<DataResult<List<App>>> = combine(apps.apps, saved) { installed, saved ->
        when {
            !saved.enabled -> DataResult.Missing

            installed is DataResult.Ok -> {
                val opened = saved.opened.shownIn(InstalledEntries(installed.value))
                val newest = if (opened.size <
                    COUNT
                ) {
                    apps.newestFirst(installed.value - opened.toSet())
                } else {
                    emptyList()
                }
                val suggested = (opened + newest).take(COUNT)
                if (suggested.isEmpty()) DataResult.Missing else DataResult.Ok(suggested)
            }

            else -> installed
        }
    }.flowOn(scope.coroutineContext.minusKey(Job))

    /** Puts [app] first the next time. Finishes even if the screen that asked for it is gone. */
    fun onOpened(app: App): Job = scope.launch {
        try {
            dataStore.updateData { saved ->
                val opened = (listOf(app.pin) + (saved.opened - app.pin)).take(COUNT)
                if (saved.enabled) saved.copy(opened = opened) else saved
            }
        } catch (e: IOException) {
            Log.w("Breu", "The suggested apps could not be saved", e)
        }
    }

    /** Turning it off also forgets the apps. Returns false when it could not be saved. */
    suspend fun setEnabled(enabled: Boolean): Boolean = try {
        dataStore.updateData { if (it.enabled == enabled) it else Suggestions(enabled) }
        true
    } catch (e: IOException) {
        Log.w("Breu", "The choice about suggested apps could not be saved", e)
        false
    }

    companion object {
        const val COUNT = 5
    }
}

/** @param opened the last opened first. */
@Serializable
private data class Suggestions(val enabled: Boolean = true, val opened: List<Pin> = emptyList())

/** Off, because the user may have turned it off. */
private val Unreadable = Suggestions(enabled = false)

private val SuggestionsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object SuggestionsSerializer : Serializer<Suggestions> {
    override val defaultValue = Suggestions()

    override suspend fun readFrom(input: InputStream): Suggestions = try {
        SuggestionsJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The saved suggested apps are not valid", e)
        Unreadable
    }

    override suspend fun writeTo(t: Suggestions, output: OutputStream) =
        output.write(SuggestionsJson.encodeToString(t).encodeToByteArray())
}
