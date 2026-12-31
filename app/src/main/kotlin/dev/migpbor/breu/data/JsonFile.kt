package dev.migpbor.breu.data

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** How most small files are written. */
internal val ChoicesJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * A small JSON [file] with choices of the user, read and written in [scope]. Create only one per file.
 *
 * A damaged file stays in its place until the next change, and is always copied before that. If the copy fails, so does
 * the change. The log never has the content of the file, which can have the names of apps.
 *
 * @param default what counts as saved while there is no file.
 * @param ifDamaged what counts as saved while the file is damaged or cannot be read.
 * @param decode throws [IllegalArgumentException] when the text is not valid.
 */
internal class JsonFile<T : Any>(
    private val file: File,
    scope: CoroutineScope,
    private val serializer: KSerializer<T>,
    private val default: T,
    private val ifDamaged: T = default,
    private val json: Json = ChoicesJson,
    private val decode: (String) -> T = { json.decodeFromString(serializer, it) }
) : SavedChoices {
    private val context = scope.coroutineContext.minusKey(Job)
    private val dataStore =
        DataStoreFactory.create(serializer = ContentSerializer(), scope = scope, produceFile = { file })

    /** What is saved and every later change. Invalid while the file is damaged or cannot be read. */
    val results: Flow<DataResult<T>> = dataStore.data
        .map { if (it.isDamaged) DataResult.Invalid else DataResult.Ok(it.value) }
        .catch {
            Log.w("Breu", "The choices in ${file.name} could not be read", it)
            emit(DataResult.Invalid)
        }

    /** The same as [results], with [ifDamaged] in the place of Invalid. */
    val values: Flow<T> = results.map { (it as? DataResult.Ok)?.value ?: ifDamaged }

    /**
     * Saves what [change] makes of the value. When it gives back the same object, nothing is saved, and a damaged file
     * stays. Returns false when it could not be saved.
     */
    suspend fun update(change: suspend (T) -> T): Boolean = try {
        dataStore.updateData { content ->
            val changed = change(content.value)
            if (changed === content.value) {
                content
            } else {
                // Again, because the copy may have failed when the file was read. The same bytes are copied only once.
                if (content.isDamaged) file.keepCorruptCopy(file.readBytes())
                Content(changed)
            }
        }
        true
    } catch (e: IOException) {
        Log.w("Breu", "The choices in ${file.name} could not be saved", e)
        false
    }

    override suspend fun saved(): DataResult<String> = withContext(context) {
        when (val result = results.first()) {
            is DataResult.Ok -> DataResult.Ok(json.encodeToString(serializer, result.value))
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }
    }

    override fun isValid(saved: String): Boolean = decoded(saved) != null

    override suspend fun replace(saved: String): Boolean = withContext(context) {
        val value = decoded(saved)
        value != null && update { value }
    }

    /** Null when [text] is not valid. */
    private fun decoded(text: String): T? = try {
        decode(text)
    } catch (_: IllegalArgumentException) {
        // Without the exception, whose text has the content.
        Log.w("Breu", "The choices for ${file.name} are not valid")
        null
    }

    private data class Content<T>(val value: T, val isDamaged: Boolean = false)

    private inner class ContentSerializer : Serializer<Content<T>> {
        override val defaultValue = Content(default)

        override suspend fun readFrom(input: InputStream): Content<T> {
            val bytes = input.readBytes()
            return decoded(bytes.decodeToString())?.let { Content(it) } ?: damaged(bytes)
        }

        private fun damaged(bytes: ByteArray): Content<T> {
            try {
                file.keepCorruptCopy(bytes)
            } catch (e: IOException) {
                // Nothing is lost yet: the next change tries again and stops if it cannot.
                Log.w("Breu", "The damaged ${file.name} could not be copied", e)
            }
            return Content(ifDamaged, isDamaged = true)
        }

        override suspend fun writeTo(t: Content<T>, output: OutputStream) =
            output.write(json.encodeToString(serializer, t.value).encodeToByteArray())
    }
}
