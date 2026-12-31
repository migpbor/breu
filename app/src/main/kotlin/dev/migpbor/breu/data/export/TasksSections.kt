package dev.migpbor.breu.data.export

import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.data.tasks.TasksAndNotes
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** The names of the sections and of everything in them never change once released. */
internal fun TasksAndNotes.sections(): Map<String, JsonElement> = mapOf(
    "lists" to SectionJson.encodeToJsonElement(lists.map(::ExportedList)),
    "tasks" to SectionJson.encodeToJsonElement(tasks.map { ExportedTask(it) }),
    "notes" to SectionJson.encodeToJsonElement(notes.map { ExportedNote(it) })
)

/** What a task does not have is left out. */
@OptIn(ExperimentalSerializationApi::class)
private val SectionJson = Json { explicitNulls = false }

/** Each of these throws an [IllegalArgumentException] when the section is not valid. */
internal fun JsonElement.toLists(): List<ExportedList> = SectionJson.decodeFromJsonElement(this)

internal fun JsonElement.toTasks(): List<ExportedTask> = SectionJson.decodeFromJsonElement(this)

internal fun JsonElement.toNotes(): List<ExportedNote> = SectionJson.decodeFromJsonElement(this)

/** @param id only for what points to the list: its tasks, and the modules that show it. */
@Serializable
internal data class ExportedList(val id: Long, val name: String, val color: String) {
    constructor(list: TaskList) : this(list.id, list.name, list.color.name)

    /** Throws an [IllegalArgumentException] when the color is not one of Breu. */
    fun toList() = TaskList(name, ListColor.valueOf(color), id)
}

/**
 * @param date as in `2026-12-30`.
 * @param time as in `09:00`.
 * @param list the id of its list.
 * @param id only in the copy that stays on the phone, never in an export.
 */
@Serializable
internal data class ExportedTask(
    val title: String,
    val done: Boolean,
    val date: String?,
    val time: String?,
    val list: Long?,
    val id: Long? = null
) {
    constructor(task: Task, id: Long? = null) :
        this(task.title, task.isDone, task.date?.toString(), task.time?.toString(), task.listId, id)

    /** Throws a [java.time.DateTimeException] when the date or the time is not valid. */
    fun toTask() = Task(title, done, date?.let(LocalDate::parse), time?.let(LocalTime::parse), list, id ?: 0)
}

/** @param id as in [ExportedTask]. */
@Serializable
internal data class ExportedNote(
    val title: String,
    val text: String,
    val checklist: List<ExportedItem>,
    val id: Long? = null
) {
    constructor(note: Note, id: Long? = null) : this(note.title, note.text, note.checklist.map(::ExportedItem), id)

    fun toNote() = Note(title, text, checklist.map { ChecklistItem(it.text, it.done) }, id ?: 0)
}

@Serializable
internal data class ExportedItem(val text: String, val done: Boolean) {
    constructor(item: ChecklistItem) : this(item.text, item.isDone)
}
