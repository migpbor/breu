package dev.migpbor.breu.data.apps

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    Left,

    @SerialName("center")
    Center
}

/** What the shortcut button looks like. All but the first are quieter, and the same in every theme. */
@Serializable
enum class ButtonLook {
    @SerialName("theme")
    AsTheme,

    @SerialName("line")
    Line,

    @SerialName("dot")
    Dot,

    @SerialName("arrow")
    Arrow,

    @SerialName("ring")
    Ring,

    /** Of the app of the tap, as [Icon]. */
    @SerialName("name")
    Name,

    @SerialName("icon")
    Icon,

    @SerialName("invisible")
    Invisible;

    /** Whether a [ButtonColor] changes it. */
    val hasColor: Boolean
        get() = this != AsTheme && this != Icon && this != Invisible
}

@Serializable
enum class ButtonColor {
    /** The one of the app of the tap. */
    @SerialName("app")
    App,

    /** The color of the text, which is dark in the paper version. */
    @SerialName("white")
    White,

    @SerialName("gray")
    Gray
}

/** From the side of the screen where the button is. */
@Serializable
enum class ButtonDistance {
    @SerialName("near")
    Near,

    @SerialName("theme")
    AsTheme,

    @SerialName("far")
    Far
}

@Serializable
enum class ButtonSize {
    @SerialName("smaller")
    Smaller,

    @SerialName("theme")
    AsTheme,

    @SerialName("larger")
    Larger
}

/** How the shortcut button is drawn. It changes nothing that the button does. */
@Serializable
data class ButtonStyle(
    val look: ButtonLook = ButtonLook.AsTheme,
    val color: ButtonColor = ButtonColor.White,
    val distance: ButtonDistance = ButtonDistance.AsTheme,
    val size: ButtonSize = ButtonSize.AsTheme
)

enum class ButtonGesture { Tap, SwipeUp }

/** The button beside the page marks or the tabs. */
data class ShortcutButton(
    val side: ButtonSide = ButtonSide.Off,
    val tap: QuickAction = QuickAction.Nothing,
    val swipeUp: QuickAction = QuickAction.Nothing,
    val style: ButtonStyle = ButtonStyle()
) {
    /** The size of the button below the pages, or null while it is off. */
    val sizeOnPage: ButtonSize?
        get() = style.size.takeIf { side != ButtonSide.Off }

    fun actionOf(gesture: ButtonGesture): QuickAction = when (gesture) {
        ButtonGesture.Tap -> tap
        ButtonGesture.SwipeUp -> swipeUp
    }
}

/**
 * Where the shortcut button is and what it does, saved in [file]. An app that is gone stays saved, because it comes
 * back after an update or when it is enabled again. Reads and writes in [scope]. Create only one per file.
 */
class ShortcutButtonSource(private val apps: AppsSource, file: File, scope: CoroutineScope) : SavedChoices {
    private val file = JsonFile(file, scope, SavedButton.serializer(), default = SavedButton())

    /**
     * Does not wait for the app list: until it is read, or when it cannot be, the chosen apps count as installed.
     * Reads it only while the button is on and opens an app.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val button: Flow<ShortcutButton> = this.file.values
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
    suspend fun setSide(side: ButtonSide): Boolean = file.update { it.copy(side = side) }

    /** Returns false when it could not be saved. */
    suspend fun setStyle(change: (ButtonStyle) -> ButtonStyle): Boolean =
        file.update { it.copy(style = change(it.style)) }

    /** Returns false when it could not be saved. An app that is gone cannot be chosen, so it changes nothing. */
    suspend fun setAction(gesture: ButtonGesture, action: QuickAction): Boolean {
        val saved = when (action) {
            QuickAction.Nothing -> SavedAction.Nothing
            QuickAction.Search -> SavedAction.Search
            QuickAction.Settings -> SavedAction.Settings
            is QuickAction.OpenApp -> SavedAction.OpenApp((action.app ?: return true).pin, action.name)
        }
        return file.update {
            when (gesture) {
                ButtonGesture.Tap -> it.copy(tap = saved)
                ButtonGesture.SwipeUp -> it.copy(swipeUp = saved)
            }
        }
    }

    override suspend fun saved(): DataResult<String> = file.saved()

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = file.replace(saved)
}

/** Null when the list could not be read, so nothing is known about any app. */
private fun DataResult<List<App>>.entries(): InstalledEntries? = when (this) {
    is DataResult.Ok -> InstalledEntries(value)
    DataResult.Missing -> InstalledEntries(emptyList())
    DataResult.Invalid -> null
}

/** A file without a style stays as it is until the user chooses one. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
private data class SavedButton(
    val side: ButtonSide = ButtonSide.Off,
    val tap: SavedAction = SavedAction.Nothing,
    @SerialName("swipe_up") val swipeUp: SavedAction = SavedAction.Nothing,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val style: ButtonStyle = ButtonStyle()
) {
    fun shown(installed: InstalledEntries?) =
        ShortcutButton(side, tap.shown(installed), swipeUp.shown(installed), style)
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
