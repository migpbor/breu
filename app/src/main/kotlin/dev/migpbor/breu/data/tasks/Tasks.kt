package dev.migpbor.breu.data.tasks

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalTime

/**
 * Something to do. The date and the time are what the user wrote, without a time zone, so 9:00 stays 9:00 on a trip.
 *
 * @param id 0 until it is saved. Never used again for another task.
 * @param listId null when it is in no list, also after its list was deleted.
 */
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskList::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("listId")]
)
data class Task(
    val title: String,
    val isDone: Boolean = false,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val listId: Long? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0
)

/** @param id never used again for another list. */
@Entity(tableName = "lists")
data class TaskList(val name: String, val color: ListColor, @PrimaryKey(autoGenerate = true) val id: Long = 0)

/** The colors of a list, in the order in which new lists get them. Saved by name, so a name must never change. */
enum class ListColor {
    Blue,
    Green,
    Purple,
    Orange,
    Red,
    Yellow,

    /** No color. Only the user chooses it. */
    Gray;

    companion object {
        private val given = entries - Gray

        /** The color of a new list, when [last] is the one of the newest list that is not gray. */
        internal fun after(last: ListColor?): ListColor = given[(given.indexOf(last) + 1) % given.size]
    }
}

/**
 * @param checklist in the order of the user.
 * @param id 0 until it is saved. Never used again for another note.
 */
data class Note(
    val title: String,
    val text: String = "",
    val checklist: List<ChecklistItem> = emptyList(),
    val id: Long = 0
)

/**
 * A new note while the user writes it, which is saved from its first letter on. Create one each time that the user
 * begins a note, and give the same one to [TasksSource.write] until they are done.
 *
 * @param id of a note that was already saved, when its screen comes back after Android closed Breu.
 */
class NewNote(id: Long = 0) {
    /** 0 while nothing of it is saved. Changes only as the file does. */
    @Volatile
    var id: Long = id
        internal set

    @Volatile
    var isDeleted = false
        internal set
}

/** All that is saved, as it was at one moment. The oldest first. */
data class TasksAndNotes(val tasks: List<Task>, val lists: List<TaskList>, val notes: List<Note>)

data class ChecklistItem(val text: String, val isDone: Boolean = false)
