package dev.migpbor.breu

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The script that installs KOReader and the test books. */
class PrepareEmulatorTest {
    /** It stops before it uses the network or adb. */
    @Test
    fun onlyAcceptsAnEmulator() {
        listOf(
            emptyList(),
            listOf("R5CY1234ABC"),
            listOf("192.168.0.2:5555"),
            listOf("emulator-")
        ).forEach { arguments ->
            val process =
                ProcessBuilder(listOf("bash", "../scripts/prepare-emulator.sh") + arguments)
                    .redirectErrorStream(true)
                    .start()
            assertTrue("The script did not end", process.waitFor(30, TimeUnit.SECONDS))
            assertEquals("$arguments", 2, process.exitValue())
        }
    }
}
