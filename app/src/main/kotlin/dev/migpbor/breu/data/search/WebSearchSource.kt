package dev.migpbor.breu.data.search

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Hands a text to the app that searches the web on this phone. Breu itself never uses the network for it. Saves in
 * [file] only whether the user wants this, never a text. Reads and writes in [scope]. Create only one per file.
 */
class WebSearchSource(private val context: Context, file: File, scope: CoroutineScope) {
    private val dataStore =
        DataStoreFactory.create(serializer = WebSearchSerializer, scope = scope, produceFile = { file })

    /** Whether the user wants to search the web. Off until they turn it on. */
    val enabled: Flow<Boolean> = dataStore.data
        .catch {
            Log.w("Breu", "The choice about web search could not be read", it)
            emit(WebSearch())
        }
        .map { it.enabled }
        .distinctUntilChanged()

    /** Whether an app can do it. Looks once for each collector, so again on every return to Breu. */
    val available: Flow<Boolean> =
        flow { emit(findSearch() != null) }.flowOn(scope.coroutineContext.minusKey(Job))

    /** Whether to offer it: the user wants it and an app can do it. */
    val offered: Flow<Boolean> = combine(enabled, available) { enabled, available -> enabled && available }

    /** Returns false when it could not be saved. */
    suspend fun setEnabled(enabled: Boolean): Boolean = try {
        dataStore.updateData { it.copy(enabled = enabled) }
        true
    } catch (e: IOException) {
        Log.w("Breu", "The choice about web search could not be saved", e)
        false
    }

    /** Opens the results for [text] in the other app. Missing when no app can do it any more. */
    fun search(text: String): DataResult<Unit> {
        val intent = findSearch() ?: return DataResult.Missing
        return try {
            context.startActivity(intent.putExtra(SearchManager.QUERY, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            DataResult.Ok(Unit)
        } catch (e: RuntimeException) {
            // The app is gone or does not let others open it, or the text is too long for an intent.
            Log.w("Breu", "The web search could not be opened", e)
            DataResult.Invalid
        }
    }

    /**
     * What starts a web search, still without the text. The app that the user chose for web searches comes first, then the
     * default browser. When neither is set or can search, Android asks which app to use. Null when there is none.
     */
    private fun findSearch(): Intent? = try {
        val packages = context.packageManager
        val search = Intent(Intent.ACTION_WEB_SEARCH)
        val able = packages.queryIntentActivities(search, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
        // With no default, Android answers with its own screen that asks, which is not one of the apps.
        val default = packages.defaultFor(search).takeIf { it in able }
            ?: packages.defaultFor(AnyWebPage).takeIf { it in able }
        if (able.isEmpty()) null else search.setPackage(default)
    } catch (e: RuntimeException) {
        Log.w("Breu", "The apps that search the web could not be read", e)
        null
    }

    private fun PackageManager.defaultFor(intent: Intent): String? =
        resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
}

/** Has no site, so that only browsers match and not the apps that open the links of one site. */
private val AnyWebPage =
    Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE)

@Serializable
private data class WebSearch(val enabled: Boolean = false)

private val WebSearchJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object WebSearchSerializer : Serializer<WebSearch> {
    override val defaultValue = WebSearch()

    override suspend fun readFrom(input: InputStream): WebSearch = try {
        WebSearchJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: IllegalArgumentException) {
        Log.w("Breu", "The saved choice about web search is not valid", e)
        defaultValue
    }

    override suspend fun writeTo(t: WebSearch, output: OutputStream) =
        output.write(WebSearchJson.encodeToString(t).encodeToByteArray())
}
