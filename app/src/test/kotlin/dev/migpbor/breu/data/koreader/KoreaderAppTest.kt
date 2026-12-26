package dev.migpbor.breu.data.koreader

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class KoreaderAppTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val koreader = KoreaderApp(context)

    /** As Android's folder picker gives it, for "Books/Memórias à toa.epub". */
    private val book =
        Uri.parse(
            "content://com.android.externalstorage.documents/tree/primary%3ABooks/document/" +
                "primary%3ABooks%2FMem%C3%B3rias%20%C3%A0%20toa.epub"
        )

    /** Only the parts of KOReader's manifest that matter here. */
    private fun installKoreader() {
        val activity = ComponentName("org.koreader.launcher", "org.koreader.launcher.MainActivity")
        val packages = shadowOf(context.packageManager)
        packages.addActivityIfNotPresent(activity)
        packages.addIntentFilterForActivity(
            activity,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        )
        packages.addIntentFilterForActivity(
            activity,
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("content")
                addDataType("application/epub+zip")
            }
        )
        // Without this, Robolectric starts activities that do not exist.
        shadowOf(context).checkActivities(true)
    }

    @Test
    fun asksKoreaderToViewTheBookWithReadOnlyAccess() {
        installKoreader()

        assertEquals(DataResult.Ok(Unit), koreader.open(book, "application/epub+zip"))

        val request = shadowOf(context).nextStartedActivity
        assertEquals("org.koreader.launcher", request.`package`)
        assertEquals("android.intent.action.VIEW", request.action)
        assertEquals("application/epub+zip", request.type)
        assertEquals(book, request.data)
        // Nothing else, and so no access to write, to keep the access, or to the rest of the folder.
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK, request.flags)
        assertNull(request.extras)
        assertNull(request.clipData)
    }

    @Test
    fun isMissingWithoutKoreader() {
        shadowOf(context).checkActivities(true)

        assertFalse(koreader.isInstalled())
        assertEquals(DataResult.Missing, koreader.open(book, "application/epub+zip"))
    }

    @Test
    fun knowsThatKoreaderIsInstalled() {
        installKoreader()

        assertTrue(koreader.isInstalled())
    }

    /** What Android answers when Breu itself may no longer read the book. */
    @Test
    fun isInvalidWithoutAccessToTheBook() {
        val refusing: Context = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) = throw SecurityException("No access")
        }

        assertEquals(DataResult.Invalid, KoreaderApp(refusing).open(book, "application/epub+zip"))
    }
}
