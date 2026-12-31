package dev.migpbor.breu.data.tasks

import android.content.Context
import android.content.Intent
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.JsonFile
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Reminds of each open task at its date and time. Android has one alarm of Breu at most, for the next reminder.
 *
 * What is waited for is saved in [file], so a reminder whose time passed while the phone was off is told from a task
 * that was written for a time that had already passed, which never reminds. Reads and writes in [scope]. Create only
 * one per file.
 *
 * @param isOn whether any page has the tasks. Without them nothing reminds.
 * @param settleImport puts back or finishes an import that an earlier process left halfway, so that its tasks remind of
 * nothing before that. Ends in [updatingAfter] when there is one.
 * @param openTasks what a tap on a notification opens.
 */
class ReminderSource(
    context: Context,
    file: File,
    private val tasks: TasksSource,
    private val isOn: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val settleImport: suspend () -> Unit,
    openTasks: () -> Intent,
    private val currentMillis: () -> Long = System::currentTimeMillis
) {
    private val file = JsonFile(file, scope, Reminders.serializer(), default = Reminders())
    private val alarm = ReminderAlarm(context)
    private val notifications = ReminderNotifications(context, openTasks)

    /** One update at a time. [known] changes only while it is held. */
    private val updates = Mutex()

    /** Null until it is read. Also has what could not be saved, so that it does not remind twice. */
    private var known: Reminders? = null

    /** Whether the tasks are only halfway replaced, and could not be put back. Changes only inside [updates]. */
    private var isHalfway = false

    private var following: Job? = null

    /**
     * Updates now and after every change, until the process ends. Call it on the main thread each time Breu comes on
     * screen, because it stops listening to what could not be read.
     */
    fun follow() {
        following?.cancel()
        following = scope.launch {
            withContext(NonCancellable) { settleImport() }
            combine(tasks.tasks, isOn.distinctUntilChanged()) { _, _ -> }.collect {
                withContext(NonCancellable) { updateIfWhole(ZoneId.systemDefault()) }
            }
        }
    }

    /**
     * Notifies of what is due and sets the alarm for the next one. Changes nothing while the tasks cannot be read.
     *
     * @param zone where the phone is.
     */
    suspend fun update(zone: ZoneId = ZoneId.systemDefault()) {
        // Before the lock, which it needs too.
        settleImport()
        updateIfWhole(zone)
    }

    private suspend fun updateIfWhole(zone: ZoneId): Unit = updates.withLock { if (!isHalfway) updateIn(zone) }

    /**
     * Runs [change], which can replace every task, and updates only after it. So nothing that is there only halfway
     * reminds, and a change that was taken back leaves every reminder as it was.
     *
     * @param isWhole whether nothing is halfway after [change]. If not, every update waits for a next one that is.
     */
    suspend fun <T> updatingAfter(isWhole: suspend () -> Boolean, change: suspend () -> T): T = updates.withLock {
        change().also {
            isHalfway = !isWhole()
            if (!isHalfway) updateIn(ZoneId.systemDefault())
        }
    }

    /** Only inside [updates]. */
    private suspend fun updateIn(zone: ZoneId) {
        val open = if (isOn.first()) openTasks() ?: return else emptyList()
        val before = known ?: file.values.first()
        val now = currentMillis()
        val due = mutableListOf<Pair<Task, LocalDateTime>>()
        val after = mutableMapOf<Long, Reminder>()
        for (task in open) {
            val at = task.remindsAt() ?: continue
            val old = before.byTask[task.id]?.takeIf { it.at == at.toString() }
            when {
                // Also when its time is ahead again, as after a flight to the west.
                old?.wasShown == true -> after[task.id] = old

                at.millisIn(zone) > now -> after[task.id] = Reminder(at.toString())

                old != null -> {
                    due += task to at
                    after[task.id] = old.copy(wasShown = true)
                }
            }
        }

        // Of a task that was finished, changed or deleted.
        notifications.remove(before.byTask.filter { (id, old) -> old.wasShown && after[id] != old }.keys)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        due.sortedBy { (_, at) -> at }.forEach { (task, at) -> notifications.show(task, at, today) }
        alarm.set(after.values.filterNot { it.wasShown }.minOfOrNull { LocalDateTime.parse(it.at).millisIn(zone) })

        val reminders = Reminders(after)
        known = reminders
        if (reminders != before) file.update { reminders }
    }

    /** Null when they cannot be read. */
    private suspend fun openTasks(): List<Task>? = when (val result = tasks.tasks.first()) {
        is DataResult.Ok -> result.value.filterNot { it.isDone }
        DataResult.Missing -> emptyList()
        DataResult.Invalid -> null
    }
}

/** Null for a task without a date or without a time, which never reminds. */
private fun Task.remindsAt(): LocalDateTime? = time?.let { date?.atTime(it) }

private fun LocalDateTime.millisIn(zone: ZoneId): Long = atZone(zone).toInstant().toEpochMilli()

/** By the id of the task. */
@Serializable
private data class Reminders(val byTask: Map<Long, Reminder> = emptyMap())

/** @param at what the user wrote, as in `2026-12-30T09:00`. */
@Serializable
private data class Reminder(val at: String, val wasShown: Boolean = false)
