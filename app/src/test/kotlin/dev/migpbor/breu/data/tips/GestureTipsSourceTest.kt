package dev.migpbor.breu.data.tips

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

    /** Runs what waits in the thread of the test, in an order that is always the same for the same [seed]. */
    private class AnyOrder(seed: Int) : CoroutineDispatcher() {
        private val random = Random(seed)
        private val waiting = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        /** Returns false when nothing waits. */
        fun runOne(): Boolean {
            if (waiting.isEmpty()) return false
            waiting.removeAt(random.nextInt(waiting.size)).run()
            return true
        }

        fun runAll() {
            while (runOne()) Unit
        }
    }

    /** A screen listens while [block] runs, for many orders of the work. [block] gets all that the screen was told. */
    private fun inAnyOrder(
        block: (GestureTipsSource, CoroutineScope, AnyOrder, seen: List<DataResult<Gesture>>) -> Unit
    ) {
        for (seed in 0 until 100) {
            file.writeText("""{"known":["long_press"]}""")
            val order = AnyOrder(seed)
            val job = SupervisorJob()
            val scope = CoroutineScope(order + job)
            val source = GestureTipsSource(file, scope)
            val seen = mutableListOf<DataResult<Gesture>>()
            scope.launch { source.next.collect(seen::add) }
            order.runAll()
            assertEquals("Seed $seed", listOf(DataResult.Ok(Gesture.Search)), seen)
            block(source, scope, order, seen)
            job.cancel()
            order.runAll()
            assertTrue("The source is still open", job.isCompleted)
        }
    }

    /** Neither the file nor the screen may mix the new file with what was done before it. */
    @Test
    fun aGestureDoneRightBeforeAReplacementDoesNotGetIntoIt() = inAnyOrder { source, scope, order, seen ->
        source.done(Gesture.Search)
        val replaced = scope.async(start = CoroutineStart.UNDISPATCHED) { source.replace(ONLY_INDEX) }
        order.runAll()
        assertTrue(runBlocking { replaced.await() })
        assertEquals(ONLY_INDEX, file.readText())
        assertEquals(DataResult.Ok(Gesture.Search), seen.last())
        assertFalse("$seen", DataResult.Ok(Gesture.LongPress) in seen)
    }

    /** Also one that was done before the replacement too. */
    @Test
    fun aGestureDoneDuringAReplacementIsKept() {
        for (steps in 0..5) {
            inAnyOrder { source, scope, order, seen ->
                source.done(Gesture.Search)
                order.runAll()
                scope.launch(start = CoroutineStart.UNDISPATCHED) { source.replace(ONLY_INDEX) }
                repeat(steps) { order.runOne() }
                source.done(Gesture.Search)
                order.runAll()
                assertEquals("After $steps steps", """{"known":["index","search"]}""", file.readText())
                assertEquals("After $steps steps", DataResult.Ok(Gesture.LongPress), seen.last())
            }
        }
    }

    private companion object {
        const val SAVE_MILLIS = 300L
        const val ONLY_INDEX = """{"known":["index"]}"""
    }
}
