package dev.migpbor.breu.data.focus

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.InstalledEntries
import dev.migpbor.breu.data.apps.Pin
import dev.migpbor.breu.data.apps.pin
import dev.migpbor.breu.data.koreader.KOREADER_PACKAGE
import dev.migpbor.breu.platform.DefaultApps
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What focus does with an app. An app is in one of them at most. */
enum class FocusGroup {
    /** Stays visible in focus mode. */
    Essential,

    /** Opens after a pause. */
    Paused
}

/** How long an app of [FocusGroup.Paused] waits before it can be opened. */
enum class PauseLength(val seconds: Int) {
    Short(5),
    Medium(10),
    Long(20)
}

/**
 * The installed apps of each [FocusGroup], in the order of the app list.
 *
 * @param always the ones of [essential] that cannot leave it: the phone app and the settings of Android.
 * @param pause the same for every app of [paused].
 * @param isDamaged whether the choices of the user could not be read, so that these are the ones of a new install.
 */
data class FocusGroups(
    val essential: List<App>,
    val paused: List<App>,
    val always: List<App>,
    val pause: PauseLength = PauseLength.Medium,
    val isDamaged: Boolean = false
)

/**
 * Which apps are essential, which ones open after a pause and how long it is, saved in [file]. KOReader and the apps of this phone for
 * calls, messages and settings are essential until the user says otherwise. They are never written to the file, so
 * another default app takes the place of the one before, and so does the one of another phone after an import.
 *
 * An app that is gone stays in the file, because it may come back. Reads and writes in [scope]. Create only one per file.
 */
class FocusSource(private val apps: AppsSource, private val defaults: DefaultApps, file: File, scope: CoroutineScope) :
    SavedChoices {
    private val file = JsonFile(file, scope, SavedFocus.serializer(), default = SavedFocus())
    private val background = scope.coroutineContext.minusKey(Job)

    /** Invalid when the app list cannot be read. A damaged file is replaced by the next change. */
    val groups: Flow<DataResult<FocusGroups>> = combine(apps.apps, this.file.results) { installed, saved ->
        if (installed is DataResult.Invalid) {
            DataResult.Invalid
        } else {
            val focus = (saved as? DataResult.Ok)?.value
            val list = (installed as? DataResult.Ok)?.value.orEmpty()
            DataResult.Ok((focus ?: SavedFocus()).groupsOf(list, isDamaged = focus == null))
        }
    }.distinctUntilChanged().flowOn(background)

    /**
     * Puts [app] in [group], out of the other one, or in none with null. An app that is always essential stays. Returns
     * false when it could not be saved.
     */
    suspend fun mark(app: App, group: FocusGroup?): Boolean = withContext(background) {
        if (app.packageName in alwaysEssential()) return@withContext true
        val installed = InstalledEntries((apps.apps.first() as? DataResult.Ok)?.value.orEmpty())
        val mark = when (group) {
            FocusGroup.Essential -> Mark.Essential

            FocusGroup.Paused -> Mark.Paused

            // The others are in no group without a mark.
            null -> Mark.None.takeIf { app.packageName in essentialAtFirst() }
        }
        file.update { saved ->
            // Also an older mark that stands for this app, which would come back otherwise.
            val others = saved.marks.filterNot { it.app == app.pin || installed.entryOf(it.app)?.pin == app.pin }
            val marks = others + listOfNotNull(mark?.let { MarkedApp(app.pin, it) })
            if (marks == saved.marks) saved else saved.copy(marks = marks)
        }
    }

    /** Returns false when it could not be saved. */
    suspend fun choosePause(pause: PauseLength): Boolean =
        file.update { if (it.pause == pause) it else it.copy(pauseSeconds = pause.seconds) }

    /**
     * How long [app] waits before it opens, or null when it opens at once, as every app does while the file is damaged.
     * It is in the group that [groups] shows, but the app list is read only when no mark has its exact entry.
     */
    suspend fun pauseBefore(app: App): PauseLength? = withContext(background) {
        val saved = (file.results.first() as? DataResult.Ok)?.value ?: return@withContext null
        val marks = saved.marks.filter { it.app.packageName == app.packageName }
        if (marks.none { it.mark == Mark.Paused } || app.packageName in alwaysEssential()) return@withContext null
        val marked = marks.findLast { it.app == app.pin } ?: run {
            val installed = InstalledEntries((apps.apps.first() as? DataResult.Ok)?.value.orEmpty())
            marks.findLast { installed.entryOf(it.app)?.pin == app.pin }
        }
        saved.pause.takeIf { marked?.mark == Mark.Paused }
    }

    private fun SavedFocus.groupsOf(installed: List<App>, isDamaged: Boolean): FocusGroups {
        val always = alwaysEssential()
        val atFirst = essentialAtFirst()
        val entries = InstalledEntries(installed)
        // The mark of the exact entry comes last, so it wins over one that only stands for it.
        val marked = marks.mapNotNull { mark -> entries.entryOf(mark.app)?.let { it.pin to mark } }
            .sortedBy { (pin, mark) -> pin == mark.app }
            .associate { (pin, mark) -> pin to mark.mark }

        fun markOf(app: App): Mark = when {
            app.packageName in always -> Mark.Essential
            else -> marked[app.pin] ?: if (app.packageName in atFirst) Mark.Essential else Mark.None
        }
        return FocusGroups(
            essential = installed.filter { markOf(it) == Mark.Essential },
            paused = installed.filter { markOf(it) == Mark.Paused },
            always = installed.filter { it.packageName in always },
            pause = pause,
            isDamaged = isDamaged
        )
    }

    private fun alwaysEssential(): Set<String> = setOfNotNull(defaults.phone(), defaults.settings())

    /** The ones that the user can change. */
    private fun essentialAtFirst(): Set<String> = setOfNotNull(KOREADER_PACKAGE, defaults.messages())

    override suspend fun saved(): DataResult<String> = file.saved()

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = file.replace(saved)
}

/** @param pauseSeconds is only in the file once the user chose another one. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
private data class SavedFocus(
    val marks: List<MarkedApp> = emptyList(),
    @SerialName("pause_seconds")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val pauseSeconds: Int = PauseLength.Medium.seconds
) {
    /** One that this version does not know counts as the default. */
    val pause
        get() = PauseLength.entries.find { it.seconds == pauseSeconds } ?: PauseLength.Medium
}

@Serializable
private data class MarkedApp(val app: Pin, val mark: Mark)

/** The names in the file must never change. */
@Serializable
private enum class Mark {
    @SerialName("essential")
    Essential,

    @SerialName("paused")
    Paused,

    /** For an app that is essential without a mark. */
    @SerialName("none")
    None
}
