package dev.migpbor.breu.data.motion

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class MotionSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val file by lazy { File(folder.root, "motion.json") }

    /** Each one as a new process, which leaves the file to the next. */
    private fun <T> withSource(use: suspend (MotionSource) -> T): T = runBlocking {
        val job = Job()
        use(MotionSource(app, file, CoroutineScope(Dispatchers.IO + job))).also { job.cancelAndJoin() }
    }

    @Test
    fun subtleUntilTheUserChoosesAndThenWhatTheyChose() {
        assertEquals(Motion.Subtle, withSource { it.chosen.first() })
        assertTrue(withSource { it.choose(Motion.None) })
        assertEquals(Motion.None, withSource { it.chosen.first() })
        assertEquals("""{"motion":"None"}""", file.readText())
    }

    @Test
    fun aDamagedOrUnknownChoiceIsSubtle() {
        for (saved in listOf("not json", """{"motion":"Wild"}""", "{}")) {
            file.writeText(saved)
            assertEquals(saved, Motion.Subtle, withSource { it.chosen.first() })
        }
    }

    @Test
    fun followsTheAnimationsOfAndroidWhileSomeoneCollects() {
        val source = MotionSource(app, file, CoroutineScope(Dispatchers.IO))
        val seen = mutableListOf<Boolean>()
        val observers = shadowOf(app.contentResolver)
        val scale = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val collecting = CoroutineScope(Dispatchers.Main.immediate).launch {
            source.removedByAndroid.collect(seen::add)
        }
        for (value in listOf(0f, 0.5f, 0f)) {
            Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, value)
            app.contentResolver.notifyChange(scale, null)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(listOf(false, true, false, true), seen)
        collecting.cancel()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(observers.getContentObservers(scale).isEmpty())
    }
}
