package dev.migpbor.breu.data.export

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutImport
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.toExport
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SavedChoices
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.focus.FocusSource
import dev.migpbor.breu.data.focus.PauseLength
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.tasks.ChecklistItem
import dev.migpbor.breu.data.tasks.Note
import dev.migpbor.breu.data.tasks.ReminderSource
import dev.migpbor.breu.data.tasks.Task
import dev.migpbor.breu.data.tasks.TasksAndNotes
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.data.tasks.useTasks
import dev.migpbor.breu.data.themes.ThemesSource
import dev.migpbor.breu.platform.DefaultApps
import dev.migpbor.breu.ui.theme.CustomThemeFormat
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.shown
import dev.migpbor.breu.ui.theme.toJson
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog

/** The whole import, from the file that the user chose to the files of Breu, at 8:00 of [DAY]. */
@RunWith(AndroidJUnit4::class)
class ImportSourceTest {
    @get:Rule
    val breu = TemporaryFolder()

    @get:Rule
    val chosen = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()
    private val alarms
        get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtMs }
    private val notifications
        get() = app.getSystemService(NotificationManager::class.java).activeNotifications
            .mapNotNull { it.notification.extras.getString("android.title") }.filter { it in Titles }
    private lateinit var documents: FakeDocuments
    private var now = millis(DAY.atTime(8, 0))

    @Before
    fun setUp() {
        documents = FakeDocuments.setUp(chosen.root)
    }

    private fun millis(time: LocalDateTime) = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** What one process of Breu has. */
    private class Breu(
        val import: ImportSource,
        val export: ExportSource,
        val layouts: LayoutStore,
        val favorites: FavoritesSource,
        val focus: FocusSource,
        val themes: ThemesSource<Theme>,
        val tasks: TasksSource,
        val reminders: ReminderSource
    ) {
        /** Null for what cannot be read. */
        suspend fun everything(): Everything = Everything(
            checkNotNull(layouts.saved()),
            favorites.saved(),
            focus.saved(),
            themes.saved(),
            (tasks.all() as? DataResult.Ok)?.value
        )
    }

    private data class Everything(
        val layout: Layout,
        val favorites: DataResult<String>,
        val focus: DataResult<String>,
        val themes: DataResult<String>,
        val tasks: TasksAndNotes?
    )

    /** As a phone that runs out of space, or a process that ends, right at this part. */
    private class Failing(private val part: SavedChoices, private val fail: () -> Boolean) : SavedChoices by part {
        override suspend fun replace(saved: String) = !fail() && part.replace(saved)
    }

    private class ProcessEnded : Error()

    /** @param failsAt the part that cannot be saved, or null. With [ends], the process ends there instead. */
    private fun <T> use(failsAt: ExportedData? = null, ends: Boolean = false, block: suspend (Breu) -> T): T =
        useTasks(File(breu.root, "tasks.db")) { tasks ->
            val job = SupervisorJob()
            val scope = CoroutineScope(Dispatchers.IO + job)
            var hasFailed = false
            fun failing(part: ExportedData): () -> Boolean = {
                val fails = part == failsAt && !hasFailed
                if (fails) hasFailed = true
                if (fails && ends) throw ProcessEnded()
                fails
            }

            val layouts = LayoutStore(File(breu.root, "layout.json"), { app.modules }, scope)
            val layout = LayoutImport(layouts) { app.modules }
            val favorites = FavoritesSource(AppsSource(app, scope), File(breu.root, "favorites.json"), scope)
            val order = OwnOrderSource(File(breu.root, "library_order.json"), scope)
            val focus = FocusSource(AppsSource(app, scope), DefaultApps(app), File(breu.root, "focus.json"), scope)
            val themes = ThemesSource(File(breu.root, "themes"), CustomThemeFormat, Dispatchers.IO)
            lateinit var import: ImportSource
            val reminders = ReminderSource(
                app,
                File(breu.root, "reminders.json"),
                tasks,
                isOn = layouts.layout.map { it.instances.any { module -> module.moduleId == "tasks" } },
                scope,
                settleImport = { import.settle() },
                openTasks = { Intent("open the tasks") },
                currentMillis = { now }
            )
            val failsAtLayout = failing(ExportedData.Layout)
            import = ImportSource(
                app,
                object : LayoutToImport by layout {
                    override suspend fun replace(saved: String?, key: String) =
                        !failsAtLayout() && layout.replace(saved, key)

                    override suspend fun putBack(key: String) = !failsAtLayout() && layout.putBack(key)
                },
                Failing(favorites, failing(ExportedData.Favorites)),
                Failing(order, failing(ExportedData.LibraryOrder)),
                Failing(focus, failing(ExportedData.Focus)),
                Failing(themes, failing(ExportedData.CustomThemes)),
                tasks,
                reminders,
                File(breu.root, "import_pending.json"),
                File(breu.root, "import_kept.json"),
                scope
            )
            val export = ExportSource(
                app,
                { layouts.saved()?.let { DataResult.Ok(it.toExport(app.modules)) } ?: DataResult.Invalid },
                favorites,
                order,
                focus,
                themes,
                tasks,
                Dispatchers.IO
            )
            try {
                block(Breu(import, export, layouts, favorites, focus, themes, tasks, reminders))
            } finally {
                job.cancelAndJoin()
            }
        }

    private fun fixture(version: Int) = checkNotNull(javaClass.getResource("/export/version_$version.json")).readText()

    private fun sectionOf(text: String, name: String) =
        Json.parseToJsonElement(text).jsonObject.getValue("sections").jsonObject.getValue(name).toString()

    private fun file(text: String): Uri =
        documents.create("breu.json").also { File(chosen.root, "breu.json").writeText(text) }

    private fun saveInBreu(name: String, text: String) = File(breu.root, name).writeText(text)

    /** What the phone had before. Its first two tasks already have what an update of the reminders did with them. */
    private fun fill() {
        saveInBreu(
            "layout.json",
            """{"version":16,"theme":"Dark","themeId":"reticula","pages":[{"id":"mine","name":"Minha","modules":[
            {"id":"widget_1","moduleId":"widget","settings":{"widget_id":"4242"},"size":{"rows":9}},
            {"id":"tasks_1","moduleId":"tasks","settings":{"list":"1"},"size":{"rows":9}}]}]}"""
        )
        saveInBreu(
            "favorites.json",
            """{"version":2,"entries":[{"type":"app","pin":{"packageName":"com.mine","activityName":"M"}}]}"""
        )
        saveInBreu("library_order.json", """{"books":["primary:Mine.epub"],"gone":[]}""")
        saveInBreu("focus.json", MY_FOCUS)
        File(breu.root, "themes").mkdir()
        saveInBreu("themes/mine.json", Mine.toJson())
        use {
            val list = it.tasks.addList("Minha lista")
            it.tasks.add(Task(SHOWN, date = DAY, time = LocalTime.of(8, 30), listId = list))
            it.tasks.add(Task(WAITING, date = DAY, time = LocalTime.of(10, 0)))
            it.tasks.add(Note("Minha nota", "Texto", listOf(ChecklistItem("Item", true))))
            it.reminders.update()
            now = millis(DAY.atTime(8, 45))
            it.reminders.update()
        }
        assertEquals(listOf(SHOWN), notifications)
        assertEquals(listOf(millis(DAY.atTime(10, 0))), alarms)
    }

    private val files
        get() = breu.root.listFiles().orEmpty().filter { it.name.endsWith(".json") && "import_" !in it.name }
            .associate { it.name to it.readText() }

    private suspend fun Breu.import(text: String): ReplaceResult {
        val check = import.examine(file(text))
        assertTrue("$check", check is ImportCheck.Valid)
        return import.replaceWith(check as ImportCheck.Valid)
    }

    @Test
    fun everyVersionReplacesEverythingAndCanBeUndone() {
        for (version in 1..ExportSource.VERSION) {
            breu.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
            now = millis(DAY.atTime(8, 0))
            fill()
            val before = use { it.everything() }
            use {
                val check = it.import.examine(file(fixture(version))) as ImportCheck.Valid
                val hasFocus = version >= FIRST_WITH_FOCUS
                val themes = if (version >= FIRST_WITH_THEMES) 1 else null
                assertEquals(
                    ImportContents(1, themes, true, true, hasFocus, tasks = 2, lists = 2, notes = 2),
                    check.contents
                )
                assertEquals("Only read so far", before, it.everything())
                assertEquals(ReplaceResult.Done, it.import.replaceWith(check))
            }
            // The next process, and the file is the same but for its version and what it did not have.
            use {
                if (version < FIRST_WITH_FOCUS) {
                    assertEquals(before.focus, it.everything().focus)
                } else if (version < FIRST_WITH_PAUSE) {
                    assertEquals(PauseLength.Medium, (it.focus.groups.first() as DataResult.Ok).value.pause)
                }
                if (version < FIRST_WITH_PAUSE) {
                    assertTrue(it.focus.replace(sectionOf(fixture(FIRST_WITH_PAUSE), "focus")))
                }
                if (version < FIRST_WITH_THEMES) {
                    assertEquals(before.themes, it.everything().themes)
                    assertTrue(it.themes.replace(sectionOf(fixture(FIRST_WITH_THEMES), "custom_themes")))
                }
                assertEquals(ExportResult.Saved, it.export.save(documents.create("again.json")))
                val current = fixture(ExportSource.VERSION).trimEnd()
                assertEquals(
                    current.replace("widget_1", "widget_2").replace("tasks_1", "tasks_2"),
                    File(chosen.root, "again.json").readText()
                )
                if (version < FIRST_WITH_FOCUS) assertTrue(it.focus.replace(MY_FOCUS))
                if (version < FIRST_WITH_THEMES) {
                    assertTrue(it.themes.replace((before.themes as DataResult.Ok).value))
                }
                assertEquals(ReplaceResult.Done, it.import.undo())
                assertEquals(before, it.everything())
            }
            use {
                assertEquals(before, it.everything())
                assertEquals("Only one step back", ReplaceResult.NothingKept, it.import.undo())
            }
        }
    }

    @Test
    fun whatCannotBeReadWholeIsNeverAccepted() {
        fill()
        val good = fixture(ExportSource.VERSION)
        fun without(old: String, new: String): String {
            assertTrue(old, old in good)
            return good.replaceFirst(old, new)
        }

        val damaged = listOf(
            "",
            "[]",
            "null",
            "not a file of Breu",
            good.dropLast(10),
            "{}",
            """{"version":2}""",
            """{"version":2,"sections":{}}""",
            """{"version":2,"sections":{"later":[]}}""",
            """{"version":2,"sections":{"tasks":null}}""",
            """{"version":"2","sections":{"tasks":[]}}""",
            """{"version":0,"sections":{"tasks":[]}}""",
            """{"version":2,"sections":{"favorites":[]}}""",
            """{"version":2,"sections":{"library_order":{"books":7}}}""",
            """{"version":3,"sections":{"focus":{"marks":7}}}""",
            """{"version":3,"sections":{"focus":{"marks":[{"mark":"paused"}]}}}""",
            without("\"mark\": \"paused\"", "\"mark\": \"hidden\""),
            without("\"pause_seconds\": 20", "\"pause_seconds\": \"long\""),
            """{"version":2,"sections":{"layout":{}}}""",
            """{"version":6,"sections":{"custom_themes":{}}}""",
            """{"version":6,"sections":{"custom_themes":[7]}}""",
            without("\"id\": \"minha-fresta\"", "\"id\": \"../layout\""),
            without("\"id\": \"minha-fresta\"", "\"id\": \"fresta\""),
            without("\"name\": \"Minha Fresta\"", "\"name\": \" \""),
            without("\"mutedText\": \"#B3B3B3\"", "\"mutedText\": \"#FF0000\""),
            without("\"2026-12-30\"", "\"2026-13-30\""),
            without("\"09:00\"", "\"late\""),
            without("\"Blue\"", "\"Pink\""),
            without("\"list\": 1\n", "\"list\": 9\n"),
            without("\"id\": 2", "\"id\": 1"),
            without("\"id\": 2", "\"id\": ${Long.MAX_VALUE}"),
            """{"version":2,"sections":{"notes":${"[".repeat(200_000)}${"]".repeat(200_000)}}}"""
        )
        val newer = listOf(
            without("\"version\": ${ExportSource.VERSION}", "\"version\": ${ExportSource.VERSION + 1}"),
            """{"version":99,"another":"form"}"""
        )
        val before = files
        use {
            val everything = it.everything()
            damaged.forEach { text -> assertEquals(text.take(80), ImportCheck.Invalid, it.import.examine(file(text))) }
            newer.forEach { text -> assertEquals(ImportCheck.Newer, it.import.examine(file(text))) }
            val huge = file(good + " ".repeat(ImportSource.MAX_BYTES - good.encodeToByteArray().size + 1))
            assertEquals(ImportCheck.TooLarge, it.import.examine(huge))
            documents.create("latin.json").let { latin ->
                File(chosen.root, "latin.json").writeBytes(good.toByteArray(Charsets.ISO_8859_1))
                assertEquals("Not UTF-8", ImportCheck.Invalid, it.import.examine(latin))
            }
            documents.canOpen = false
            assertEquals(ImportCheck.NotOpened, it.import.examine(file(good)))
            assertEquals(everything, it.everything())
        }
        assertEquals(before, files)
    }

    @Test
    fun aFileAsLargeAsAllowedIsAccepted() {
        val good = fixture(ExportSource.VERSION)
        val file = file(good + " ".repeat(ImportSource.MAX_BYTES - good.encodeToByteArray().size))
        assertTrue(use { it.import.examine(file) } is ImportCheck.Valid)
    }

    /** Makes the save of the notes fail, after the tasks and the lists were already replaced. */
    private fun breakNotes() = SQLiteDatabase.openDatabase(
        File(breu.root, "tasks.db").path,
        null,
        SQLiteDatabase.OPEN_READWRITE
    ).use {
        it.execSQL("CREATE TRIGGER full BEFORE INSERT ON notes BEGIN SELECT RAISE(ABORT, 'full'); END")
    }

    @Test
    fun aFailureAtAnyPartLeavesEverythingAsItWas() {
        fill()
        val before = use { it.everything() }
        val saved = files
        for (part in ExportedData.entries - ExportedData.TasksAndNotes) {
            use(failsAt = part) {
                assertEquals(
                    "$part",
                    ReplaceResult.NotSaved(isPutBack = true),
                    it.import(fixture(ExportSource.VERSION))
                )
                assertEquals("$part", before, it.everything())
            }
            assertEquals("$part, and the reminders", saved, files)
        }
        breakNotes()
        use { assertEquals(ReplaceResult.NotSaved(isPutBack = true), it.import(fixture(ExportSource.VERSION))) }
        assertEquals(before, use { it.everything() })
        assertEquals(saved, files)
        assertEquals("Its notification was never taken away", listOf(SHOWN), notifications)
        assertEquals(listOf(millis(DAY.atTime(10, 0))), alarms)
    }

    @Test
    fun aFailureOfTheWayBackLeavesTheImport() {
        fill()
        val before = use { it.everything() }
        use { assertEquals(ReplaceResult.Done, it.import(fixture(ExportSource.VERSION))) }
        val imported = use { it.everything() }
        for (part in ExportedData.entries - ExportedData.TasksAndNotes) {
            use(failsAt = part) {
                assertEquals("$part", ReplaceResult.NotSaved(isPutBack = true), it.import.undo())
                assertEquals("$part", imported, it.everything())
            }
        }
        use {
            assertEquals("It can be tried again", ReplaceResult.Done, it.import.undo())
            assertEquals(before, it.everything())
        }
    }

    /** Also for a second import, which must not lose the way back of the first one. */
    @Test
    fun theNextStartPutsBackWhatWasHalfway() {
        fill()
        val before = use { it.everything() }
        use { assertEquals(ReplaceResult.Done, it.import(fixture(ExportSource.VERSION))) }
        val imported = use { it.everything() }
        val other = fixture(ExportSource.VERSION).replace("Pagar a conta", "Outra").replace("com.mapas", "com.outra")
        for (part in ExportedData.entries - ExportedData.TasksAndNotes) {
            for (change in listOf<suspend (Breu) -> Unit>({ it.import(other) }, { it.import.undo() })) {
                val end = runCatching { use(failsAt = part, ends = true) { change(it) } }.exceptionOrNull()
                assertTrue("$end", end is ProcessEnded)
                if (part == ExportedData.Layout) assertNotEquals("Halfway", imported, use { it.everything() })
                use {
                    it.import.settle()
                    assertEquals("$part", imported, it.everything())
                }
            }
        }
        use {
            assertEquals(ReplaceResult.Done, it.import.undo())
            assertEquals(before, it.everything())
        }
    }

    /** The layout was saved, so all of it counts, although the process ended before the rest. */
    @Test
    fun anImportThatEndedAfterItsLastSaveStaysAndCanBeUndone() {
        fill()
        val before = use { it.everything() }
        use {
            assertTrue(File(breu.root, "import_kept.json.tmp").mkdir())
            assertEquals(ReplaceResult.Done, it.import(fixture(ExportSource.VERSION)))
        }
        val imported = use { it.everything() }
        assertTrue(File(breu.root, "import_kept.json.tmp").deleteRecursively())
        use {
            it.import.settle()
            assertEquals(imported, it.everything())
            assertEquals(ReplaceResult.Done, it.import.undo())
            assertEquals(before, it.everything())
        }
    }

    @Test
    fun withoutRoomForTheCopyNothingIsReplaced() {
        fill()
        val before = use { it.everything() }
        assertTrue(File(breu.root, "import_pending.json.tmp").mkdir())
        use {
            assertEquals(ReplaceResult.NotSaved(isPutBack = true), it.import(fixture(ExportSource.VERSION)))
            assertEquals(before, it.everything())
        }
    }

    @Test
    fun whatCannotBeKeptIsNotReplaced() {
        fill()
        saveInBreu("favorites.json", "{")
        saveInBreu("library_order.json", "[")
        saveInBreu("focus.json", "{")
        saveInBreu("themes/other.json", "{")
        val before = files
        use {
            assertEquals(
                ReplaceResult.Unreadable(
                    listOf(
                        ExportedData.CustomThemes,
                        ExportedData.Favorites,
                        ExportedData.LibraryOrder,
                        ExportedData.Focus
                    )
                ),
                it.import(fixture(ExportSource.VERSION))
            )
            assertEquals("What the file does not have does not matter", ReplaceResult.Done, it.import(ONLY_NOTES))
        }
        assertEquals(before["favorites.json"], files["favorites.json"])
    }

    /** On a phone that never had the theme, and on the one that has it. */
    @Test
    fun aCustomThemeInUseComesBackWithItsPages() {
        val inUse = Mine.copy(id = "in-use", name = "Em uso")
        fill()
        use {
            assertTrue(it.themes.save(inUse))
            assertTrue(it.layouts.update { layout -> layout.copy(themeId = inUse.id) })
            assertEquals(ExportResult.Saved, it.export.save(documents.create("mine.json")))
        }
        val exported = File(chosen.root, "mine.json").readText()
        for (hasIt in listOf(false, true)) {
            if (!hasIt) breu.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
            val before = use {
                // A start of Breu saves the first layout of a new install.
                it.layouts.layout.first()
                it.everything()
            }
            use { assertEquals(ReplaceResult.Done, it.import(exported)) }
            use {
                val layout = it.everything().layout
                assertEquals(inUse.id, layout.themeId)
                assertEquals(inUse, it.themes.shown(layout.themeId).first())
                assertEquals(listOf("Minha"), layout.pages.map { page -> page.name })
                assertEquals(ReplaceResult.Done, it.import.undo())
                assertEquals(before, it.everything())
            }
        }
    }

    @Test
    fun aMissingSectionLeavesItsDataAsItIs() {
        fill()
        val before = use { it.everything() }
        use {
            val check = it.import.examine(file(ONLY_NOTES)) as ImportCheck.Valid
            assertEquals(ImportContents(notes = 1), check.contents)
            assertEquals(ReplaceResult.Done, it.import.replaceWith(check))
            val after = it.everything()
            assertEquals(before.favorites, after.favorites)
            assertEquals(before.focus, after.focus)
            assertEquals(before.themes, after.themes)
            assertEquals(before.layout, after.layout.copy(imported = null))
            assertEquals(before.tasks?.tasks to before.tasks?.lists, after.tasks?.tasks to after.tasks?.lists)
            assertEquals(listOf("Só uma"), after.tasks?.notes?.map { note -> note.title })
            assertEquals(ReplaceResult.Done, it.import.undo())
            assertEquals(before, it.everything())
        }
    }

    /** Android has room for such a text, but never gives it back, and then no note could be read any more. */
    @Test
    fun aNoteThatAndroidCannotReadAgainIsNotSaved() {
        fill()
        val before = use { it.everything() }
        val long = ONLY_NOTES.replace("Texto", "x".repeat(5_000_000))
        use { it.import(long) }
        assertTrue("Everything can still be read", use { it.everything().tasks } != null)
        assertEquals(before.tasks?.tasks, use { it.everything().tasks?.tasks })
    }

    @Test
    fun anImportedTaskRemindsAndAReplacedOneDoesNot() {
        fill()
        use {
            assertEquals(ReplaceResult.Done, it.import(REMINDERS))
            assertEquals("The one from before is gone", emptyList<String>(), notifications)
            assertEquals(listOf(millis(DAY.atTime(11, 0))), alarms)

            now = millis(DAY.atTime(10, 0))
            it.reminders.update()
            assertEquals("Replaced, or already past when it came", emptyList<String>(), notifications)
            now = millis(DAY.atTime(11, 0))
            it.reminders.update()
            assertEquals(listOf(IMPORTED), notifications)

            now = millis(DAY.atTime(9, 0))
            assertEquals(ReplaceResult.Done, it.import.undo())
            assertEquals(emptyList<String>(), notifications)
            assertEquals("The one from before is back", listOf(millis(DAY.atTime(10, 0))), alarms)
        }
    }

    private fun endHalfway() {
        val end = runCatching {
            use(failsAt = ExportedData.Layout, ends = true) { it.import(REMINDERS) }
        }.exceptionOrNull()
        assertTrue("$end", end is ProcessEnded)
        // The time of the one that waited passed meanwhile.
        now = millis(DAY.atTime(10, 30))
    }

    /** As the receiver of the alarms does, and as Breu does when it comes on screen. Nobody else settles the import. */
    @Test
    fun theRemindersOfTheNextProcessWaitForWhatWasHalfway() {
        val starts = listOf<suspend (Breu) -> Unit>({ it.reminders.update() }, { it.reminders.follow() })
        for (start in starts) {
            breu.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
            app.getSystemService(NotificationManager::class.java).cancelAll()
            now = millis(DAY.atTime(8, 0))
            fill()
            val before = use { it.everything() }
            endHalfway()
            use {
                start(it)
                withTimeout(10_000) { while (WAITING !in notifications) delay(5) }
                assertEquals("The missed one, and the one of before", setOf(SHOWN, WAITING), notifications.toSet())
                assertEquals(before, it.everything())
            }
            assertEquals("Nothing of the file", emptyList<Long>(), alarms)
        }
    }

    @Test
    fun nothingRemindsWhileItCannotBePutBack() {
        fill()
        endHalfway()
        breakNotes()
        val saved = files
        use {
            it.reminders.update()
            assertEquals(listOf(SHOWN), notifications)
            assertEquals("Not the one of the file", listOf(millis(DAY.atTime(10, 0))), alarms)
        }
        assertEquals(saved, files)
        SQLiteDatabase.openDatabase(File(breu.root, "tasks.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("DROP TRIGGER full")
        }
        use {
            it.reminders.update()
            assertEquals(setOf(SHOWN, WAITING), notifications.toSet())
        }
    }

    @Test
    fun theLogHasNothingOfTheUser() {
        fill()
        use {
            it.import.examine(file(fixture(ExportSource.VERSION).replace("2026-12-30", "Pagar amanhã")))
            it.import.examine(file(fixture(ExportSource.VERSION).dropLast(5)))
            documents.canOpen = false
            it.import.examine(file(fixture(ExportSource.VERSION)))
        }
        val logs = ShadowLog.getLogs().filter { it.tag == "Breu" }
            .map { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertEquals(3, logs.count { "The file to import" in it })
        assertEquals(emptyList<String>(), logs.filter { "Pagar" in it || "breu.json" in it })
    }

    private companion object {
        /** The first version of the file with the focus apps. */
        const val FIRST_WITH_FOCUS = 3

        /** The first version of the file with how long the pause is. */
        const val FIRST_WITH_PAUSE = 4

        /** The first version of the file with the custom themes. */
        const val FIRST_WITH_THEMES = 6
        val Mine = DefaultTheme.copy(id = "mine", name = "Meu", spacing = DefaultTheme.spacing.copy(medium = 12.dp))
        const val MY_FOCUS =
            """{"marks":[{"app":{"packageName":"com.mine","activityName":"M"},"mark":"paused"}]}"""
        val DAY: LocalDate = LocalDate.of(2026, 12, 28)
        const val SHOWN = "Já avisada"
        const val WAITING = "Ainda espera"
        const val IMPORTED = "Do arquivo"
        const val PAST = "Já passou"
        val Titles = listOf(SHOWN, WAITING, IMPORTED, PAST)
        const val ONLY_NOTES =
            """{"version":2,"sections":{"notes":[{"title":"Só uma","text":"Texto","checklist":[]}]}}"""
        const val REMINDERS = """{"version":2,"sections":{"tasks":[
            {"title":"$PAST","done":false,"date":"2026-12-28","time":"08:00"},
            {"title":"$IMPORTED","done":false,"date":"2026-12-28","time":"11:00"},
            {"title":"$WAITING","done":true,"date":"2026-12-28","time":"10:00"}]}}"""
    }
}
