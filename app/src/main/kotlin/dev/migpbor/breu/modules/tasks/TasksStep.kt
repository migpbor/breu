package dev.migpbor.breu.modules.tasks

/** What one step of the [TasksScreen] is for. The names are saved with the state of the launcher. */
internal enum class StepKind { Task, Date, Time, DeleteTask, Lists, OneList, NewList, DeleteList, Finished }

/**
 * One step of the [TasksScreen], which it can also begin with.
 *
 * @param id of the task or of the list that it is about. For a new list, the task that goes into it, or 0 for none.
 * @param typed what a field of the step begins with.
 */
internal data class TasksStep(val kind: StepKind, val id: Long = 0, val typed: String = "") {
    fun toText() = "${kind.name} $id $typed"

    /** False when what it is about was deleted. */
    fun isThere(current: TasksNow): Boolean = when (kind) {
        StepKind.Task, StepKind.Date, StepKind.Time, StepKind.DeleteTask -> current.task(id) != null
        StepKind.OneList, StepKind.DeleteList -> current.list(id) != null
        StepKind.Lists, StepKind.NewList, StepKind.Finished -> true
    }

    companion object {
        /** Null for a text of another version. */
        fun of(text: String): TasksStep? {
            val parts = text.split(' ', limit = 3)
            val kind = StepKind.entries.find { it.name == parts[0] } ?: return null
            return TasksStep(kind, parts.getOrNull(1)?.toLongOrNull() ?: 0, parts.getOrNull(2).orEmpty())
        }
    }
}
