package dev.migpbor.breu

import android.os.Looper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

/**
 * Like `runBlocking`, but what the app does on the main thread goes on meanwhile. For the files of an app that runs.
 *
 * A UI test is on the main thread. When the app is in the middle of its first read of a file, DataStore keeps everyone
 * else waiting until that read is back on the main thread, so with `runBlocking` neither of them ever ends.
 */
fun <T> runWithMainThread(block: suspend () -> T): T {
    val result = CoroutineScope(Dispatchers.Main.immediate).async { block() }
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
    while (!result.isCompleted) {
        check(System.nanoTime() < deadline) { "The app did not let go of the file" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(1)
    }
    return runBlocking { result.await() }
}
