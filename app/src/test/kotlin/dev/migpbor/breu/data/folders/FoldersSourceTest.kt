package dev.migpbor.breu.data.folders

import android.app.Activity
import android.app.Application
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class FoldersSourceTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val resolver: ContentResolver = context.contentResolver
    private lateinit var phone: FakePhone
    private lateinit var file: File

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder("storage"))
        file = File(temporary.root, "folders.json")
        phone.createKoreader()
        phone.createFile(BOOK)
    }

    /** Opens the source as a new app process would, and closes it at the end. */
    private fun <T> withSource(block: suspend (FoldersSource) -> T): T = runBlocking {
        val job = SupervisorJob()
        try {
            withTimeout(10_000) {
                block(FoldersSource(context, file, File(STORAGE), CoroutineScope(Dispatchers.IO + job)))
            }
        } finally {
            job.cancelAndJoin()
        }
    }

    /** Picks and saves the folders, and then restarts Breu. */
    private fun choose(vararg books: String = arrayOf("Books")): Folders {
        val folders = Folders(phone.pick("koreader"), books.map(phone::pick))
        withSource { source ->
            assertEquals(FolderState.Ready, source.keep(folders.koreader, FolderUse.Koreader))
            folders.books.forEach { assertEquals(FolderState.Ready, source.keep(it, FolderUse.Books)) }
            assertEquals(DataResult.Ok(Unit), source.save(folders))
        }
        phone.forgetPicks()
        return folders
    }

    private fun find(path: String) = withSource { it.find(path) }

    /** The document that Android has at a path of the internal storage. */
    private fun document(folder: Uri, path: String) =
        DataResult.Ok(DocumentsContract.buildDocumentUriUsingTree(folder, "primary:$path"))

    private fun state(folder: Uri, use: FolderUse = FolderUse.Books) = withSource { it.state(folder, use) }

    @Test
    fun nothingIsChosenAtFirst() {
        assertEquals(DataResult.Missing, withSource { it.chosen.first() })
        assertEquals(DataResult.Missing, find("$STORAGE/$BOOK"))
    }

    @Test
    fun theChoiceAndItsAccessSurviveARestart() {
        val folders = choose()

        assertEquals(DataResult.Ok(folders), withSource { it.chosen.first() })
        assertEquals(FolderState.Ready, state(folders.koreader, FolderUse.Koreader))
        assertEquals(FolderState.Ready, state(folders.books.single()))
    }

    /** The picker also offers write access. */
    @Test
    fun onlyReadAccessIsKept() {
        val folders = choose("Books", "koreader")

        val kept = resolver.persistedUriPermissions
        assertEquals(folders.all.toSet(), kept.map { it.uri }.toSet())
        assertTrue(kept.all { it.isReadPermission })
        assertFalse(kept.any { it.isWritePermission })
    }

    @Test
    fun findsTheExactFileWithAccentsAndSpaces() {
        val books = choose().books.single()

        assertEquals(document(books, BOOK), find("$STORAGE/$BOOK"))
        assertEquals(document(books, BOOK), find("/sdcard/$BOOK"))
        assertEquals(document(books, BOOK), find("$STORAGE/Books/./Sub//../$BOOK_NAME"))
    }

    /** The same name to a person, and another one to Android. */
    @Test
    fun aNameWithTheAccentsWrittenAnotherWayIsAnotherFile() {
        choose()
        val decomposed = java.text.Normalizer.normalize(BOOK, java.text.Normalizer.Form.NFD)

        assertEquals(DataResult.Missing, find("$STORAGE/$decomposed"))
    }

    @Test
    fun findsAFileInAnyChosenFolder() {
        phone.createFile("Documents/More books/Série/Two.epub")
        phone.createFile("koreader/help/guide.html")
        val folders = choose("Books", "Documents/More books")

        assertEquals(
            document(folders.books[1], "Documents/More books/Série/Two.epub"),
            find("$STORAGE/Documents/More books/Série/Two.epub")
        )
        assertEquals(document(folders.koreader, "koreader/help/guide.html"), find("/sdcard/koreader/help/guide.html"))
    }

    @Test
    fun aSimilarFolderNameIsAnotherFolder() {
        listOf("Books 2", "Books2", "OldBooks").forEach { phone.createFile("$it/One.epub") }
        choose()

        listOf("Books 2", "Books2", "OldBooks").forEach {
            assertEquals(it, DataResult.Missing, find("$STORAGE/$it/One.epub"))
        }
    }

    @Test
    fun aPathOutsideTheChosenFoldersIsMissing() {
        phone.createFile("Download/$BOOK_NAME")
        choose()

        listOf(
            "$STORAGE/Download/$BOOK_NAME",
            "$STORAGE/Books/../Download/$BOOK_NAME",
            "/sdcard/../$BOOK",
            "/storage/1234-5678/$BOOK",
            "/sdcard2/$BOOK",
            BOOK,
            BOOK_NAME,
            ""
        ).forEach { assertEquals(it, DataResult.Missing, find(it)) }
    }

    @Test
    fun aFileThatIsGoneIsMissingAndSoIsAFolder() {
        choose()

        assertEquals(DataResult.Missing, find("$STORAGE/Books/Other.epub"))
        assertEquals(DataResult.Missing, find("$STORAGE/Books"))
    }

    @Test
    fun findsAFileOnlyInsideTheKoreaderFolder() {
        val folders = choose()

        fun findInKoreader(inside: String) = withSource { it.findInKoreader(inside) }
        assertEquals(document(folders.koreader, "koreader/settings.reader.lua"), findInKoreader("settings.reader.lua"))
        assertEquals(DataResult.Missing, findInKoreader("history.lua"))
        assertEquals(DataResult.Missing, findInKoreader("../$BOOK"))
        phone.removeAccess(folders.koreader)
        assertEquals(DataResult.Invalid, findInKoreader("settings.reader.lua"))
    }

    @Test
    fun removedAccessIsKnown() {
        val folders = choose()
        phone.removeAccess(folders.books.single())

        assertEquals(FolderState.Unreadable, state(folders.books.single()))
        assertEquals(DataResult.Invalid, find("$STORAGE/$BOOK"))
        assertEquals("The other folder still works", FolderState.Ready, state(folders.koreader, FolderUse.Koreader))
        assertEquals("The choice stays", DataResult.Ok(folders), withSource { it.chosen.first() })
    }

    @Test
    fun aFolderThatIsGoneIsKnown() {
        val folders = choose()
        File(phone.root, "Books").deleteRecursively()

        assertEquals(FolderState.Gone, state(folders.books.single()))
        assertEquals(DataResult.Missing, find("$STORAGE/$BOOK"))
    }

    @Test
    fun aWrongFolderIsRefusedAndItsAccessIsNotKept() {
        phone.createFile("koreader 2/other.lua")
        val refused = listOf(
            phone.pick("Books") to FolderState.NotKoreader,
            phone.pick("koreader 2") to FolderState.NotKoreader,
            phone.pick("Nowhere") to FolderState.Gone,
            FakePhone.tree("1234-5678:koreader") to FolderState.NotInternal,
            FakePhone.tree("primary:koreader", authority = "com.example.cloud") to FolderState.NotInternal,
            Uri.parse("content://com.android.externalstorage.documents/document/primary%3Akoreader") to
                FolderState.NotInternal
        )

        refused.forEach { (folder, state) ->
            assertEquals("$folder", state, withSource { it.keep(folder, FolderUse.Koreader) })
        }
        assertEquals(emptySet<Uri>(), phone.kept())
    }

    /** KOReader has not saved its settings yet. */
    @Test
    fun theFolderOfANewKoreaderIsAccepted() {
        File(phone.root, "koreader/settings.reader.lua").delete()
        File(phone.root, "koreader/styletweaks").mkdirs()

        assertEquals(FolderState.Ready, withSource { it.keep(phone.pick("koreader"), FolderUse.Koreader) })
    }

    /** Some Android versions give the folder Documents, and what is in it, an id of its own. */
    @Test
    fun theFolderDocumentsHasTwoIds() {
        phone.createFile("Documents/Books/One.epub")
        val folder = FakePhone.tree("home:Books")
        phone.pick("koreader")
        withSource { source ->
            resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            source.keep(FakePhone.tree("primary:koreader"), FolderUse.Koreader)
            source.save(Folders(FakePhone.tree("primary:koreader"), listOf(folder)))

            assertEquals("Documents/Books", source.nameOf(folder))
            assertEquals(
                DataResult.Ok(DocumentsContract.buildDocumentUriUsingTree(folder, "home:Books/One.epub")),
                source.find("$STORAGE/Documents/Books/One.epub")
            )
        }
    }

    @Test
    fun aNewChoiceGivesUpTheOldAccess() {
        phone.createFile("Library/One.epub")
        choose()
        val folders = choose("Library")

        assertEquals(folders.all.toSet(), phone.kept())
        assertEquals(DataResult.Missing, find("$STORAGE/$BOOK"))
    }

    @Test
    fun givingUpAChoiceKeepsTheSavedOne() {
        phone.createFile("Library/One.epub")
        val folders = choose()
        withSource { source ->
            source.keep(phone.pick("Library"), FolderUse.Books)
            source.releaseUnused()
        }

        assertEquals(folders.all.toSet(), phone.kept())
        assertEquals(DataResult.Ok(folders), withSource { it.chosen.first() })
    }

    /** Also after a restart, and without giving up the access to the folder that is there. */
    @Test
    fun aChoiceWithoutAFolderIsKeptUntilTheOtherOneIsChosen() {
        val koreader = phone.pick("koreader")
        withSource { source ->
            source.keep(koreader, FolderUse.Koreader)
            assertEquals(DataResult.Ok(Unit), source.change { it.copy(koreader = koreader) })
            source.releaseUnused()
        }
        assertEquals(DataResult.Missing, withSource { it.chosen.first() })
        assertEquals(DataResult.Ok(FolderChoice(koreader)), withSource { it.choice.first() })
        assertEquals(setOf(koreader), phone.kept())

        val books = phone.pick("Books")
        withSource { source ->
            source.keep(books, FolderUse.Books)
            source.change { it.copy(books = it.books + books) }
        }
        assertEquals(DataResult.Ok(Folders(koreader, listOf(books))), withSource { it.chosen.first() })
    }

    @Test
    fun aPathIsOutsideOnlyWhenNoChosenFolderHasItsPlace() {
        fun isOutside(path: String) = withSource { it.isOutside(path) }
        assertFalse("Nothing is chosen", isOutside("$STORAGE/Download/$BOOK_NAME"))
        choose()

        listOf("$STORAGE/Download/$BOOK_NAME", "/sdcard/Books 2/$BOOK_NAME", "/storage/1234-5678/$BOOK").forEach {
            assertTrue(it, isOutside(it))
        }
        // Whether or not the file is there.
        listOf("$STORAGE/$BOOK", "/sdcard/$BOOK", "$STORAGE/Books/Gone.epub", "/sdcard/koreader/Notes.epub").forEach {
            assertFalse(it, isOutside(it))
        }
    }

    /** As when the user cancels while the choice is being saved. */
    @Test
    fun aFolderWithoutAccessIsNotSaved() {
        val folders = choose()
        val library = phone.pick("Library")

        assertEquals(DataResult.Invalid, withSource { it.save(folders.copy(books = listOf(library))) })
        assertEquals(DataResult.Ok(folders), withSource { it.chosen.first() })
    }

    @Test
    fun aFolderThatLostItsAccessDoesNotBlockTheOthers() {
        phone.createFile("Library/One.epub")
        val folders = choose()
        phone.removeAccess(folders.books.single())
        val more = folders.copy(books = folders.books + phone.pick("Library"))

        withSource { source ->
            source.keep(more.books.last(), FolderUse.Books)
            assertEquals(DataResult.Ok(Unit), source.save(more))
        }
    }

    @Test
    fun aDamagedChoiceIsInvalidAndCanBeReplaced() {
        file.writeText("""{"koreader":""")
        assertEquals(DataResult.Invalid, withSource { it.chosen.first() })
        assertEquals(DataResult.Invalid, find("$STORAGE/$BOOK"))

        val folders = choose()
        assertEquals(DataResult.Ok(folders), withSource { it.chosen.first() })
        assertEquals("""{"koreader":""", File(temporary.root, "folders.json.corrupt").readText())
    }

    @Test
    fun aChoiceThatCannotBeSavedChangesNothing() {
        val folders = choose()
        File(temporary.root, "folders.json.tmp/blocker").apply { parentFile?.mkdirs() }.writeText("")

        assertEquals(DataResult.Invalid, withSource { it.save(folders.copy(books = folders.books + folders.koreader)) })
        assertEquals(DataResult.Ok(folders), withSource { it.chosen.first() })
        assertEquals(folders.all.toSet(), phone.kept())
    }

    /** So that an import that fails halfway can put them back. */
    @Test
    fun aWholeReplacementKeepsTheAccessToTheFoldersFromBefore() {
        val folders = choose()
        withSource { source ->
            val before = (source.saved() as DataResult.Ok).value
            assertTrue(source.replace("{}"))
            assertEquals(DataResult.Missing, source.chosen.first())
            assertEquals(folders.all.toSet(), phone.kept())
            assertTrue(source.replace(before))
        }
        assertEquals(document(folders.books.single(), BOOK), find("$STORAGE/$BOOK"))
    }

    @Test
    fun thePickerOpensWhereTheFolderUsuallyIs() {
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        assertTrue(withSource { it.picker(FolderUse.Koreader).open(activity, 7) })
        val request = shadowOf(activity).nextStartedActivityForResult
        assertEquals(7, request.requestCode)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, request.intent.action)
        assertEquals(
            Uri.parse("content://com.android.externalstorage.documents/document/primary%3Akoreader"),
            request.intent.extras?.get(DocumentsContract.EXTRA_INITIAL_URI)
        )
    }

    private companion object {
        const val BOOK_NAME = "Memórias de um coração à toa.epub"
        const val BOOK = "Books/$BOOK_NAME"
    }
}
