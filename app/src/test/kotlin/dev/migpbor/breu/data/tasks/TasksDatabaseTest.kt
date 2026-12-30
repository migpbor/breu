package dev.migpbor.breu.data.tasks

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/**
 * The databases in the folder `tasks` of the test resources, one for each version, are as that version of Breu saved
 * them. A released one must never change. Room refuses to open a database whose tables are not the ones of its version,
 * so a change of the tables fails here until it has a new version, a migration and a database of that version.
 */
@RunWith(AndroidJUnit4::class)
class TasksDatabaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "tasks.db")

    @Test
    fun everyVersionOpensWithWhatItHas() = (1..TasksDatabase.VERSION).forEach { version ->
        saveAs(version)

        useTasks(file) { source ->
            assertEquals(
                "The tasks of version $version",
                DataResult.Ok(
                    listOf(
                        Task(
                            "Pagar a conta",
                            false,
                            LocalDate.of(2026, 12, 30),
                            LocalTime.of(9, 0),
                            listId = 1,
                            id = 1
                        ),
                        Task("Ler", isDone = true, id = 2)
                    )
                ),
                source.tasks.first()
            )
            assertEquals(
                "The lists of version $version",
                DataResult.Ok(listOf(TaskList("Casa", ListColor.Blue, 1), TaskList("Estudo", ListColor.Gray, 2))),
                source.lists.first()
            )
            assertEquals(
                "The notes of version $version",
                DataResult.Ok(
                    listOf(
                        Note("Viagem", "Sair cedo", listOf(ChecklistItem("Mala", true), ChecklistItem("Livro")), id = 1)
                    )
                ),
                source.notes.first()
            )
            assertNotNull("A new task in version $version", source.add(Task("Nova")))
        }
    }

    /** The build writes the file of the current version again, so only this finds a change in it. */
    @Test
    fun everyVersionHasItsSchema() {
        val schemas = File("schemas/${TasksDatabase::class.qualifiedName}")
        assertEquals(
            (1..TasksDatabase.VERSION).associate { "$it.json" to hashIn(statements(it).joinToString("\n")) },
            schemas.listFiles().orEmpty().associate { it.name to hashIn(it.readText()) }
        )
    }

    /** A database that is not damaged is never replaced, also when this version cannot read it. */
    @Test
    fun aNewerDatabaseStaysAsItIs() {
        saveAs(1)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.version = 1_000 }
        val before = file.readBytes()

        useTasks(file) { source ->
            assertEquals(DataResult.Invalid, source.tasks.first())
            assertEquals(null, source.add(Task("Nova")))
            assertEquals(DataResult.Invalid, source.tasks.first())
        }

        assertEquals(before.toList(), file.readBytes().toList())
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().filter { "corrupt" in it })
    }

    private fun saveAs(version: Int) {
        SQLiteDatabase.deleteDatabase(file)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            statements(version).forEach(database::execSQL)
        }
    }

    private fun statements(version: Int): List<String> {
        val resource = javaClass.getResource("/tasks/$version.sql")
        assertNotNull("The database of version $version, in the test resources", resource)
        return resource!!.readText().lines().filter { it.isNotBlank() }
    }

    private fun hashIn(text: String) = Regex("[0-9a-f]{32}").find(text)?.value
}

/** Opens [file] as a new process of the app would, and closes it at the end. */
internal fun <T> useTasks(
    file: File,
    background: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (TasksSource) -> T
): T = runBlocking {
    val job = SupervisorJob()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val source = TasksSource(
        context,
        file,
        CoroutineScope(background + job)
    )
    try {
        block(source)
    } finally {
        job.cancelAndJoin()
        source.close()
    }
}
