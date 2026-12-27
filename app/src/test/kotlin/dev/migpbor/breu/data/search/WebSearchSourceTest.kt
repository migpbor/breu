package dev.migpbor.breu.data.search

import android.app.Application
import android.app.SearchManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class WebSearchSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(folder.root, "web.json")
    }

    /** Opens the source as a new app process would, and closes it at the end. */
    private fun <T> withSource(context: Context = this.context, block: suspend (WebSearchSource) -> T): T =
        runBlocking {
            val job = SupervisorJob()
            try {
                withTimeout(10_000) { block(WebSearchSource(context, file, CoroutineScope(Dispatchers.IO + job))) }
            } finally {
                job.cancelAndJoin()
            }
        }

    private fun isEnabled() = withSource { it.enabled.first() }

    private fun isOffered() = withSource { it.offered.first() }

    private fun search(text: String): Intent? {
        assertEquals(DataResult.Ok(Unit), withSource { it.search(text) })
        return shadowOf(context).nextStartedActivity
    }

    @Test
    fun isOffUntilTheUserTurnsItOnAndStaysOn() {
        installWebSearch()
        assertFalse(isEnabled())
        assertFalse(isOffered())
        assertTrue(withSource { it.setEnabled(true) })
        assertTrue(isEnabled())
        assertTrue(isOffered())
        assertEquals("""{"enabled":true}""", file.readText())
    }

    @Test
    fun isNotOfferedWhenNoAppCanSearch() {
        installBrowser("com.browser")
        withSource { it.setEnabled(true) }
        assertFalse(withSource { it.available.first() })
        assertFalse(isOffered())
        assertEquals(DataResult.Missing, withSource { it.search("a") })
        assertNull(shadowOf(context).nextStartedActivity)
    }

    @Test
    fun handsOverTheTextAsItIs() {
        installWebSearch()
        val text = "pão de açúcar & café? 100% #1 + \"ß\" 日本 🙂"
        val intent = search(text)
        assertEquals(Intent.ACTION_WEB_SEARCH, intent?.action)
        assertEquals(text, intent?.getStringExtra(SearchManager.QUERY))
        assertEquals("com.finder", intent?.`package`)
        // The text is only in the extra, which Android leaves out of its logs.
        assertNull(intent?.data)
    }

    @Test
    fun theDefaultForWebSearchesComesBeforeTheBrowser() {
        installWebSearch("com.browser")
        installBrowser("com.browser")
        installWebSearch("com.chosen", isDefault = true)
        assertEquals("com.chosen", search("a")?.`package`)
    }

    @Test
    fun withoutADefaultForWebSearchesTheDefaultBrowserDoesIt() {
        shadowOf(context.packageManager).setShouldShowActivityChooser(true)
        installWebSearch("com.finder")
        installWebSearch("com.browser")
        installBrowser("com.browser")
        assertEquals("com.browser", search("a")?.`package`)
    }

    @Test
    fun withoutAnyDefaultAndroidAsksWhichApp() {
        shadowOf(context.packageManager).setShouldShowActivityChooser(true)
        installWebSearch("com.finder")
        installWebSearch("com.other")
        val intent = search("a")
        assertEquals("a", intent?.getStringExtra(SearchManager.QUERY))
        assertNull(intent?.`package`)
    }

    @Test
    fun aDamagedOrUnreadableFileCountsAsOff() {
        file.writeText("""{"enabled":tr""")
        assertFalse(isEnabled())
        file.delete()
        file.mkdirs()
        assertFalse(isEnabled())
        assertFalse(withSource { it.setEnabled(true) })
    }

    @Test
    fun anAppThatCannotBeOpenedDoesNotCrash() {
        installWebSearch()
        val failing = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) = throw SecurityException("Not allowed")
        }
        assertEquals(DataResult.Invalid, withSource(failing) { it.search("a") })
    }
}
