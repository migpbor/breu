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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The apps the user pinned, saved as JSON in [file]. Create only one per file. */
class FavoritesSource(
    apps: AppsSource,
    file: File,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
) {
    private val dataStore =
        DataStoreFactory.create(serializer = FavoritesSerializer, scope = scope, produceFile = { file })

    private val pins: Flow<DataResult<List<Pin>>> =
        dataStore.data
            .map<Favorites, DataResult<List<Pin>>> { DataResult.Ok(it.pins) }
            .catch {
                Log.w("Breu", "The favorites could not be read", it)
                emit(DataResult.Invalid)
            }

    /**
     * The pinned apps, the first pinned first. An app that is not installed is left out but keeps its place, so it is
     * back after a reinstall. Missing when there is none to show.
     */
    val favorites: Flow<DataResult<List<App>>> = combine(apps.apps, pins) { apps, pins ->
        when {
            apps is DataResult.Ok && pins is DataResult.Ok -> {
                val installed = apps.value.associateBy { it.pin }
                val pinned = pins.value.mapNotNull { installed[it] }
                if (pinned.isEmpty()) DataResult.Missing else DataResult.Ok(pinned)
            }

            apps is DataResult.Invalid || pins is DataResult.Invalid -> DataResult.Invalid

            else -> DataResult.Missing
        }
    }

    /** Pins [app] after the others, or unpins it. Finishes even if the screen that asked for it is gone. */
    fun toggle(app: App): Job = scope.launch {
        try {
            dataStore.updateData { saved ->
                saved.copy(pins = if (app.pin in saved.pins) saved.pins - app.pin else saved.pins + app.pin)
            }
        } catch (e: IOException) {
            Log.w("Breu", "The favorites could not be saved", e)
        }
    }
}

@Serializable
private data class Favorites(val pins: List<Pin> = emptyList())

/** What identifies an app across updates and renames. */
@Serializable
private data class Pin(val packageName: String, val activityName: String)

private val App.pin
    get() = Pin(packageName, activityName)

private val FavoritesJson = Json { ignoreUnknownKeys = true }

private object FavoritesSerializer : Serializer<Favorites> {
    override val defaultValue = Favorites()

    /** A file that is not valid counts as empty, so the user can pin again. The next change replaces it. */
    override suspend fun readFrom(input: InputStream): Favorites = try {
        FavoritesJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The saved favorites are not valid", e)
        defaultValue
    }

    override suspend fun writeTo(t: Favorites, output: OutputStream) =
        output.write(FavoritesJson.encodeToString(t).encodeToByteArray())
}
