package dev.migpbor.breu.data.tasks

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

/**
 * Tasks and notes, apart from every other data. A change of a table needs a new [VERSION], a migration, the new file in
 * `app/schemas` and one more database in the test resources, as `TasksDatabaseTest` says.
 */
@Database(
    entities = [Task::class, TaskList::class, NoteRow::class, ChecklistRow::class],
    version = TasksDatabase.VERSION
)
@TypeConverters(DatesAsText::class)
internal abstract class TasksDatabase : RoomDatabase() {
    abstract fun dao(): TasksDao

    companion object {
        const val VERSION = 1

        /** Nothing is read before the first query. Room runs the queries in threads of its own. */
        fun of(context: Context, file: File): TasksDatabase =
            Room.databaseBuilder(context, TasksDatabase::class.java, file.absolutePath)
                // Everything that is saved is in one file, so that one copy has all of it.
                .setJournalMode(JournalMode.TRUNCATE)
                .openHelperFactory(KeepsDamagedFiles)
                .build()
    }
}

/** Without this, Android deletes a damaged database as soon as it finds the damage. */
private object KeepsDamagedFiles : SupportSQLiteOpenHelper.Factory {
    private val android = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper = android.create(
        SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
            .name(configuration.name)
            .callback(KeepingCallback(configuration.callback))
            .build()
    )

    private class KeepingCallback(private val room: SupportSQLiteOpenHelper.Callback) :
        SupportSQLiteOpenHelper.Callback(room.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = room.onConfigure(db)

        override fun onCreate(db: SupportSQLiteDatabase) = room.onCreate(db)

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            room.onUpgrade(db, oldVersion, newVersion)

        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            room.onDowngrade(db, oldVersion, newVersion)

        override fun onOpen(db: SupportSQLiteDatabase) = room.onOpen(db)

        /** The query fails too, and [TasksSource] decides what to do. */
        override fun onCorruption(db: SupportSQLiteDatabase) = Unit
    }
}

@Entity(tableName = "notes")
internal data class NoteRow(val title: String, val text: String, @PrimaryKey(autoGenerate = true) val id: Long)

@Entity(
    tableName = "checklist_items",
    primaryKeys = ["noteId", "place"],
    foreignKeys = [
        ForeignKey(
            entity = NoteRow::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
internal data class ChecklistRow(val noteId: Long, val place: Int, val text: String, val isDone: Boolean)

internal data class NoteWithChecklist(
    @Embedded val note: NoteRow,
    @Relation(parentColumn = "id", entityColumn = "noteId") val checklist: List<ChecklistRow>
)

/** The changes that end with a number say how many rows changed. */
@Dao
internal interface TasksDao {
    @Query("SELECT * FROM tasks ORDER BY id")
    suspend fun allTasks(): List<Task>

    @Query("SELECT * FROM lists ORDER BY id")
    suspend fun allLists(): List<TaskList>

    @Transaction
    @Query("SELECT * FROM notes ORDER BY id")
    suspend fun allNotes(): List<NoteWithChecklist>

    /** In one transaction, so that no task is in a list that is not there. */
    @Transaction
    suspend fun all() = TasksAndNotes(allTasks(), allLists(), allNotes().map { it.toNote() })

    @Query("DELETE FROM tasks")
    suspend fun deleteTasks()

    @Query("DELETE FROM lists")
    suspend fun deleteLists()

    @Query("DELETE FROM notes")
    suspend fun deleteNotes()

    /** What is null stays, but a task whose list is gone has none. Fails, and changes nothing, when any of it does. */
    @Transaction
    suspend fun replace(tasks: List<Task>?, lists: List<TaskList>?, notes: List<Note>?) {
        if (tasks != null) deleteTasks()
        if (lists != null) {
            deleteLists()
            lists.forEach { add(it) }
        }
        tasks?.forEach { add(it) }
        if (notes != null) {
            deleteNotes()
            notes.forEach { add(it) }
        }
        // Android can save a text that is too long for it to read again.
        all()
    }

    @Query("SELECT * FROM tasks ORDER BY id")
    fun tasks(): Flow<List<Task>>

    @Insert
    suspend fun add(task: Task): Long

    @Update
    suspend fun change(task: Task): Int

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: Long): Task?

    @Transaction
    suspend fun changeTask(id: Long, edit: (Task) -> Task): Int = task(id)?.let { change(edit(it)) } ?: 0

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    @Query("SELECT * FROM lists ORDER BY id")
    fun lists(): Flow<List<TaskList>>

    @Query("SELECT color FROM lists WHERE color != 'Gray' ORDER BY id DESC LIMIT 1")
    suspend fun newestColor(): ListColor?

    @Insert
    suspend fun add(list: TaskList): Long

    @Transaction
    suspend fun addList(name: String, forTask: Long?): Long {
        val id = add(TaskList(name, ListColor.after(newestColor())))
        if (forTask != null) changeTask(forTask) { it.copy(listId = id) }
        return id
    }

    @Update
    suspend fun change(list: TaskList): Int

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun list(id: Long): TaskList?

    @Transaction
    suspend fun changeList(id: Long, edit: (TaskList) -> TaskList): Int = list(id)?.let { change(edit(it)) } ?: 0

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun deleteList(id: Long)

    @Transaction
    @Query("SELECT * FROM notes ORDER BY id")
    fun notes(): Flow<List<NoteWithChecklist>>

    @Insert
    suspend fun add(note: NoteRow): Long

    @Insert
    suspend fun add(checklist: List<ChecklistRow>)

    @Update
    suspend fun change(note: NoteRow): Int

    @Query("DELETE FROM checklist_items WHERE noteId = :noteId")
    suspend fun deleteChecklist(noteId: Long)

    @Transaction
    suspend fun add(note: Note): Long {
        val id = add(note.row())
        add(note.checklistRows(id))
        return id
    }

    @Transaction
    suspend fun change(note: Note): Int {
        val changed = change(note.row())
        if (changed > 0) {
            deleteChecklist(note.id)
            add(note.checklistRows(note.id))
        }
        return changed
    }

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun note(id: Long): NoteWithChecklist?

    @Transaction
    suspend fun changeNote(id: Long, edit: (Note) -> Note): Int = note(id)?.let { change(edit(it.toNote())) } ?: 0

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)
}

private fun Note.row() = NoteRow(title, text, id)

private fun Note.checklistRows(noteId: Long) =
    checklist.mapIndexed { place, item -> ChecklistRow(noteId, place, item.text, item.isDone) }

internal fun NoteWithChecklist.toNote() =
    Note(note.title, note.text, checklist.sortedBy { it.place }.map { ChecklistItem(it.text, it.isDone) }, note.id)

/** As in `2026-12-30` and `09:00`. */
internal class DatesAsText {
    @TypeConverter
    fun textOf(date: LocalDate?): String? = date?.toString()

    @TypeConverter
    fun dateOf(text: String?): LocalDate? = text?.let(LocalDate::parse)

    @TypeConverter
    fun textOf(time: LocalTime?): String? = time?.toString()

    @TypeConverter
    fun timeOf(text: String?): LocalTime? = text?.let(LocalTime::parse)
}
