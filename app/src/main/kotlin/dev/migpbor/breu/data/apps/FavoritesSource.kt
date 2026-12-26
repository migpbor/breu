package dev.migpbor.breu.data.apps

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.keepCorruptCopy
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** The apps the user pinned, saved as JSON in [file], which is read and written in [scope]. Create only one per file. */
class FavoritesSource(private val apps: AppsSource, file: File, private val scope: CoroutineScope) {
    private val dataStore =
        DataStoreFactory.create(serializer = FavoritesSerializer(file), scope = scope, produceFile = { file })

    private val pins: Flow<DataResult<List<Pin>>> =
        dataStore.data
            .map<Favorites, DataResult<List<Pin>>> { if (it.damaged) DataResult.Invalid else DataResult.Ok(it.pins) }
            .catch {
                Log.w("Breu", "The favorites could not be read", it)
                emit(DataResult.Invalid)
            }

    private val mutableFailedToggle = MutableStateFlow<Job?>(null)

    /** What the last [toggle] returned if it could not be saved, or null if it was saved. */
    val failedToggle: StateFlow<Job?> = mutableFailedToggle.asStateFlow()

    /**
     * The pinned apps, the first pinned first. An app that is not installed is left out but keeps its place, so it is
     * back after a reinstall. Missing when there is none to show. Invalid when the file is damaged, until the next pin.
     */
    val favorites: Flow<DataResult<List<App>>> = combine(apps.apps, pins) { apps, pins ->
        when {
            apps is DataResult.Ok && pins is DataResult.Ok -> {
                val pinned = pins.value.shownIn(InstalledEntries(apps.value))
                if (pinned.isEmpty()) DataResult.Missing else DataResult.Ok(pinned)
            }

            apps is DataResult.Invalid || pins is DataResult.Invalid -> DataResult.Invalid

            else -> DataResult.Missing
        }
    }

    /**
     * Pins [app] after the others, or unpins it. Finishes even if the screen that asked for it is gone. If it cannot be
     * saved, it shows up in [failedToggle].
     */
    fun toggle(app: App): Job = scope.launch {
        try {
            dataStore.updateData { saved ->
                val installed = InstalledEntries((apps.apps.first() as? DataResult.Ok)?.value.orEmpty())
                // Every pin that shows as this app goes, so that none of them brings it back.
                val others = saved.pins.filterNot { it == app.pin || installed.entryOf(it)?.pin == app.pin }
                Favorites(pins = if (others.size < saved.pins.size) others else saved.pins + app.pin)
            }
            mutableFailedToggle.value = null
        } catch (e: IOException) {
            Log.w("Breu", "The favorites could not be saved", e)
            mutableFailedToggle.value = coroutineContext.job
        }
    }
}

@Serializable
private data class Favorites(
    val pins: List<Pin> = emptyList(),
    /** Whether the file is not valid. It stays as it is until the next pin replaces it. */
    @Transient val damaged: Boolean = false
)

/** What identifies an app across updates and renames. */
@Serializable
private data class Pin(val packageName: String, val activityName: String)

private val App.pin
    get() = Pin(packageName, activityName)

/** Finds which entry of the app list a pin stands for. */
private class InstalledEntries(apps: List<App>) {
    private val byPin = apps.associateBy { it.pin }
    private val byPackage = apps.groupBy { it.packageName }

    /**
     * The exact entry. When it is gone, as after the user picks an alternative icon, the only entry of the same app, or
     * null if it has several.
     */
    fun entryOf(pin: Pin): App? = byPin[pin] ?: byPackage[pin.packageName]?.singleOrNull()
}

/** Each entry once. One that is pinned itself keeps its own place, whatever older pins also stand for it. */
private fun List<Pin>.shownIn(installed: InstalledEntries): List<App> {
    val pinned = toSet()
    return mapNotNull { pin -> installed.entryOf(pin)?.takeIf { it.pin == pin || it.pin !in pinned } }.distinct()
}

private val FavoritesJson = Json { ignoreUnknownKeys = true }

private class FavoritesSerializer(private val file: File) : Serializer<Favorites> {
    override val defaultValue = Favorites()

    /** A file that is not valid is copied and counts as empty, so the user can pin again. */
    override suspend fun readFrom(input: InputStream): Favorites {
        val content = input.readBytes()
        return try {
            FavoritesJson.decodeFromString(content.decodeToString())
        } catch (e: IllegalArgumentException) {
            Log.w("Breu", "The saved favorites are not valid", e)
            file.keepCorruptCopy(content)
            Favorites(damaged = true)
        }
    }

    override suspend fun writeTo(t: Favorites, output: OutputStream) =
        output.write(FavoritesJson.encodeToString(t).encodeToByteArray())
}
