package dev.migpbor.breu.data.tasks

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.util.Log
import androidx.annotation.VisibleForTesting
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.keepCorruptCopy
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The tasks, their lists and the notes of the user, in the database [file]. Reads and writes in [scope]. Create only one
 * per file.
 *
 * A damaged database is copied as soon as it is found, and everything is Invalid from then on. It stays in its place
 * until the user adds something, which starts a new one. If it cannot be copied, nothing is added. A database that only
 * cannot be read, such as one of a newer version of Breu, is never replaced.
 *
 * A change is saved in the order of the calls, and goes on when the screen that asked for it is left. The log never has
 * what the user wrote.
 */
class TasksSource(private val context: Context, private val file: File, private val scope: CoroutineScope) {
    /** Changes only inside [changes], as the file does. */
    private val current = MutableStateFlow(Opened(TasksDatabase.of(context, file)))
    private val changes = Mutex()

    /** The oldest first. Missing while there is none, and Invalid when they cannot be read. */
    val tasks: Flow<DataResult<List<Task>>> = saved { it.tasks() }

    /** The oldest first. Missing while there is none, and Invalid when they cannot be read. */
    val lists: Flow<DataResult<List<TaskList>>> = saved { it.lists() }

    /** The oldest first. Missing while there is none, and Invalid when they cannot be read. */
    val notes: Flow<DataResult<List<Note>>> = saved { dao -> dao.notes().map { notes -> notes.map { it.toNote() } } }

    /** Everything at once, with every change that was made before. Invalid when any of it cannot be read. */
    suspend fun all(): DataResult<TasksAndNotes> = scope.async(start = CoroutineStart.UNDISPATCHED) {
        changes.withLock { async { readAll() }.await() }
    }.await()

    /**
     * Puts these in the place of what is saved, all of them or none. What is null stays, but a task whose list is gone has
     * none. One with the id 0 gets a new one, and the others keep theirs. False when it could not be saved.
     */
    suspend fun replace(tasks: List<Task>?, lists: List<TaskList>?, notes: List<Note>?): Boolean =
        change { it.replace(tasks, lists, notes) } != null

    /** Gives the id of the new task, or null when it could not be saved. */
    suspend fun add(task: Task): Long? = change(isNew = true) { it.add(task) }

    /**
     * Saves what [change] makes of the task with this [id] as it is saved now, so that two changes in a row never take
     * each other back. False when the task is gone or it could not be saved.
     */
    suspend fun changeTask(id: Long, change: (Task) -> Task): Boolean = change { it.changeTask(id, change) > 0 } == true

    /** False when it could not be deleted. */
    suspend fun deleteTask(id: Long): Boolean = change { it.deleteTask(id) } != null

    /**
     * With the next color. Gives the id of the new list, or null when it could not be saved.
     *
     * @param forTask the id of a task that goes into the new list, in the same save, or null.
     */
    suspend fun addList(name: String, forTask: Long? = null): Long? = change(isNew = true) { it.addList(name, forTask) }

    /** As [changeTask], for the name and the color of a list. */
    suspend fun changeList(id: Long, change: (TaskList) -> TaskList): Boolean =
        change { it.changeList(id, change) > 0 } == true

    /** Its tasks stay, without a list. False when it could not be deleted. */
    suspend fun deleteList(id: Long): Boolean = change { it.deleteList(id) } != null

    /** With its checklist. Gives the id of the new note, or null when it could not be saved. */
    suspend fun add(note: Note): Long? = change(isNew = true) { it.add(note) }

    /**
     * Saves all of [note], with its checklist, in the place of the one with its id. False when that one is gone or it
     * could not be saved.
     */
    suspend fun change(note: Note): Boolean = change { it.change(note) > 0 } == true

    /** As [changeTask], for a note. What [change] leaves as it is stays, such as the checklist. */
    suspend fun changeNote(id: Long, change: (Note) -> Note): Boolean = change { it.changeNote(id, change) > 0 } == true

    /**
     * Saves what the user wrote so far in the [new] note: adds it the first time, also when the next letters come before
     * that ends, and then changes the same one. One with nothing in it is not kept. False when it could not be saved.
     *
     * @param checklist all of it, without items that have no text.
     */
    suspend fun write(
        new: NewNote,
        title: String,
        text: String,
        checklist: List<ChecklistItem> = emptyList()
    ): Boolean {
        val isEmpty = title.isBlank() && text.isBlank() && checklist.isEmpty()
        return change(isNew = !isEmpty) { dao ->
            when {
                new.isDeleted -> false

                isEmpty -> {
                    if (new.id != 0L) dao.deleteNote(new.id)
                    new.id = 0
                    true
                }

                else -> {
                    // It is also gone when a new database is in the place of a damaged one.
                    val written = Note(title, text, checklist, new.id)
                    val changed = new.id != 0L && dao.change(written) > 0
                    if (!changed) new.id = dao.add(written.copy(id = 0))
                    true
                }
            }
        } == true
    }

    /** With its checklist. False when it could not be deleted. */
    suspend fun deleteNote(id: Long): Boolean = change { it.deleteNote(id) } != null

    /** Also what is still being saved of it. False when it could not be deleted. */
    suspend fun deleteNote(new: NewNote): Boolean = change {
        if (new.id != 0L) it.deleteNote(new.id)
        new.isDeleted = true
    } != null

    /** Only the tests, which open the same file again. In the app, the database is open until the process ends. */
    @VisibleForTesting
    internal fun close() = current.value.database.close()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> saved(query: (TasksDao) -> Flow<List<T>>): Flow<DataResult<List<T>>> = current
        .flatMapLatest { opened ->
            if (opened.isDamaged) {
                flowOf(DataResult.Invalid)
            } else {
                query(opened.database.dao())
                    .map { if (it.isEmpty()) DataResult.Missing else DataResult.Ok(it) }
                    .catch {
                        report("The tasks and notes could not be read", it)
                        changes.withLock { keepIfDamaged(opened, it) }
                        emit(DataResult.Invalid)
                    }
            }
        }
        .distinctUntilChanged()
        .flowOn(scope.coroutineContext.minusKey(Job))

    /**
     * Null when [change] could not be saved. Waits for its turn in the thread of the caller, so that the changes line up
     * in the order of the calls, and only then goes to the background.
     *
     * @param isNew whether it can go into a new database when this one is damaged.
     */
    private suspend fun <T : Any> change(isNew: Boolean = false, change: suspend (TasksDao) -> T): T? =
        scope.async(start = CoroutineStart.UNDISPATCHED) {
            changes.withLock { async { save(isNew, change) }.await() }
        }.await()

    /** Only inside [changes]. */
    private suspend fun readAll(): DataResult<TasksAndNotes> {
        val opened = current.value
        if (opened.isDamaged) return DataResult.Invalid
        return try {
            DataResult.Ok(opened.database.dao().all())
        } catch (e: Exception) {
            report("The tasks and notes could not be read", e)
            keepIfDamaged(opened, e)
            DataResult.Invalid
        }
    }

    /** Only inside [changes]. */
    private suspend fun <T : Any> save(isNew: Boolean, change: suspend (TasksDao) -> T): T? {
        try {
            if (current.value.isDamaged) {
                if (!isNew) return null
                startAgain()
            }
            return change(current.value.database.dao())
        } catch (e: Exception) {
            report("The tasks and notes could not be saved", e)
            keepIfDamaged(current.value, e)
            return null
        }
    }

    /** Only inside [changes]. */
    private fun keepIfDamaged(opened: Opened, error: Throwable) {
        // Another read may have found the damage first, and a new database may be there since then.
        if (opened !== current.value || opened.isDamaged) return
        if (generateSequence(error) { it.cause }.none { it is SQLiteDatabaseCorruptException }) return
        try {
            keepCopy()
        } catch (e: IOException) {
            // Nothing is lost yet: the database stays, and starting again tries once more and stops if it cannot.
            Log.w("Breu", "The damaged ${file.name} could not be copied", e)
        }
        current.value = Opened(opened.database, isDamaged = true)
    }

    /** Only inside [changes]. Throws an [IOException], and changes nothing, when the damaged database has no copy. */
    private fun startAgain() {
        current.value.database.close()
        // The same bytes are copied only once.
        keepCopy()
        SQLiteDatabase.deleteDatabase(file)
        current.value = Opened(TasksDatabase.of(context, file))
    }

    /** With the journal, which has something only when a save was interrupted. */
    private fun keepCopy() = listOf(file, File(file.path + "-journal"))
        .filter { it.length() > 0 }
        .forEach { it.keepCorruptCopy(it.readBytes()) }

    /** The text of an error about a date has what was saved in its place. */
    private fun report(what: String, error: Throwable) {
        if (error is DateTimeException) Log.w("Breu", "$what: a date is not valid") else Log.w("Breu", what, error)
    }

    private class Opened(val database: TasksDatabase, val isDamaged: Boolean = false)
}
