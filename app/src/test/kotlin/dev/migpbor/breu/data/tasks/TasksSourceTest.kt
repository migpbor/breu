package dev.migpbor.breu.data.tasks

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

@RunWith(AndroidJUnit4::class)
class TasksSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "tasks.db")
    private val copy
        get() = File(folder.root, "tasks.db.corrupt")

    private fun <T> use(block: suspend (TasksSource) -> T): T = useTasks(file, block = block)

    private data class Everything(
        val tasks: DataResult<List<Task>>,
        val lists: DataResult<List<TaskList>>,
        val notes: DataResult<List<Note>>
    )

    private suspend fun TasksSource.everything() = Everything(tasks.first(), lists.first(), notes.first())

    private val nothing = Everything(DataResult.Missing, DataResult.Missing, DataResult.Missing)
    private val unreadable = Everything(DataResult.Invalid, DataResult.Invalid, DataResult.Invalid)

    /** Runs [change], and checks that what is there after it is [expected], also when the database is opened again. */
    private fun assertSaved(expected: Everything, change: suspend (TasksSource) -> Unit) {
        val now = use {
            change(it)
            it.everything()
        }
        assertEquals("Before the database is closed", expected, now)
        assertEquals("After it is opened again", expected, use { it.everything() })
    }

    @Test
    fun aNewDatabaseHasNothing(): Unit = assertSaved(nothing) {}

    @Test
    fun tasksAreAddedChangedAndDeleted() {
        val bill = Task("Pay", date = LocalDate.of(2026, 12, 30), time = LocalTime.of(9, 0), id = 1)
        val read = Task("Read", id = 2)
        assertSaved(nothing.copy(tasks = DataResult.Ok(listOf(bill, read)))) {
            assertEquals(1L, it.add(bill.copy(id = 0)))
            assertEquals(2L, it.add(read.copy(id = 0)))
        }

        val changed = Task("Pay it", isDone = true, id = 1)
        assertSaved(nothing.copy(tasks = DataResult.Ok(listOf(changed, read)))) {
            assertTrue(it.changeTask(1) { changed })
        }

        assertSaved(nothing.copy(tasks = DataResult.Ok(listOf(changed)))) { assertTrue(it.deleteTask(2)) }

        // The id of a task that is gone is not used again.
        assertSaved(nothing.copy(tasks = DataResult.Ok(listOf(changed, read.copy(id = 3))))) {
            assertEquals(3L, it.add(read.copy(id = 0)))
        }
    }

    @Test
    fun aDateAndATimeStayTheSameInAnotherTimeZone() {
        val task = Task("Call", date = LocalDate.of(2026, 12, 31), time = LocalTime.of(9, 0), id = 1)
        val home = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"))
            use { it.add(task) }
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Auckland"))
            assertEquals(DataResult.Ok(listOf(task)), use { it.tasks.first() })
        } finally {
            TimeZone.setDefault(home)
        }
    }

    @Test
    fun deletingAListKeepsItsTasks() {
        val home = TaskList("Home", ListColor.Blue, 1)
        val study = TaskList("Study", ListColor.Green, 2)
        val task = Task("Pay", listId = 1, id = 1)
        assertSaved(Everything(DataResult.Ok(listOf(task)), DataResult.Ok(listOf(home, study)), DataResult.Missing)) {
            assertEquals(1L, it.addList("Home"))
            assertEquals(2L, it.addList("Study"))
            it.add(task)
        }

        val renamed = TaskList("School", ListColor.Gray, 2)
        assertSaved(
            Everything(
                DataResult.Ok(listOf(task.copy(listId = null))),
                DataResult.Ok(listOf(renamed)),
                DataResult.Missing
            )
        ) {
            assertTrue(it.changeList(2) { renamed })
            assertTrue(it.deleteList(1))
        }
    }

    /** Also what is still being saved when it is asked for. */
    @Test
    fun everythingIsReadAtOnceAfterTheChangesBefore(): Unit = use { source ->
        assertEquals(DataResult.Ok(TasksAndNotes(emptyList(), emptyList(), emptyList())), source.all())
        val trip = Note("Trip", checklist = listOf(ChecklistItem("Bag"), ChecklistItem("Book", isDone = true)), id = 1)
        val all = coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { source.addList("Home") }
            launch(start = CoroutineStart.UNDISPATCHED) { source.add(Task("Pay", listId = 1)) }
            launch(start = CoroutineStart.UNDISPATCHED) { source.add(trip.copy(id = 0)) }
            source.all()
        }
        val home = TaskList("Home", ListColor.Blue, 1)
        assertEquals(
            DataResult.Ok(TasksAndNotes(listOf(Task("Pay", listId = 1, id = 1)), listOf(home), listOf(trip))),
            all
        )
    }

    @Test
    fun aNewListGetsTheNextColor(): Unit = use { source ->
        suspend fun newColor(): ListColor {
            val id = source.addList("List")
            return (source.lists.first() as DataResult.Ok).value.single { it.id == id }.color
        }
        val set = ListColor.entries - ListColor.Gray

        assertEquals(set + set.first(), List(set.size + 1) { newColor() })

        // The newest one is now gray, so the next color is the one after the list before it.
        assertEquals(ListColor.Green, newColor())
        val newest = (source.lists.first() as DataResult.Ok).value.last()
        source.changeList(newest.id) { it.copy(color = ListColor.Gray) }
        assertEquals(ListColor.Green, newColor())
    }

    @Test
    fun notesAreAddedChangedAndDeletedWithTheirChecklist() {
        val trip = Note("Trip", "Leave early", listOf("Bag", "Book", "Water").map { ChecklistItem(it) }, id = 1)
        val idea = Note("Idea", id = 2)
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(trip, idea)))) {
            assertEquals(1L, it.add(trip.copy(id = 0)))
            assertEquals(2L, it.add(idea.copy(id = 0)))
        }

        val changed = Note("Trip", "Leave late", listOf(ChecklistItem("Water"), ChecklistItem("Bag", isDone = true)), 1)
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(changed, idea)))) { assertTrue(it.change(changed)) }

        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(idea)))) { assertTrue(it.deleteNote(1)) }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery("SELECT * FROM checklist_items", null).use { assertEquals(0, it.count) }
        }
    }

    @Test
    fun aChangeOfANoteKeepsItsChecklist() {
        val trip = Note("Trip", "Leave early", listOf(ChecklistItem("Bag", isDone = true), ChecklistItem("Book")), 1)
        val changed = trip.copy(title = "Travel", text = "Leave late")
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(changed)))) { source ->
            source.add(trip.copy(id = 0))
            assertTrue(source.changeNote(1) { it.copy(title = "Travel") })
            assertTrue(source.changeNote(1) { it.copy(text = "Leave late") })
            assertFalse(source.changeNote(2) { it.copy(title = "Gone") })
        }
    }

    /** The letters after the first one come before the note has an id. */
    @Test
    fun aNewNoteIsAddedOnceHoweverFastItIsWritten(): Unit =
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(Note("Trip", "Early", id = 1))))) { source ->
            val new = NewNote()
            val saves = coroutineScope {
                listOf("T" to "", "Tr" to "", "Trip" to "", "Trip" to "Early")
                    .map { (title, text) ->
                        async(start = CoroutineStart.UNDISPATCHED) { source.write(new, title, text) }
                    }
                    .awaitAll()
            }
            assertEquals(List(4) { true }, saves)
            assertEquals(1L, new.id)
        }

    @Test
    fun aNewNoteWithNothingInItIsNotKept() {
        val new = NewNote()
        assertSaved(nothing) {
            assertTrue(it.write(new, "", " \n"))
            assertEquals(DataResult.Missing, it.notes.first())
            assertTrue(it.write(new, "T", ""))
            assertTrue(it.write(new, "", ""))
            assertEquals(0L, new.id)
        }
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(Note("Again", id = 2))))) {
            assertTrue(it.write(new, "Again", ""))
        }
    }

    /** A note can have only a checklist. */
    @Test
    fun aNewNoteIsWrittenWithItsChecklist() {
        val new = NewNote()
        val checklist = listOf(ChecklistItem("Book"), ChecklistItem("Bag", isDone = true))
        assertSaved(nothing.copy(notes = DataResult.Ok(listOf(Note("", checklist = checklist, id = 1))))) {
            assertTrue(it.write(new, "", "", checklist.take(1)))
            assertTrue(it.write(new, "", "", checklist))
        }
        assertSaved(nothing) { assertTrue(it.write(new, "", "", emptyList())) }
    }

    @Test
    fun aDeletedNewNoteIsNotWrittenAgain(): Unit = assertSaved(nothing) {
        val new = NewNote()
        assertTrue(it.write(new, "Trip", ""))
        assertTrue(it.deleteNote(new))
        assertTrue(new.isDeleted)
        assertFalse(it.write(new, "Trip", "Early"))
    }

    /** What was saved of it is in the damaged copy, and the rest of the writing goes on in the new database. */
    @Test
    fun aNewNoteGoesOnInANewDatabaseAfterDamage() {
        use { source ->
            val new = NewNote()
            source.add(Note("Before"))
            assertTrue(source.write(new, "Trip", ""))
            file.writeText("This is not a database. ".repeat(400))
            assertFalse("This one finds the damage", source.write(new, "Trip", "E"))
            assertTrue(source.write(new, "Trip", "Early"))
            assertEquals(DataResult.Ok(listOf(Note("Trip", "Early", id = 1))), source.notes.first())
        }
        assertTrue(copy.exists())
    }

    @Test
    fun whatIsGoneIsNotChanged(): Unit = assertSaved(nothing) {
        assertFalse(it.changeTask(1) { task -> task })
        assertFalse(it.changeList(1) { list -> list })
        assertFalse(it.change(Note("Trip", checklist = listOf(ChecklistItem("Bag")), id = 1)))
    }

    /** As when the user types a title and taps a date before the screen knows the title. */
    @Test
    fun aChangeKeepsTheOneBeforeIt() {
        val date = LocalDate.of(2026, 12, 30)
        val changed = Task("Pay the rent", date = date, id = 1)
        assertSaved(nothing.copy(tasks = DataResult.Ok(listOf(changed)))) { source ->
            source.add(Task("Pay"))
            coroutineScope {
                launch(start = CoroutineStart.UNDISPATCHED) { source.changeTask(1) { it.copy(title = "Pay the rent") } }
                launch(start = CoroutineStart.UNDISPATCHED) { source.changeTask(1) { it.copy(date = date) } }
            }
        }
    }

    @Test
    fun aNewListCanTakeATaskWithIt() {
        val lists = listOf(TaskList("Home", ListColor.Blue, 1), TaskList("Study", ListColor.Green, 2))
        val tasks = listOf(Task("Pay", id = 1), Task("Read", listId = 2, id = 2))
        assertSaved(Everything(DataResult.Ok(tasks), DataResult.Ok(lists), DataResult.Missing)) {
            it.add(Task("Pay"))
            it.add(Task("Read"))
            assertEquals(1L, it.addList("Home"))
            assertEquals(2L, it.addList("Study", forTask = 2))
        }
    }

    @Test
    fun aScreenThatListensGetsEachChange(): Unit = use { source ->
        val task = Task("Pay", id = 1)
        whileListening(source.tasks) { seen ->
            assertEquals(DataResult.Missing, seen.receive())
            source.add(task)
            assertEquals(DataResult.Ok(listOf(task)), seen.receive())
            source.changeTask(1) { it.copy(isDone = true) }
            assertEquals(DataResult.Ok(listOf(task.copy(isDone = true))), seen.receive())
        }
    }

    @Test
    fun changesAreSavedInTheOrderOfTheCalls() {
        use { it.add(Task("0", id = 1)) }
        LastOneFirst().use { background ->
            useTasks(file, background) { source ->
                coroutineScope {
                    val changes = (1..20).map {
                        async(start = CoroutineStart.UNDISPATCHED) {
                            source.changeTask(1) { old -> old.copy(title = "$it") }
                        }
                    }
                    background.start()
                    assertEquals(changes.map { true }, changes.awaitAll())
                }
            }
        }
        assertEquals(DataResult.Ok(listOf(Task("20", id = 1))), use { it.tasks.first() })
    }

    @Test
    fun aChangeGoesOnWhenItsScreenIsLeft(): Unit = use { source ->
        coroutineScope {
            val screen = launch(start = CoroutineStart.UNDISPATCHED) { source.add(Task("Pay", id = 1)) }
            screen.cancel()
        }
        // Waits for its turn, after the one above.
        source.add(Task("Read", id = 2))
        assertEquals(DataResult.Ok(listOf(Task("Pay", id = 1), Task("Read", id = 2))), source.tasks.first())
    }

    @Test
    fun aDamagedDatabaseIsCopiedAndStaysUntilSomethingIsAdded(): Unit = damages.forEach { (name, damage) ->
        folder.root.listFiles().orEmpty().forEach { it.delete() }
        fill()
        damage(file)
        val damaged = file.readBytes()

        // Twice, because the same bytes must not be copied again.
        repeat(2) { assertEquals(name, unreadable, use { it.everything() }) }
        assertArrayEquals(name, damaged, copy.readBytes())
        assertArrayEquals(name, damaged, file.readBytes())

        use { source ->
            assertEquals(name, unreadable, source.everything())
            assertFalse(name, source.changeTask(1) { it.copy(title = "Changed") })
            assertFalse(name, source.deleteTask(1))
            assertFalse(name, source.deleteList(1))
            assertFalse(name, source.deleteNote(1))
            assertArrayEquals(name, damaged, file.readBytes())

            assertEquals(name, 1L, source.add(Task("New")))
            assertEquals(name, nothing.copy(tasks = DataResult.Ok(listOf(Task("New", id = 1)))), source.everything())
        }
        assertEquals(name, DataResult.Ok(listOf(Task("New", id = 1))), use { it.tasks.first() })
        assertEquals(name, listOf(copy.name), copies())
        assertArrayEquals(name, damaged, copy.readBytes())
    }

    /** Nothing was read before, so the change is what finds the damage. It is reported, and the next one starts again. */
    @Test
    fun aChangeFindsTheDamageToo() {
        fill()
        file.writeText("Not a database. ".repeat(500))
        use { source ->
            assertNull(source.add(Task("New")))
            assertTrue(copy.isFile)
            assertEquals(DataResult.Invalid, source.tasks.first())
            assertNotNull(source.addList("Home"))
            assertTrue(source.lists.first() is DataResult.Ok)
        }
    }

    /** A screen that listens moves on to the new database. */
    @Test
    fun aScreenThatListensGetsTheNewDatabase() {
        fill()
        file.writeText("Not a database. ".repeat(500))
        use { source ->
            whileListening(source.tasks) { seen ->
                assertEquals(DataResult.Invalid, seen.receive())
                source.add(Task("New"))
                // It may also see the new database while that is still empty.
                val next = seen.receive()
                val last = if (next == DataResult.Missing) seen.receive() else next
                assertEquals(DataResult.Ok(listOf(Task("New", id = 1))), last)
            }
        }
    }

    @Test
    fun aDamagedDatabaseWithoutACopyIsNeverReplaced() {
        fill()
        file.writeText("Not a database. ".repeat(500))
        val damaged = file.readBytes()
        // Nothing can be written there.
        copy.mkdir()

        use { source ->
            assertEquals(unreadable, source.everything())
            repeat(2) { assertNull(source.add(Task("New"))) }
            assertEquals(unreadable, source.everything())
            assertArrayEquals(damaged, file.readBytes())

            copy.delete()
            assertNotNull(source.add(Task("New")))
        }
        assertArrayEquals(damaged, copy.readBytes())
    }

    @Test
    fun aFailedSaveIsReportedAndChangesNothing() {
        fill()
        val before = use { it.everything() }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { database ->
            listOf("tasks", "lists", "notes", "checklist_items").forEach { table ->
                listOf("INSERT", "UPDATE", "DELETE").forEach {
                    database.execSQL(
                        "CREATE TRIGGER fail_${it}_$table BEFORE $it ON $table BEGIN SELECT RAISE(ABORT, 'full'); END"
                    )
                }
            }
        }

        assertSaved(before) { source ->
            assertNull(source.add(Task("New")))
            assertNull(source.addList("New"))
            assertNull(source.add(Note("New")))
            assertFalse(source.changeTask(1) { it.copy(title = "Changed") })
            assertFalse(source.changeList(1) { it.copy(name = "Changed") })
            assertFalse(source.change(Note("Changed", id = 1)))
            assertFalse(source.changeNote(1) { it.copy(title = "Changed") })
            val new = NewNote()
            assertFalse(source.write(new, "New", ""))
            assertEquals(0L, new.id)
            assertFalse(source.deleteNote(NewNote(1)))
            assertFalse(source.deleteTask(1))
            assertFalse(source.deleteList(1))
            assertFalse(source.deleteNote(1))
        }
        assertEquals(emptyList<String>(), copies())
    }

    /** The note itself could be saved, but not its checklist, so neither is. */
    @Test
    fun aNoteIsSavedWithAllOfItsChecklistOrNotAtAll() {
        fill()
        val before = use { it.everything() }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL(
                "CREATE TRIGGER fail BEFORE INSERT ON checklist_items WHEN NEW.place = 1 " +
                    "BEGIN SELECT RAISE(ABORT, 'full'); END"
            )
        }
        val checklist = listOf(ChecklistItem("One"), ChecklistItem("Two"))

        assertSaved(before) {
            assertNull(it.add(Note("New", checklist = checklist)))
            assertFalse(it.change(Note("Changed", checklist = checklist, id = 1)))
        }
    }

    @Test
    fun aFileThatCannotBeOpenedGivesInvalidAndThrowsNothing() {
        // The folder of the database is a file.
        val blocked = File(folder.newFile("blocked"), "tasks.db")
        useTasks(blocked) { source ->
            assertEquals(unreadable, source.everything())
            assertNull(source.add(Task("New")))
            assertNull(source.addList("New"))
            assertNull(source.add(Note("New")))
        }
    }

    /** It is no damage that SQLite knows, so the database stays. */
    @Test
    fun aValueThatIsNotValidGivesInvalidAndIsNotLogged() {
        fill()
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE tasks SET date = 'my secret'")
        }
        val before = file.readBytes()

        use { source ->
            assertEquals(DataResult.Invalid, source.tasks.first())
            assertTrue(source.lists.first() is DataResult.Ok)
        }

        assertArrayEquals(before, file.readBytes())
        val log = ShadowLog.getLogsForTag("Breu").joinToString { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertNotEquals("", log)
        assertFalse(log, "secret" in log)
    }

    /** Runs [block] with everything that one screen gets from [flow], in order, until the block ends. */
    private suspend fun <T> whileListening(flow: Flow<T>, block: suspend (ReceiveChannel<T>) -> Unit) =
        withTimeout(30_000) {
            val seen = Channel<T>(Channel.UNLIMITED)
            val screen = launch { flow.collect(seen::send) }
            block(seen)
            screen.cancelAndJoin()
        }

    /** Enough for a file of many pages. */
    private fun fill() = use { source ->
        source.addList("Home")
        repeat(100) { source.add(Task("Task $it " + "with a long title ".repeat(20), listId = 1)) }
        repeat(20) { source.add(Note("Note $it", "Text ".repeat(300), listOf(ChecklistItem("Item")))) }
    }

    private fun copies() = folder.root.list().orEmpty().filter { "corrupt" in it }.sorted()

    private val damages = mapOf<String, (File) -> Unit>(
        "Another content" to { it.writeText("Not a database. ".repeat(500)) },
        "Only the first half" to { file ->
            RandomAccessFile(file, "rw").use { it.setLength(file.length() / 2) }
        },
        "Everything after the first page is noise" to { file ->
            RandomAccessFile(file, "rw").use {
                it.seek(4096)
                it.write(ByteArray((file.length() - 4096).toInt()) { byte -> (byte * 31 + 7).toByte() })
            }
        }
    )

    /** A background that begins with what was asked last, once it is told to [start]. */
    private class LastOneFirst :
        CoroutineDispatcher(),
        AutoCloseable {
        private val waiting = ArrayDeque<Runnable>()
        private val started = CountDownLatch(1)
        private val thread = Executors.newSingleThreadExecutor()

        fun start() = started.countDown()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            synchronized(waiting) { waiting.addLast(block) }
            thread.execute {
                started.await()
                synchronized(waiting) { waiting.removeLast() }.run()
            }
        }

        override fun close() {
            start()
            thread.shutdown()
        }
    }
}
