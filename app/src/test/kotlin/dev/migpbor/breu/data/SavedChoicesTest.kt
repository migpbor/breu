package dev.migpbor.breu.data

import android.app.Application
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.Favorite
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.QuickAction.OpenApp
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.apps.ShortcutButtonSource
import dev.migpbor.breu.data.apps.SuggestedAppsSource
import dev.migpbor.breu.data.apps.installApp
import dev.migpbor.breu.data.focus.FocusGroup
import dev.migpbor.breu.data.focus.FocusGroups
import dev.migpbor.breu.data.focus.FocusSource
import dev.migpbor.breu.data.folders.FolderChoice
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.BookProgress
import dev.migpbor.breu.data.library.BookPlaces
import dev.migpbor.breu.data.library.LibraryBook
import dev.migpbor.breu.data.library.LibraryCover
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.data.motion.MotionSource
import dev.migpbor.breu.data.search.WebSearchSource
import dev.migpbor.breu.data.tips.Gesture
import dev.migpbor.breu.data.tips.GestureTipsSource
import dev.migpbor.breu.platform.DefaultApps
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * The same for every small file of `data`. The files in the folder `choices` were saved on an emulator by the last
 * version in which each source had its own code for them (commit 90f23a9), so they must never change. The one of the
 * library and the one of the focus apps are newer, and are as their first version saved them.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SavedChoicesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val clock = App("com.google.android.deskclock", "com.android.deskclock.DeskClock", "Clock")
    private val calendar = App("com.google.android.calendar", "com.android.calendar.AllInOneActivity", "Calendar")
    private val contacts =
        App("com.google.android.contacts", "com.android.contacts.activities.PeopleActivity", "Contacts")

    /**
     * @param shown what the screens listen to.
     * @param saved what [shown] gives for the file in `choices`.
     * @param other the text of another valid file, for which [shown] gives [otherShown].
     * @param damaged what [shown] gives while the file is damaged.
     * @param change a choice of the user.
     */
    private class SmallFile<S : SavedChoices>(
        val name: String,
        val open: (File, CoroutineScope) -> S,
        val shown: (S) -> Flow<Any>,
        val saved: Any,
        val other: String,
        val otherShown: Any,
        val damaged: Any,
        val change: suspend (S) -> Unit
    )

    private val book = LibraryBook(
        "content://books/Helena".toUri(),
        "application/epub+zip",
        "Helena",
        author = null,
        LibraryCover.None,
        BookProgress.NotSaved,
        tags = null
    )

    /** Another one each time, because a source saves each gesture once, also when that fails. */
    private var gestures = 0

    private fun nextGesture() = Gesture.entries[gestures++ % Gesture.entries.size]

    private val smallFiles = listOf(
        SmallFile(
            "favorites",
            open = { file, scope -> FavoritesSource(AppsSource(context, scope), file, scope) },
            shown = { it.entries },
            saved = DataResult.Ok(
                listOf(
                    Favorite.Pinned(clock),
                    Favorite.Pinned(calendar),
                    Favorite.Folder("607dcb3c-d7a2-43a5-93af-409dd20bfbd8", "Work", emptyList())
                )
            ),
            other = """{"version":2,"entries":[]}""",
            otherShown = DataResult.Missing,
            damaged = DataResult.Invalid,
            change = { it.pin(clock).join() }
        ),
        SmallFile(
            "focus",
            open = { file, scope -> FocusSource(AppsSource(context, scope), DefaultApps(context), file, scope) },
            shown = { it.groups },
            saved = DataResult.Ok(FocusGroups(listOf(clock), listOf(calendar), always = emptyList())),
            other = """{"marks":[]}""",
            otherShown = DataResult.Ok(FocusGroups(emptyList(), emptyList(), emptyList())),
            damaged = DataResult.Ok(FocusGroups(emptyList(), emptyList(), emptyList(), isDamaged = true)),
            change = { it.mark(clock, FocusGroup.Paused) }
        ),
        SmallFile(
            "folders",
            open = { file, scope -> FoldersSource(context, file, folder.root, scope) },
            shown = { it.choice },
            saved = DataResult.Ok(FolderChoice(tree("koreader"), listOf(tree("Books")))),
            other = "{}",
            otherShown = DataResult.Ok(FolderChoice()),
            damaged = DataResult.Invalid,
            change = { source -> source.change { it } }
        ),
        SmallFile(
            "gesture_tips",
            open = ::GestureTipsSource,
            shown = { it.next },
            saved = DataResult.Ok(Gesture.Index),
            other = """{"known":[]}""",
            otherShown = DataResult.Ok(Gesture.Search),
            damaged = DataResult.Missing,
            change = { it.done(nextGesture()) }
        ),
        SmallFile(
            "library_order",
            open = ::OwnOrderSource,
            shown = { it.places },
            saved = DataResult.Ok(BookPlaces(listOf("primary:Books/Helena.epub", "primary:Books/Iracema.epub"))),
            other = """{"books":[]}""",
            otherShown = DataResult.Ok(BookPlaces(emptyList())),
            damaged = DataResult.Invalid,
            change = { it.move(book, listOf(book)).await() }
        ),
        SmallFile(
            "motion",
            open = { file, scope -> MotionSource(context, file, scope) },
            shown = { it.chosen },
            saved = Motion.None,
            other = """{"motion":"Subtle"}""",
            otherShown = Motion.Subtle,
            damaged = Motion.Subtle,
            change = { it.choose(Motion.None) }
        ),
        SmallFile(
            "shortcut_button",
            open = { file, scope -> ShortcutButtonSource(AppsSource(context, scope), file, scope) },
            shown = { it.button },
            saved = ShortcutButton(ButtonSide.Left, OpenApp(calendar), OpenApp(clock)),
            other = """{"side":"right"}""",
            otherShown = ShortcutButton(ButtonSide.Right),
            damaged = ShortcutButton(),
            change = { it.setSide(ButtonSide.Left) }
        ),
        SmallFile(
            "suggested_apps",
            open = { file, scope ->
                val apps = AppsSource(context, scope)
                val favorites = FavoritesSource(apps, File(file.path + ".favorites"), scope)
                SuggestedAppsSource(apps, favorites, file, scope)
            },
            shown = { it.suggestions },
            saved = DataResult.Ok(listOf(contacts)),
            other = """{"enabled":false,"used":[]}""",
            otherShown = DataResult.Missing,
            damaged = DataResult.Missing,
            change = { it.setEnabled(true) }
        ),
        SmallFile(
            "web_search",
            open = { file, scope -> WebSearchSource(context, file, scope) },
            shown = { it.enabled },
            saved = true,
            other = """{"enabled":false}""",
            otherShown = false,
            damaged = false,
            change = { it.setEnabled(true) }
        )
    )

    private fun tree(path: String) = "content://com.android.externalstorage.documents/tree/primary%3A$path".toUri()

    private val SmallFile<*>.file
        get() = File(folder.root, "$name.json")

    private val SmallFile<*>.copies
        get() = folder.root.listFiles().orEmpty().filter { it.name.startsWith("$name.json.corrupt") }
            .associate { it.name.removePrefix("$name.json") to it.readText() }

    private val SmallFile<*>.fixture
        get() = checkNotNull(javaClass.getResource("/choices/$name.json")).readText()

    /** What the user can do, and what puts everything back. */
    private fun <S : SavedChoices> SmallFile<S>.waysToReplace(): List<suspend (S) -> Unit> =
        listOf(change, { it.replace(fixture) })

    /**
     * Opens the source as a new app process would, and closes it at the end. The work runs in the thread that asks for
     * it, so that a change has ended, also one that failed, when the call returns.
     */
    private fun <S : SavedChoices> SmallFile<S>.use(block: suspend (S) -> Unit) = runBlocking {
        val job = SupervisorJob()
        try {
            withTimeout(10_000) { block(open(file, CoroutineScope(Dispatchers.Unconfined + job))) }
        } finally {
            job.cancelAndJoin()
        }
    }

    /** As [use], while a screen listens. [block] also gets everything the screen was told. */
    private fun <S : SavedChoices> SmallFile<S>.listening(block: suspend (S, seen: List<Any>) -> Unit) = use { source ->
        val seen = CopyOnWriteArrayList<Any>()
        val screen = CoroutineScope(Dispatchers.Unconfined).launch { shown(source).collect(seen::add) }
        block(source, seen)
        screen.cancel()
    }

    /** A folder with something in it can neither be replaced nor written to. */
    private fun block(path: String) =
        File(path).also { File(it, "blocker").apply { parentFile?.mkdirs() }.writeText("") }

    @Before
    fun setUp() = listOf(clock, calendar, contacts).forEach { installApp(it) }

    /**
     * Except the ones of the reminders, of the permissions and of the setup of a new install, which have no choice of the
     * user, and the copies that an import makes. `ReminderSourceTest`, `PermissionSetupTest`, `FirstRunSourceTest` and
     * `ImportSourceTest` have them.
     */
    @Test
    fun everySmallFileIsHere() {
        val withoutChoices = setOf(
            "JsonFile.kt",
            "ReminderSource.kt",
            "PermissionSource.kt",
            "FirstRunSource.kt",
            "ImportSource.kt"
        )
        val sources = File("src/main/kotlin/dev/migpbor/breu/data").walk()
            .filter {
                it.isFile && it.name !in withoutChoices && "JsonFile(" in it.readText()
            }
            .map { it.name }
        assertEquals(
            listOf(
                "FavoritesSource.kt",
                "FocusSource.kt",
                "FoldersSource.kt",
                "GestureTipsSource.kt",
                "MotionSource.kt",
                "OwnOrderSource.kt",
                "ShortcutButtonSource.kt",
                "SuggestedAppsSource.kt",
                "WebSearchSource.kt"
            ),
            sources.sorted().toList()
        )
        assertEquals(sources.count(), smallFiles.size)
    }

    @Test
    fun aFileOfTheVersionBeforeOpensWithEveryChoice() = smallFiles.forEach { it.opensItsFixture() }

    private fun <S : SavedChoices> SmallFile<S>.opensItsFixture() {
        file.writeText(fixture)
        use { source ->
            assertEquals(name, saved, shown(source).first { it == saved })
            assertEquals(name, DataResult.Ok(fixture), source.saved())
        }
        assertEquals("$name is still the same", fixture, file.readText())
    }

    @Test
    fun aDamagedFileIsCopiedBeforeAnythingReplacesIt() = smallFiles.forEach { it.copiesBeforeReplacing() }

    /** The second time also proves that the first copy stays. */
    private fun <S : SavedChoices> SmallFile<S>.copiesBeforeReplacing() {
        val damagedTexts = listOf("""{"damaged by":""", "[")
        waysToReplace().zip(damagedTexts).forEach { (replace, text) ->
            file.writeText(text)
            use { source ->
                assertEquals(name, damaged, shown(source).first())
                assertEquals(name, DataResult.Invalid, source.saved())
                assertEquals("$name stays until a change", text, file.readText())
                replace(source)
            }
            assertNotEquals(name, text, file.readText())
        }
        assertEquals(name, mapOf(".corrupt" to damagedTexts[0], ".corrupt.2" to damagedTexts[1]), copies)
    }

    @Test
    fun aFailedCopyStopsTheChange() = smallFiles.forEach { it.needsTheCopy() }

    private fun <S : SavedChoices> SmallFile<S>.needsTheCopy() = waysToReplace().forEach { replace ->
        file.writeText("{")
        val blocked = block(file.path + ".corrupt")
        listening { source, seen ->
            replace(source)
            assertEquals(name, "{", file.readText())
            assertEquals(name, listOf(damaged), seen.distinct())

            // With room again, the same screen goes on.
            assertTrue(blocked.deleteRecursively())
            replace(source)
            assertNotEquals(name, "{", file.readText())
            assertEquals(name, mapOf(".corrupt" to "{"), copies)
            assertTrue(source.replace(fixture))
            assertEquals(name, saved, seen.last())
        }
        assertTrue(File(file.path + ".corrupt").delete())
    }

    @Test
    fun aWholeReplacementShowsAtOnceToWhoListens() = smallFiles.forEach { it.showsAReplacement() }

    private fun <S : SavedChoices> SmallFile<S>.showsAReplacement() {
        file.writeText(other)
        listening { source, seen ->
            assertEquals(name, otherShown, seen.last())
            val before = (source.saved() as DataResult.Ok).value

            assertTrue(name, source.replace(fixture))
            assertEquals(name, saved, seen.last())
            assertEquals(name, fixture, file.readText())

            assertTrue(name, source.replace(before))
            assertEquals("$name is put back", otherShown, seen.last())
        }
    }

    @Test
    fun aFailedReplacementChangesNothing() = smallFiles.forEach { it.keepsWhatItHas() }

    private fun <S : SavedChoices> SmallFile<S>.keepsWhatItHas() {
        file.writeText(fixture)
        listening { source, seen ->
            assertEquals(name, saved, seen.last())
            val before = seen.toList()
            val blocked = block(file.path + ".tmp")
            assertFalse("$name cannot be saved", source.replace(other))
            assertTrue(blocked.deleteRecursively())
            listOf("", "[", other.dropLast(1)).forEach {
                assertFalse("$name is not valid: $it", source.replace(it))
            }

            assertEquals(name, before, seen)
            assertEquals(name, fixture, file.readText())
            assertEquals(name, DataResult.Ok(fixture), source.saved())
            assertEquals(name, emptyMap<String, String>(), copies)
        }
    }

    @Test
    fun theLogNeverHasTheNameOfAnApp() {
        smallFiles.forEach { small ->
            small.file.writeText(small.fixture.dropLast(1))
            small.logsADamagedFile()
        }
        val logs = ShadowLog.getLogs().map { "${it.msg} ${it.throwable?.stackTraceToString()}" }
        assertTrue(logs.any { "are not valid" in it })
        val names = listOf(clock, calendar, contacts).flatMap { listOf(it.packageName, it.label) }
        assertEquals(emptyList<String>(), logs.filter { log -> names.any { it in log } })
    }

    private fun <S : SavedChoices> SmallFile<S>.logsADamagedFile() = use { source ->
        shown(source).first()
        assertFalse(name, source.replace(fixture.dropLast(1)))
    }
}
