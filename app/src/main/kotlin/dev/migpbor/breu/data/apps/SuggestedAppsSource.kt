package dev.migpbor.breu.data.apps

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.log2
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
 * What the search offers before the user types: the apps that are opened most often and most recently from Breu, without
 * the [favorites], which are already at hand. Saves in [file] only which apps were opened and how much, never what was
 * typed, and nothing at all while it is off. Reads and writes in [scope]. Create only one per file.
 *
 * @param now the time in milliseconds.
 */
class SuggestedAppsSource(
    apps: AppsSource,
    favorites: FavoritesSource,
    file: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val dataStore =
        DataStoreFactory.create(serializer = SuggestionsSerializer, scope = scope, produceFile = { file })

    private val saved: Flow<Suggestions> = dataStore.data.catch {
        Log.w("Breu", "The suggested apps could not be read", it)
        emit(Unreadable)
    }

    /** Whether the user wants suggestions. */
    val enabled: Flow<Boolean> = saved.map { it.enabled }.distinctUntilChanged()

    /**
     * Up to [COUNT] apps, the most used first, and a new list only when it changes. Missing when there is none to show,
     * as before any was opened.
     */
    val suggestions: Flow<DataResult<List<App>>> =
        combine(apps.apps, favorites.favorites, saved) { installed, favorites, saved ->
            when {
                !saved.enabled -> DataResult.Missing

                installed is DataResult.Ok -> {
                    val pinned = (favorites as? DataResult.Ok)?.value.orEmpty().map { it.pin }.toSet()
                    val suggested = saved.used
                        .sortedByDescending { it.rank }
                        .map { it.app }
                        .shownIn(InstalledEntries(installed.value))
                        .filter { it.pin !in pinned }
                        .take(COUNT)
                    if (suggested.isEmpty()) DataResult.Missing else DataResult.Ok(suggested)
                }

                else -> installed
            }
        }
            // The favorites follow the apps too, so one change of the apps gets here twice.
            .distinctUntilChanged()
            .flowOn(scope.coroutineContext.minusKey(Job))

    init {
        // Listens from now on, not when the scope gets to it, so that no opening is lost.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { apps.opened.collect { onOpened(it) } }
    }

    /** Counts that [app] was opened now. Finishes even if the screen that opened it is gone. */
    internal fun onOpened(app: App): Job = scope.launch {
        try {
            dataStore.updateData { saved -> if (saved.enabled) saved.counting(app.pin, now()) else saved }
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

/** More than are shown, because some are favorites, and an app that is opened more and more needs its count. */
private const val KEPT = 30

/** A week, in milliseconds. */
private const val HALF_LIFE = 7 * 24 * 60 * 60 * 1000.0

/** Files from before the apps were counted have a list called "opened" instead, which is left out. */
@Serializable
private data class Suggestions(val enabled: Boolean = true, val used: List<Usage> = emptyList()) {
    /** Only the [KEPT] most used stay, and always the one that was just opened, or a new app would never get in. */
    fun counting(app: Pin, now: Long): Suggestions {
        // The clock of the phone may have been ahead, and those apps would stay first until it gets there.
        val before = used.map { if (it.lastOpened > now) it.copy(lastOpened = now) else it }
        val (same, others) = before.partition { it.app == app }
        val opened = Usage(app, score = 1 + same.sumOf { it.scoreAt(now) }, lastOpened = now)
        return copy(used = listOf(opened) + others.sortedByDescending { it.rank }.take(KEPT - 1))
    }
}

/** @param score one for each time the app was opened, which is worth half after each [HALF_LIFE], as it was at [lastOpened]. */
@Serializable
private data class Usage(val app: Pin, val score: Double, val lastOpened: Long) {
    /** Puts apps in the order of their scores at any same time, because all of them fade alike. */
    val rank: Double
        get() = log2(score) + lastOpened / HALF_LIFE

    fun scoreAt(time: Long): Double = score * 2.0.pow((lastOpened - time) / HALF_LIFE)
}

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
    } catch (_: IllegalArgumentException) {
        // Without the exception, whose text has the names of the apps.
        Log.w("Breu", "The saved suggested apps are not valid")
        Unreadable
    }

    override suspend fun writeTo(t: Suggestions, output: OutputStream) =
        output.write(SuggestionsJson.encodeToString(t).encodeToByteArray())
}
