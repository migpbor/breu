package dev.migpbor.breu.data.koreader

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import android.util.LruCache
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.books.FileVersion
import dev.migpbor.breu.data.books.versionOf
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Reads Lua files and keeps in memory what [parse] takes from each, also that it is damaged. A file is only opened again
 * after its size or date changes.
 */
internal class LuaFileCache<T>(
    private val resolver: ContentResolver,
    private val parse: (LuaData.Table) -> DataResult<T>
) {
    private class Entry<T>(val version: FileVersion, val result: DataResult<T>)

    private val memory = LruCache<Uri, Entry<T>>(MAX_FILES)

    /** Missing when there is no such file. Invalid when it cannot be opened or is damaged. */
    fun read(uri: Uri): DataResult<T> = try {
        val version = resolver.versionOf(uri)
        val known = memory.get(uri)
        when {
            version == null -> DataResult.Missing
            known != null && known.version == version -> known.result
            else -> open(uri).also { if (version.isKnown) memory.put(uri, Entry(version, it)) }
        }
    } catch (e: FileNotFoundException) {
        Log.w("Breu", "A file of KOReader is gone", e)
        DataResult.Missing
    } catch (e: IOException) {
        Log.w("Breu", "A file of KOReader could not be read", e)
        DataResult.Invalid
    } catch (e: RuntimeException) {
        // Access was removed, or the app that owns the file failed.
        Log.w("Breu", "A file of KOReader could not be opened", e)
        DataResult.Invalid
    }

    private fun open(uri: Uri): DataResult<T> =
        when (val table = resolver.openInputStream(uri)?.use(::readLua) ?: DataResult.Invalid) {
            is DataResult.Ok -> parse(table.value)
            DataResult.Missing -> DataResult.Missing
            DataResult.Invalid -> DataResult.Invalid
        }

    private companion object {
        /** More than the current and recent books. */
        const val MAX_FILES = 20
    }
}
