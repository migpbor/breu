package dev.migpbor.breu.data.apps

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import dev.migpbor.breu.data.SavedChoices
import java.io.File
import kotlin.math.log2
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * What the search offers before the user types: the apps that are opened most often and most recently from Breu, without
 * the [favorites], which are already at hand. Saves in [file] only which apps were opened and how much, never what was
 * typed, and nothing at all while it is off. Reads and writes in [scope]. Create only one per file.
 *
 * @param now the time in milliseconds.
 */
class SuggestedAppsSource(
    apps: AppsSource,
    favorites: FavoritesSource,
    file: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis
) : SavedChoices {
    private val file =
        JsonFile(file, scope, Suggestions.serializer(), default = Suggestions(), ifDamaged = Unreadable)

    /** Whether the user wants suggestions. */
    val enabled: Flow<Boolean> = this.file.values.map { it.enabled }.distinctUntilChanged()

    /**
     * Up to [COUNT] apps, the most used first, and a new list only when it changes. Missing when there is none to show,
     * as before any was opened.
     */
    val suggestions: Flow<DataResult<List<App>>> =
        combine(apps.apps, favorites.favorites, this.file.values) { installed, favorites, saved ->
            when {
                !saved.enabled -> DataResult.Missing

                installed is DataResult.Ok -> {
                    val pinned = (favorites as? DataResult.Ok)?.value.orEmpty().map { it.pin }.toSet()
                    val suggested = saved.byUse()
                        .shownIn(InstalledEntries(installed.value))
                        .filter { it.pin !in pinned }
                        .take(COUNT)
                    if (suggested.isEmpty()) DataResult.Missing else DataResult.Ok(suggested)
                }

                else -> installed
            }
        }
            // The favorites follow the apps too, so one change of the apps gets here twice.
            .distinctUntilChanged()
            .flowOn(scope.coroutineContext.minusKey(Job))

    /**
     * Every installed app that is counted, also the favorites, the most used first. Empty when there is none, and while
     * suggestions are off or cannot be read.
     */
    val mostUsed: Flow<List<App>> =
        combine(apps.apps, this.file.values) { installed, saved ->
            if (saved.enabled && installed is DataResult.Ok) {
                saved.byUse().shownIn(InstalledEntries(installed.value))
            } else {
                emptyList()
            }
        }
            .distinctUntilChanged()
            .flowOn(scope.coroutineContext.minusKey(Job))

    init {
        // Listens from now on, not when the scope gets to it, so that no opening is lost.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { apps.opened.collect { onOpened(it) } }
    }

    /** Counts that [app] was opened now. Finishes even if the screen that opened it is gone. */
    internal fun onOpened(app: App): Job = scope.launch {
        file.update { saved -> if (saved.enabled) saved.counting(app.pin, now()) else saved }
    }

    /** Turning it off also forgets the apps. Returns false when it could not be saved. */
    suspend fun setEnabled(enabled: Boolean): Boolean =
        file.update { if (it.enabled == enabled) it else Suggestions(enabled) }

    override suspend fun saved(): DataResult<String> = file.saved()

    override fun isValid(saved: String): Boolean = file.isValid(saved)

    override suspend fun replace(saved: String): Boolean = file.replace(saved)

    companion object {
        const val COUNT = 5
    }
}

/** More than are shown, because some are favorites, and an app that is opened more and more needs its count. */
private const val KEPT = 30

/** A week, in milliseconds. */
private const val HALF_LIFE = 7 * 24 * 60 * 60 * 1000.0

/** Files from before the apps were counted have a list called "opened" instead, which is left out. */
@Serializable
private data class Suggestions(val enabled: Boolean = true, val used: List<Usage> = emptyList()) {
    fun byUse(): List<Pin> = used.sortedByDescending { it.rank }.map { it.app }

    /** Only the [KEPT] most used stay, and always the one that was just opened, or a new app would never get in. */
    fun counting(app: Pin, now: Long): Suggestions {
        // The clock of the phone may have been ahead, and those apps would stay first until it gets there.
        val before = used.map { if (it.lastOpened > now) it.copy(lastOpened = now) else it }
        val (same, others) = before.partition { it.app == app }
        val opened = Usage(app, score = 1 + same.sumOf { it.scoreAt(now) }, lastOpened = now)
        return copy(used = listOf(opened) + others.sortedByDescending { it.rank }.take(KEPT - 1))
    }
}

/** @param score one for each time the app was opened, which is worth half after each [HALF_LIFE], as it was at [lastOpened]. */
@Serializable
private data class Usage(val app: Pin, val score: Double, val lastOpened: Long) {
    /** Puts apps in the order of their scores at any same time, because all of them fade alike. */
    val rank: Double
        get() = log2(score) + lastOpened / HALF_LIFE

    fun scoreAt(time: Long): Double = score * 2.0.pow((lastOpened - time) / HALF_LIFE)
}

/** Off, because the user may have turned it off. */
private val Unreadable = Suggestions(enabled = false)
