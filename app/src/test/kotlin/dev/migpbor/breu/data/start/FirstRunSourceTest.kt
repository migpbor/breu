package dev.migpbor.breu.data.start

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirstRunSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "first_run.json")

    /** Opens the file as a new start of Breu does, and gives the step after [block]. */
    private fun stepAfter(block: suspend (FirstRunSource) -> Unit = {}): FirstRunStep? = runBlocking {
        val job = Job()
        val source = FirstRunSource(file, CoroutineScope(Dispatchers.IO + job))
        source.load()
        block(source)
        job.cancelAndJoin()
        source.step.value
    }

    @Test
    fun nothingIsShownNorSavedUntilItBegins() {
        assertNull(
            stepAfter {
                assertTrue(it.goTo(FirstRunStep.Navigation))
                assertTrue(it.finish())
            }
        )
        assertFalse(file.exists())
    }

    @Test
    fun itGoesOnWhereItStoppedAfterARestart() {
        assertEquals(FirstRunStep.Theme, stepAfter { assertTrue(it.begin()) })
        assertEquals(FirstRunStep.Theme, stepAfter())
        assertEquals(FirstRunStep.Navigation, stepAfter { assertTrue(it.goTo(FirstRunStep.Navigation)) })
        assertEquals("Beginning again changes nothing", FirstRunStep.Navigation, stepAfter { it.begin() })
        assertEquals(FirstRunStep.Theme, stepAfter { it.goTo(FirstRunStep.Theme) })
    }

    @Test
    fun itNeverComesBackAfterItIsOver() {
        assertNull(
            stepAfter {
                it.begin()
                assertTrue(it.finish())
                // A late tap on a screen that is already leaving.
                it.goTo(FirstRunStep.Navigation)
            }
        )
        assertNull(stepAfter())
        assertNull(stepAfter { it.begin() })
    }

    @Test
    fun aFileThatCannotBeReadShowsNothing() {
        for (content in listOf("{", """{"step":7}""", """{"step":"FromTheFuture"}""")) {
            file.writeText(content)
            assertNull(content, stepAfter())
            assertEquals(content, file.readText())
        }
    }

    /** The user is never kept in the setup by a full phone. The next start goes on from the last save. */
    @Test
    fun aStepThatIsNotSavedStillCountsUntilTheNextStart() {
        stepAfter { it.begin() }
        val blocked = File(file.path + ".tmp")
        File(blocked, "blocker").apply { parentFile?.mkdirs() }.writeText("")
        assertEquals(FirstRunStep.Navigation, stepAfter { assertFalse(it.goTo(FirstRunStep.Navigation)) })
        assertEquals(FirstRunStep.Theme, stepAfter())
        assertNull(stepAfter { assertFalse(it.finish()) })
        assertTrue(blocked.deleteRecursively())
        assertNull(stepAfter { assertTrue(it.finish()) })
        assertNull(stepAfter())
    }
}
