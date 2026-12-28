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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the user chose for a gesture to do. */
sealed interface QuickAction {
    data object Nothing : QuickAction

    data object Search : QuickAction

    /** The settings of Breu. */
    data object Settings : QuickAction

    /**
     * @param name what the app is called, or was when the user chose it.
     * @param app null when it is no longer on the phone, so there is nothing to open.
     */
    data class OpenApp(val name: String, val app: App?) : QuickAction {
        constructor(app: App) : this(app.label, app)
    }
}

/** Where the shortcut button is. The same side in every language. The names in the file must never change. */
@Serializable
enum class ButtonSide {
    @SerialName("off")
    Off,

    @SerialName("right")
    Right,

    @SerialName("left")
    Left
}

enum class ButtonGesture { Tap, SwipeUp }

/** The button beside the page marks or the tabs. */
data class ShortcutButton(
    val side: ButtonSide = ButtonSide.Off,
    val tap: QuickAction = QuickAction.Nothing,
    val swipeUp: QuickAction = QuickAction.Nothing
) {
    fun actionOf(gesture: ButtonGesture): QuickAction = when (gesture) {
        ButtonGesture.Tap -> tap
        ButtonGesture.SwipeUp -> swipeUp
    }
}

/**
 * Where the shortcut button is and what it does, saved in [file]. An app that is gone stays saved, because it comes
 * back after an update or when it is enabled again. Reads and writes in [scope]. Create only one per file.
 */
class ShortcutButtonSource(private val apps: AppsSource, file: File, scope: CoroutineScope) {
    private val dataStore =
        DataStoreFactory.create(serializer = ButtonSerializer, scope = scope, produceFile = { file })

    /**
     * Does not wait for the app list: until it is read, or when it cannot be, the chosen apps count as installed.
     * Reads it only while the button is on and opens an app.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val button: Flow<ShortcutButton> = dataStore.data
        .catch {
            Log.w("Breu", "The shortcut button could not be read", it)
            emit(SavedButton())
        }
        .flatMapLatest { saved ->
            val opensApp = saved.tap is SavedAction.OpenApp || saved.swipeUp is SavedAction.OpenApp
            if (saved.side == ButtonSide.Off || !opensApp) {
                flowOf(saved.shown(null))
            } else {
                apps.apps.map { saved.shown(it.entries()) }.onStart { emit(saved.shown(null)) }
            }
        }
        .distinctUntilChanged()
        .flowOn(scope.coroutineContext.minusKey(Job))

    /** Turning the button off keeps its actions. Returns false when it could not be saved. */
    suspend fun setSide(side: ButtonSide): Boolean = save { it.copy(side = side) }

    /** Returns false when it could not be saved. An app that is gone cannot be chosen, so it changes nothing. */
    suspend fun setAction(gesture: ButtonGesture, action: QuickAction): Boolean {
        val saved = when (action) {
            QuickAction.Nothing -> SavedAction.Nothing
            QuickAction.Search -> SavedAction.Search
            QuickAction.Settings -> SavedAction.Settings
            is QuickAction.OpenApp -> SavedAction.OpenApp((action.app ?: return true).pin, action.name)
        }
        return save {
            when (gesture) {
                ButtonGesture.Tap -> it.copy(tap = saved)
                ButtonGesture.SwipeUp -> it.copy(swipeUp = saved)
            }
        }
    }

    private suspend fun save(change: (SavedButton) -> SavedButton): Boolean = try {
        dataStore.updateData(change)
        true
    } catch (e: IOException) {
        Log.w("Breu", "The shortcut button could not be saved", e)
        false
    }
}

/** Null when the list could not be read, so nothing is known about any app. */
private fun DataResult<List<App>>.entries(): InstalledEntries? = when (this) {
    is DataResult.Ok -> InstalledEntries(value)
    DataResult.Missing -> InstalledEntries(emptyList())
    DataResult.Invalid -> null
}

@Serializable
private data class SavedButton(
    val side: ButtonSide = ButtonSide.Off,
    val tap: SavedAction = SavedAction.Nothing,
    @SerialName("swipe_up") val swipeUp: SavedAction = SavedAction.Nothing
) {
    fun shown(installed: InstalledEntries?) = ShortcutButton(side, tap.shown(installed), swipeUp.shown(installed))
}

/** The names in the file must never change. */
@Serializable
private sealed interface SavedAction {
    fun shown(installed: InstalledEntries?): QuickAction

    @Serializable
    @SerialName("nothing")
    data object Nothing : SavedAction {
        override fun shown(installed: InstalledEntries?) = QuickAction.Nothing
    }

    @Serializable
    @SerialName("search")
    data object Search : SavedAction {
        override fun shown(installed: InstalledEntries?) = QuickAction.Search
    }

    @Serializable
    @SerialName("settings")
    data object Settings : SavedAction {
        override fun shown(installed: InstalledEntries?) = QuickAction.Settings
    }

    @Serializable
    @SerialName("app")
    data class OpenApp(val pin: Pin, val name: String) : SavedAction {
        override fun shown(installed: InstalledEntries?): QuickAction {
            val app = if (installed == null) {
                App(pin.packageName, pin.activityName, name)
            } else {
                installed.entryOf(pin)
            }
            return QuickAction.OpenApp(app?.label ?: name, app)
        }
    }
}

private val ButtonJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object ButtonSerializer : Serializer<SavedButton> {
    override val defaultValue = SavedButton()

    override suspend fun readFrom(input: InputStream): SavedButton = try {
        ButtonJson.decodeFromString(input.readBytes().decodeToString())
    } catch (_: IllegalArgumentException) {
        // Without the exception, whose text has the names of the apps.
        Log.w("Breu", "The saved shortcut button is not valid")
        defaultValue
    }

    override suspend fun writeTo(t: SavedButton, output: OutputStream) =
        output.write(ButtonJson.encodeToString(t).encodeToByteArray())
}
