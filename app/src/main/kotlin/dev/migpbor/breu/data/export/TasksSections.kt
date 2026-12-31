package dev.migpbor.breu.data.export

import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TaskList
import dev.migpbor.breu.data.tasks.TasksAndNotes
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** The names of the sections and of everything in them never change once released. */
internal fun TasksAndNotes.sections(): Map<String, JsonElement> = mapOf(
    "lists" to SectionJson.encodeToJsonElement(lists.map(::ExportedList)),
    "tasks" to SectionJson.encodeToJsonElement(tasks.map(::ExportedTask)),
    "notes" to SectionJson.encodeToJsonElement(notes.map(::ExportedNote))
)

/** What a task does not have is left out. */
@OptIn(ExperimentalSerializationApi::class)
private val SectionJson = Json { explicitNulls = false }

/** @param id only for what points to the list: its tasks, and the modules that show it. */
@Serializable
private data class ExportedList(val id: Long, val name: String, val color: String) {
    constructor(list: TaskList) : this(list.id, list.name, list.color.name)
}

/**
 * @param date as in `2026-12-30`.
 * @param time as in `09:00`.
 * @param list the id of its list.
 */
@Serializable
private data class ExportedTask(
    val title: String,
    val done: Boolean,
    val date: String?,
    val time: String?,
    val list: Long?
) {
    constructor(task: Task) :
        this(task.title, task.isDone, task.date?.toString(), task.time?.toString(), task.listId)
}

@Serializable
private data class ExportedNote(val title: String, val text: String, val checklist: List<ExportedItem>) {
    constructor(note: Note) : this(note.title, note.text, note.checklist.map(::ExportedItem))
}

@Serializable
private data class ExportedItem(val text: String, val done: Boolean) {
    constructor(item: ChecklistItem) : this(item.text, item.isDone)
}
