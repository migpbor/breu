package dev.migpbor.breu

import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.tasks.ReminderReceiver
import dev.migpbor.breu.data.tasks.Task
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Android ended Breu in the middle of an import, and starts it again in either way. */
@RunWith(AndroidJUnit4::class)
class ImportHalfwayTest {
    private val app = ApplicationProvider.getApplicationContext<BreuApplication>()

    @Before
    fun setUp() {
        File(app.filesDir, "import_pending.json").writeText(
            """{"key":"k","keyAfter":"k","parts":{"lists":[],"notes":[],"tasks":[
            {"title":"From before","done":false,"date":null,"time":null,"list":null,"id":7}]}}"""
        )
        runWithMainThread { app.tasksSource.add(Task("Of the file")) }
    }

    private fun titles() = (runWithMainThread { app.tasksSource.all() } as DataResult.Ok).value.tasks.map { it.title }

    private fun waitUntilPutBack() {
        val deadline = System.nanoTime() + 10_000_000_000
        while (titles() != listOf("From before") && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(listOf("From before"), titles())
    }

    @Test
    fun openingBreuPutsItBack() {
        ActivityScenario.launch(MainActivity::class.java).use { waitUntilPutBack() }
    }

    @Test
    fun aMessageOfAndroidPutsItBackWithoutOpeningBreu() {
        ReminderReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        waitUntilPutBack()
    }
}
