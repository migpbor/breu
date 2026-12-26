package dev.migpbor.breu

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The script behind the size gate in CI. */
class ApkSizeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val main by lazy { apk("main.apk", 1_000) }

    @Test
    fun growthUpToTheLimitPasses() {
        assertEquals(0, check(main, apk("same.apk", 1_000)))
        assertEquals(0, check(main, apk("smaller.apk", 500)))
        assertEquals(0, check(main, apk("limit.apk", 1_100)))
    }

    @Test
    fun growthOverTheLimitFails() {
        assertEquals(1, check(main, apk("bigger.apk", 1_101)))
    }

    @Test
    fun aMissingOrEmptyApkFails() {
        assertEquals(2, check(main, File(folder.root, "missing.apk")))
        assertEquals(2, check(apk("empty.apk", 0), main))
    }

    private fun apk(name: String, size: Int): File = folder.newFile(name).apply { writeBytes(ByteArray(size)) }

    private fun check(main: File, new: File): Int {
        val process =
            ProcessBuilder("bash", "../scripts/check-apk-size.sh", main.path, new.path)
                .redirectErrorStream(true)
                .redirectOutput(File(folder.root, "output.txt"))
                .start()
        assertTrue("The script did not end", process.waitFor(30, TimeUnit.SECONDS))
        return process.exitValue()
    }
}
