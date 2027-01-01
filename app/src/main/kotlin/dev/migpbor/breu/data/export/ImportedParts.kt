package dev.migpbor.breu.data.export

import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.tasks.TasksSource
import kotlinx.serialization.Serializable

/** What an import replaces outside the layout, or what was there before it. What is null is not part of it. */
@Serializable
internal data class Parts(
    val favorites: String? = null,
    val libraryOrder: String? = null,
    val focus: String? = null,
    val customThemes: String? = null,
    val lists: List<ExportedList>? = null,
    val tasks: List<ExportedTask>? = null,
    val notes: List<ExportedNote>? = null
) {
    val hasTasksAndNotes: Boolean
        get() = lists != null || tasks != null || notes != null
}

/** The sources of [Parts]. */
internal class PartSources(
    private val favorites: SavedChoices,
    private val libraryOrder: SavedChoices,
    private val focus: SavedChoices,
    private val customThemes: SavedChoices,
    private val tasks: TasksSource
) {
    /** What is saved now of everything that [parts] has, or what of it cannot be read. */
    suspend fun current(parts: Parts): CurrentParts {
        val unreadable = mutableListOf<ExportedData>()
        fun <T> DataResult<T>.orUnreadable(data: ExportedData): T? =
            (this as? DataResult.Ok)?.value.also { if (it == null) unreadable += data }

        val saved = Parts(
            favorites = parts.favorites?.let { favorites.saved().orUnreadable(ExportedData.Favorites) },
            libraryOrder = parts.libraryOrder?.let { libraryOrder.saved().orUnreadable(ExportedData.LibraryOrder) },
            focus = parts.focus?.let { focus.saved().orUnreadable(ExportedData.Focus) },
            customThemes = parts.customThemes?.let { customThemes.saved().orUnreadable(ExportedData.CustomThemes) }
        )
        // Together, because a task loses its list when that is replaced.
        val all = if (parts.hasTasksAndNotes) tasks.all().orUnreadable(ExportedData.TasksAndNotes) else null
        return CurrentParts(
            saved.copy(
                lists = all?.lists?.map(::ExportedList),
                tasks = all?.tasks?.map { ExportedTask(it, it.id) },
                notes = all?.notes?.map { ExportedNote(it, it.id) }
            ),
            unreadable
        )
    }

    /** Each part in one save. Stops at the first one that fails. */
    suspend fun save(parts: Parts): Boolean = saves(parts).all { it() }

    /** Every part that it can. What is already as in [parts] is not saved again, which could fail for nothing. */
    suspend fun putBack(parts: Parts): Boolean {
        val now = current(parts).parts
        val changed = Parts(
            favorites = parts.favorites.takeIf { it != now.favorites },
            libraryOrder = parts.libraryOrder.takeIf { it != now.libraryOrder },
            focus = parts.focus.takeIf { it != now.focus },
            customThemes = parts.customThemes.takeIf { it != now.customThemes }
        )
        val areTasksSame = parts.lists == now.lists && parts.tasks == now.tasks && parts.notes == now.notes
        val left = if (areTasksSame) {
            changed
        } else {
            changed.copy(lists = parts.lists, tasks = parts.tasks, notes = parts.notes)
        }
        return saves(left).map { it() }.all { it }
    }

    private fun saves(parts: Parts): List<suspend () -> Boolean> = listOfNotNull(
        parts.favorites?.let { { favorites.replace(it) } },
        parts.libraryOrder?.let { { libraryOrder.replace(it) } },
        parts.focus?.let { { focus.replace(it) } },
        if (parts.hasTasksAndNotes) {
            {
                tasks.replace(
                    parts.tasks?.map { it.toTask() },
                    parts.lists?.map { it.toList() },
                    parts.notes?.map { it.toNote() }
                )
            }
        } else {
            null
        },
        // Right before the layout, which may have one of them.
        parts.customThemes?.let { { customThemes.replace(it) } }
    )
}

internal class CurrentParts(val parts: Parts, val unreadable: List<ExportedData>)
