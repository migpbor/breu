package dev.migpbor.breu.data.tips

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GestureTipsSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file
        get() = File(folder.root, "tips.json")

    /** Opens the file as a new start of Breu does, and waits for what [block] saves. */
    private fun nextAfter(block: (GestureTipsSource) -> Unit = {}): DataResult<Gesture> = runBlocking {
        val job = Job()
        val saves = Job(job)
        val source = GestureTipsSource(file, CoroutineScope(Dispatchers.IO + saves))
        block(source)
        val next = source.next.first()
        // The store has a child of its own, which never ends.
        delay(SAVE_MILLIS)
        job.cancelAndJoin()
        next
    }

    @Test
    fun eachGestureIsShownInOrderUntilItIsDoneAndNeverAgain() {
        assertEquals(DataResult.Ok(Gesture.Search), nextAfter())
        assertFalse("Reading saves nothing", file.exists())
        assertEquals(DataResult.Ok(Gesture.Index), nextAfter { it.done(Gesture.Search) })
        assertEquals(DataResult.Ok(Gesture.Index), nextAfter())
        assertEquals(DataResult.Missing, nextAfter { Gesture.entries.forEach(it::done) })
        assertEquals(DataResult.Missing, nextAfter())
    }

    @Test
    fun aGestureDoneBeforeItsTurnIsSkipped() {
        nextAfter { it.done(Gesture.Index) }
        assertEquals(DataResult.Ok(Gesture.LongPress), nextAfter { it.done(Gesture.Search) })
    }

    @Test
    fun aFileThatCannotBeReadShowsNothing() {
        file.writeText("{")
        assertEquals(DataResult.Missing, nextAfter())
        file.delete()
        file.mkdirs()
        assertEquals(DataResult.Missing, nextAfter { it.done(Gesture.Search) })
    }

    /** What was done since the start must not hide a tip that the new file does not know. */
    @Test
    fun aWholeReplacementAlsoCountsForWhatWasJustDone() {
        val next = nextAfter { source ->
            source.done(Gesture.Search)
            runBlocking {
                source.next.first { it == DataResult.Ok(Gesture.Index) }
                assertTrue(source.replace("""{"known":["index"]}"""))
                assertEquals(DataResult.Ok(Gesture.Search), source.next.first())
                source.done(Gesture.Search)
            }
        }
        assertEquals(DataResult.Ok(Gesture.LongPress), next)
        assertEquals(DataResult.Ok(Gesture.LongPress), nextAfter())
    }

    private companion object {
        const val SAVE_MILLIS = 300L
    }
}
