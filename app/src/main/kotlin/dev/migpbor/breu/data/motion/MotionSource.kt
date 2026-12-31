package dev.migpbor.breu.data.motion

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import dev.migpbor.breu.data.ChoicesJson
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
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
class MotionSource(private val context: Context, file: File, scope: CoroutineScope) : SavedChoices {
    private val file = JsonFile(file, scope, SavedMotion.serializer(), default = SavedMotion(), json = MotionJson)

    /** What the user chose in Breu. */
    val chosen: Flow<Motion> = this.file.values.map { it.motion }.distinctUntilChanged()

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
    suspend fun choose(motion: Motion): Boolean = file.update { it.copy(motion = motion) }

    override suspend fun saved(): DataResult<String> = file.saved()

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = file.replace(saved)

    /** "Remove animations" sets this scale to zero, and so does the one in the developer options. */
    private fun areRemoved() = Settings.Global.getFloat(context.contentResolver, SCALE, 1f) == 0f

    private companion object {
        const val SCALE = Settings.Global.ANIMATOR_DURATION_SCALE
    }
}

@Serializable
private data class SavedMotion(val motion: Motion = Motion.Subtle)

/** A motion that this version does not know counts as the default. */
private val MotionJson = Json(ChoicesJson) {
    coerceInputValues = true
}
