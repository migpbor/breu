package dev.migpbor.breu

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The script behind the size report in CI. */
class ApkSizeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val main by lazy { apk("main.apk", 1_000) }

    @Test
    fun growthUpToTheLimitGivesNoWarning() {
        val sizes = mapOf(1_000 to "+0.00%", 500 to "-50.00%", 1_100 to "+10.00%")
        sizes.forEach { (size, change) ->
            val result = check(main, apk("$size.apk", size))

            assertEquals(0, result.exitCode)
            listOf(result.log, result.summary).forEach {
                assertTrue(it, "1000 bytes on main, $size bytes here ($change)" in it)
                assertFalse(it, "warning" in it.lowercase())
            }
        }
    }

    @Test
    fun growthOverTheLimitWarnsWithBothSizesAndPasses() {
        val result = check(main, apk("bigger.apk", 1_101))

        assertEquals(0, result.exitCode)
        assertTrue(result.log, result.log.startsWith("::warning::"))
        assertTrue(result.summary, result.summary.startsWith("**Warning:**"))
        listOf(result.log, result.summary).forEach {
            assertTrue(it, "1000 bytes on main, 1101 bytes here (+10.10%)" in it)
        }
    }

    @Test
    fun mainMayBeGivenAsItsSize() {
        val same = check(File("1000"), apk("same.apk", 1_100))
        assertEquals(0, same.exitCode)
        assertTrue(same.log, same.log.startsWith("Optimized APK: 1000 bytes on main, 1100 bytes here (+10.00%)"))
        val bigger = check(File("1000"), apk("bigger.apk", 1_101))
        assertEquals(0, bigger.exitCode)
        assertTrue(bigger.log, bigger.log.startsWith("::warning::"))
    }

    @Test
    fun aMissingOrEmptyApkOfMainWarnsAndPasses() {
        listOf(File(folder.root, "missing.apk"), apk("empty.apk", 0)).forEach { noApk ->
            val result = check(noApk, main)

            assertEquals(0, result.exitCode)
            assertTrue(result.log, result.log.startsWith("::warning::"))
            assertTrue(result.summary, result.summary.startsWith("**Warning:**"))
            listOf(result.log, result.summary).forEach { assertTrue(it, "could not be compared" in it) }
        }
    }

    @Test
    fun aMissingOrEmptyNewApkFails() {
        assertEquals(2, check(main, File(folder.root, "missing.apk")).exitCode)
        assertEquals(2, check(main, apk("empty.apk", 0)).exitCode)
    }

    private fun apk(name: String, size: Int): File = folder.newFile(name).apply { writeBytes(ByteArray(size)) }

    private class Result(val exitCode: Int, val log: String, val summary: String)

    private fun check(main: File, new: File): Result {
        val log = File(folder.root, "output.txt")
        val summary = File(folder.root, "summary.md").apply { writeText("") }
        val process =
            ProcessBuilder("bash", "../scripts/check-apk-size.sh", main.path, new.path)
                .redirectErrorStream(true)
                .redirectOutput(log)
                // Also keeps these results out of the real summary when the tests run in CI.
                .apply { environment()["GITHUB_STEP_SUMMARY"] = summary.path }
                .start()
        assertTrue("The script did not end", process.waitFor(30, TimeUnit.SECONDS))
        return Result(process.exitValue(), log.readText(), summary.readText())
    }
}
