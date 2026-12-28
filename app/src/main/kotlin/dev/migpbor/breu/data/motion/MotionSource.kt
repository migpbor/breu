package dev.migpbor.breu.data.motion

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** How screens change. Saved by name, so a name must never change once released. */
@Serializable
enum class Motion {
    /** Pages and the search follow the finger, and other screens fade in. */
    Subtle,

    /** Every screen changes at once. */
    None
}

/**
 * How much the user wants to see move, saved in [file]. Reads and writes in [scope]. Create only one per file.
 */
class MotionSource(private val context: Context, file: File, scope: CoroutineScope) {
    private val dataStore =
        DataStoreFactory.create(serializer = MotionSerializer, scope = scope, produceFile = { file })

    /** What the user chose in Breu. */
    val chosen: Flow<Motion> = dataStore.data
        .catch {
            Log.w("Breu", "The choice about motion could not be read", it)
            emit(SavedMotion())
        }
        .map { it.motion }
        .distinctUntilChanged()

    /**
     * Whether animations are off in Android, which comes before what the user chose here. The system is only listened
     * to while someone collects.
     */
    val removedByAndroid: Flow<Boolean> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(areRemoved())
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(Settings.Global.getUriFor(SCALE), false, observer)
        trySend(areRemoved())
        awaitClose { resolver.unregisterContentObserver(observer) }
    }
        .conflate()
        .catch {
            Log.w("Breu", "The animations of Android could not be read", it)
            emit(false)
        }
        .distinctUntilChanged()

    /** Returns false when it could not be saved. */
    suspend fun choose(motion: Motion): Boolean = try {
        dataStore.updateData { it.copy(motion = motion) }
        true
    } catch (e: IOException) {
        Log.w("Breu", "The choice about motion could not be saved", e)
        false
    }

    /** "Remove animations" sets this scale to zero, and so does the one in the developer options. */
    private fun areRemoved() = Settings.Global.getFloat(context.contentResolver, SCALE, 1f) == 0f

    private companion object {
        const val SCALE = Settings.Global.ANIMATOR_DURATION_SCALE
    }
}

@Serializable
private data class SavedMotion(val motion: Motion = Motion.Subtle)

private val MotionJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

private object MotionSerializer : Serializer<SavedMotion> {
    override val defaultValue = SavedMotion()

    override suspend fun readFrom(input: InputStream): SavedMotion = try {
        MotionJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The saved choice about motion is not valid", e)
        defaultValue
    }

    override suspend fun writeTo(t: SavedMotion, output: OutputStream) =
        output.write(MotionJson.encodeToString(t).encodeToByteArray())
}
