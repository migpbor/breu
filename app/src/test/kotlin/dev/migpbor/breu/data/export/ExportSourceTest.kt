package dev.migpbor.breu.data.export

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.toExport
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.focus.FocusSource
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.ListColor
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.data.tasks.useTasks
import dev.migpbor.breu.data.themes.ThemesSource
import dev.migpbor.breu.platform.DefaultApps
import dev.migpbor.breu.ui.theme.CustomThemeFormat
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.toJson
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

/** The whole export, from the files of Breu to the one that the user chose. */
@RunWith(AndroidJUnit4::class)
class ExportSourceTest {
    @get:Rule
    val breu = TemporaryFolder()

    @get:Rule
    val chosen = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private lateinit var documents: FakeDocuments

    @Before
    fun setUp() {
        documents = FakeDocuments.setUp(chosen.root)
    }

    private fun fixture(version: Int) =
        checkNotNull(javaClass.getResource("/export/version_$version.json")) { "No fixture for version $version" }
            .readText()

    private fun save(name: String, text: String) = File(breu.root, name).writeText(text)

    /** Opens everything as a new process of the app would, and closes it at the end. */
    private fun <T> use(block: suspend (ExportSource, TasksSource) -> T): T =
        useTasks(File(breu.root, "tasks.db")) { tasks ->
            val job = SupervisorJob()
            val scope = CoroutineScope(Dispatchers.IO + job)
            val layouts = LayoutStore(File(breu.root, "layout.json"), { app.modules }, scope)
            try {
                val source = ExportSource(
                    app,
                    layout = {
                        layouts.saved()?.let { DataResult.Ok(it.toExport(app.modules)) } ?: DataResult.Invalid
                    },
                    FavoritesSource(AppsSource(app, scope), File(breu.root, "favorites.json"), scope),
                    OwnOrderSource(File(breu.root, "library_order.json"), scope),
                    FocusSource(AppsSource(app, scope), DefaultApps(app), File(breu.root, "focus.json"), scope),
                    ThemesSource(File(breu.root, "themes"), CustomThemeFormat, Dispatchers.IO),
                    tasks,
                    Dispatchers.IO
                )
                block(source, tasks)
            } finally {
                job.cancelAndJoin()
            }
        }

    /** What a phone in use has, also what must never leave it. */
    private fun fill() {
        save("layout.json", LAYOUT)
        save("favorites.json", FAVORITES)
        save("library_order.json", """{"books":["primary:Books/Helena.epub","primary:Books/Iracema.epub"],"gone":[]}""")
        save("focus.json", FOCUS)
        File(breu.root, "themes").mkdir()
        save("themes/minha-fresta.json", MyTheme.toJson())
        save("folders.json", """{"koreader":"content://documents/tree/primary%3Asecret","books":[]}""")
        use { _, tasks ->
            tasks.addList("Casa")
            val study = checkNotNull(tasks.addList("Estudo"))
            tasks.changeList(study) { it.copy(color = ListColor.Gray) }
            tasks.add(Task("Pagar a conta", date = LocalDate.of(2026, 12, 30), time = LocalTime.of(9, 0), listId = 1))
            tasks.add(Task("Ler \"Helena\"", isDone = true))
            tasks.add(
                Note("Viagem", "Sair cedo\nLevar água", listOf(ChecklistItem("Mala", true), ChecklistItem("Livro")))
            )
            tasks.add(Note("", "Só texto"))
        }
    }

    private val files
        get() = chosen.root.listFiles().orEmpty().associate { it.name to it.readText() }

    /** When this fails, raise [ExportSource.VERSION] and add a new file. Never change one that is already there. */
    @Test
    fun theFormatIsTheOneOfItsVersion() {
        fill()
        val file = documents.create("breu.json")
        assertEquals(ExportResult.Saved, use { source, _ -> source.save(file) })
        assertEquals(mapOf("breu.json" to fixture(ExportSource.VERSION).trimEnd()), files)
    }

    @Test
    fun whatIsValidOnlyOnThisPhoneStaysHere() {
        fill()
        val file = documents.create("breu.json")
        use { source, _ -> source.save(file) }
        val text = files.getValue("breu.json")
        val here = listOf(
            "widget_id",
            "4242",
            "secret",
            "previous",
            "removed",
            "imported",
            "from_before",
            "before_import",
            "unknown_answer"
        )
        for (private in here) {
            assertTrue("$private is on the phone", private in LAYOUT + File(breu.root, "folders.json").readText())
            assertFalse(private, private in text)
        }
    }

    /** What is in the first version can still be put in the place of what a phone has. */
    @Test
    fun theSectionsOfVersionOneCanBeRead() {
        val sections = Json.parseToJsonElement(fixture(1)).jsonObject.getValue("sections").jsonObject
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val favorites = FavoritesSource(AppsSource(app, scope), File(breu.root, "favorites.json"), scope)
        val order = OwnOrderSource(File(breu.root, "library_order.json"), scope)
        runBlocking {
            assertTrue(favorites.replace(sections.getValue("favorites").toString()))
            assertTrue(order.replace(sections.getValue("library_order").toString()))
            job.cancelAndJoin()
        }
        val layout = Layout.fromJson(sections.getValue("layout").toString())
        assertEquals("persiana", layout.themeId)
        assertEquals(listOf("widget_1", "tasks_1", "future_1"), layout.pages.single().modules.map { it.id })
    }

    @Test
    fun aNewInstallCanBeExportedToo() {
        val file = documents.create("breu.json")
        assertEquals(ExportResult.Saved, use { source, _ -> source.save(file) })
        val sections = Json.parseToJsonElement(files.getValue("breu.json")).jsonObject.getValue("sections").jsonObject
        assertEquals("[]", sections.getValue("tasks").toString())
        assertEquals(
            "${Layout.CURRENT_VERSION}",
            sections.getValue("layout").jsonObject.getValue("version").toString()
        )
    }

    @Test
    fun aFileFromBeforeIsReplacedWhole() {
        val file = documents.create("breu.json")
        File(chosen.root, "breu.json").writeText("x".repeat(100_000))
        assertEquals(ExportResult.Saved, use { source, _ -> source.save(file) })
        Json.parseToJsonElement(files.getValue("breu.json"))
    }

    @Test
    fun aFullDiskLeavesNoFile() {
        fill()
        documents.isFull = true
        val file = documents.create("breu.json")
        assertEquals(ExportResult.NotSaved(isFileLeft = false), use { source, _ -> source.save(file) })
        assertEquals(emptyMap<String, String>(), files)
    }

    @Test
    fun aFileThatCannotBeDeletedIsReported() {
        documents.isFull = true
        documents.canDelete = false
        val file = documents.create("breu.json")
        assertEquals(ExportResult.NotSaved(isFileLeft = true), use { source, _ -> source.save(file) })
        assertEquals(setOf("breu.json"), files.keys)
    }

    /** Only the empty one that the picker has just made goes away. */
    @Test
    fun aFileFromBeforeThatCannotBeOpenedStays() {
        documents.canOpen = false
        val new = documents.create("new.json")
        val old = documents.create("old.json")
        File(chosen.root, "old.json").writeText("before")
        for (file in listOf(new, old)) {
            assertEquals(ExportResult.NotSaved(isFileLeft = false), use { source, _ -> source.save(file) })
        }
        assertEquals(mapOf("old.json" to "before"), files)
    }

    @Test
    fun unreadableDataIsNamedAndNothingIsWritten() {
        val damages = mapOf<ExportedData, () -> Unit>(
            // A folder in the place of the file. One that is only damaged is replaced when Breu opens, with a notice.
            ExportedData.Layout to { File(breu.root, "layout.json").run { delete() && mkdir() } },
            ExportedData.CustomThemes to { save("themes/other.json", "{") },
            ExportedData.Favorites to { save("favorites.json", "{") },
            ExportedData.LibraryOrder to { save("library_order.json", "[") },
            ExportedData.Focus to { save("focus.json", "{") },
            ExportedData.TasksAndNotes to { save("tasks.db", "This is not a database. ".repeat(400)) }
        )
        assertEquals(ExportedData.entries, damages.keys.toList())
        for ((data, damage) in damages) {
            breu.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
            fill()
            damage()
            val new = documents.create("new.json")
            val old = documents.create("old.json")
            File(chosen.root, "old.json").writeText("before")
            assertEquals(listOf(data), use { source, _ -> source.unreadable() })
            for (file in listOf(new, old)) {
                assertEquals(ExportResult.Unreadable(listOf(data)), use { source, _ -> source.save(file) })
            }
            assertEquals("$data", mapOf("old.json" to "before"), files)
        }
    }

    /** A date that is not valid is no damage of the whole database. */
    @Test
    fun oneInvalidTaskIsEnoughToStop() {
        fill()
        SQLiteDatabase.openDatabase(File(breu.root, "tasks.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("UPDATE tasks SET date = 'Pagar amanhã' WHERE id = 1")
        }
        assertEquals(listOf(ExportedData.TasksAndNotes), use { source, _ -> source.unreadable() })
    }

    @Test
    fun theLogHasNothingOfTheUser() {
        fill()
        documents.canDelete = false
        documents.isFull = true
        val file = documents.create("minha vida.json")
        use { source, _ -> source.save(file) }
        val logs = ShadowLog.getLogs().filter { it.tag == "Breu" }
            .map { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertEquals(2, logs.count { "The export could not be" in it })
        assertEquals(emptyList<String>(), logs.filter { "minha" in it || "Pagar" in it })
    }

    private companion object {
        val MyTheme = DefaultTheme.copy(id = "minha-fresta", name = "Minha Fresta")

        const val FOCUS = """{"marks":[
            {"app":{"packageName":"com.mapas","activityName":"com.mapas.Main"},"mark":"essential"},
            {"app":{"packageName":"com.jogo","activityName":"com.jogo.Main"},"mark":"paused"}],"pause_seconds":20}"""

        const val FAVORITES = """{"version":2,"entries":[
            {"type":"app","pin":{"packageName":"com.mapas","activityName":"com.mapas.Main"}},
            {"type":"folder","id":"f1","name":"Trabalho","apps":[
                {"packageName":"com.agenda","activityName":"com.agenda.Main"}]}]}"""

        /** Has a widget, a module of a later version, and pages that are kept only to undo something. */
        const val LAYOUT = """{"version":16,"theme":"Light","themeId":"persiana","start":"dia",
            "shared":{"app_marker":"initial"},
            "pages":[{"id":"dia","name":"Dia","modules":[
                {"id":"widget_1","moduleId":"widget","settings":{"widget_id":"4242","color":true},"size":{"rows":9}},
                {"id":"tasks_1","moduleId":"tasks","settings":{"list":"1"},"size":{"rows":9}},
                {"id":"future_1","moduleId":"future","settings":{"unknown_answer":"7"}}]}],
            "previous":{"version":16,"pages":[{"id":"from_before"}]},
            "imported":{"key":"i","before":{"pages":[{"id":"before_import"}]}},
            "removed":{"key":"k","page":{"id":"dia","modules":[
                {"id":"widget_2","moduleId":"widget","settings":{"widget_id":"4243"}}]},"instanceId":"widget_2"}}"""
    }
}
