package dev.migpbor.breu.data.koreader

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.folders.FakePhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class KoreaderAppTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val koreader = KoreaderApp(context)
    private lateinit var phone: FakePhone

    @Before
    fun setUp() {
        phone = FakePhone.setUp(temporary.newFolder())
        phone.createFile(PATH)
        // Without this, Robolectric starts activities that do not exist.
        shadowOf(context).checkActivities(true)
    }

    /** As Android's folder picker gives it. */
    private fun book(folder: String = "Books", id: String = "primary:$PATH"): Uri =
        DocumentsContract.buildDocumentUriUsingTree(phone.pick(folder), id)

    private fun assertRequest(data: Uri, flags: Int) {
        val request = shadowOf(context).nextStartedActivity
        assertEquals("org.koreader.launcher", request.`package`)
        assertEquals("android.intent.action.VIEW", request.action)
        assertEquals("application/epub+zip", request.type)
        assertEquals(data, request.data)
        assertEquals(flags, request.flags)
        assertNull(request.extras)
        assertNull(request.clipData)
    }

    /** The path of a document of Android's files is not one that KOReader can open on every phone. */
    @Test
    fun asksKoreaderToViewTheBookInItsOwnProvider() {
        context.installKoreader()

        assertEquals(DataResult.Ok(Unit), koreader.open(book(), TYPE))

        assertRequest(
            Uri.parse(
                "content://org.koreader.launcher.provider/external/" +
                    "Books/Mem%C3%B3rias%20%C3%A0%20toa%20100%25%20%231.epub"
            ),
            // No access is given, because the file is already KOReader's to open.
            Intent.FLAG_ACTIVITY_NEW_TASK
        )
    }

    @Test
    fun knowsTheFolderDocumentsThatSomeAndroidVersionsListApart() {
        context.installKoreader()
        phone.createFile("Documents/A.epub")
        val folder = FakePhone.tree("home:")
        context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        assertEquals(
            DataResult.Ok(Unit),
            koreader.open(DocumentsContract.buildDocumentUriUsingTree(folder, "home:A.epub"), TYPE)
        )

        assertRequest(inKoreaderProvider("Documents/A.epub"), Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun sharesTheDocumentWithReadOnlyAccessWhenKoreaderHasNoProvider() {
        context.installKoreader(withProvider = false)

        assertEquals(DataResult.Ok(Unit), koreader.open(book(), TYPE))

        // Nothing else, and so no access to write, to keep the access, or to the rest of the folder.
        assertRequest(book(), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun isMissingWithoutKoreader() {
        assertFalse(koreader.isInstalled())
        assertEquals(DataResult.Missing, koreader.open(book(), TYPE))
    }

    @Test
    fun knowsThatKoreaderIsInstalled() {
        context.installKoreader()

        assertTrue(koreader.isInstalled())
    }

    /** KOReader opens its last book when the one it is asked for does not exist. */
    @Test
    fun doesNotStartKoreaderForABookThatIsGone() {
        context.installKoreader()

        assertEquals(DataResult.Invalid, koreader.open(book(id = "primary:Books/Gone.epub"), TYPE))
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun isInvalidWithoutAccessToTheBook() {
        context.installKoreader()
        val book = book()
        phone.forgetPicks()

        assertEquals(DataResult.Invalid, koreader.open(book, TYPE))
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun isInvalidWhenAndroidRefusesTheRequest() {
        context.installKoreader()
        val refusing: Context = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) = throw SecurityException("No access")
        }

        assertEquals(DataResult.Invalid, KoreaderApp(refusing).open(book(), TYPE))
    }

    private companion object {
        const val PATH = "Books/Memórias à toa 100% #1.epub"
        const val TYPE = "application/epub+zip"
    }
}
