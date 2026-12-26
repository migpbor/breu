package dev.migpbor.breu

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Runs the autopilot on one open, green PR, with a fake `gh` that decides what CI on main says. */
class AutopilotTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val repo by lazy { File(folder.root, "repo") }
    private val fake by lazy { File(folder.root, "fake") }
    private val output by lazy { File(folder.root, "output.txt") }

    @Before
    fun createRepo() {
        fake.mkdirs()
        script(File(fake, "gh"), File("src/test/resources/autopilot/gh").readText())
        script(File(repo, "scripts/autopilot.sh"), File("../scripts/autopilot.sh").readText())
        script(File(repo, "scripts/review-pr.sh"), "echo 'No blocking problems'")
        val setup =
            """
            git init -q --bare -b main ../origin.git
            git init -q -b main
            git commit -q --allow-empty -m first
            git remote add origin ../origin.git
            git push -q -u origin main
            """.trimIndent()
        assertEquals(0, run("bash", "-ec", setup))
    }

    @Test
    fun greenMainMerges() {
        assertEquals(0, autopilot("1 completed success"))
        assertEquals(listOf("merge"), calls())
    }

    @Test
    fun mainThatFailsOnceIsRerunAndMerges() {
        // GitHub may still answer with the old result right after the rerun.
        val exit =
            autopilot("1 completed failure", "1 completed failure", "2 in_progress", "2 completed success")
        assertEquals(0, exit)
        assertEquals(listOf("run rerun 99 --failed", "merge"), calls())
    }

    @Test
    fun mainThatFailsTwiceStopsBeforeTheMerge() {
        assertEquals(1, autopilot("1 completed failure", "2 in_progress", "2 completed failure"))
        assertEquals(listOf("run rerun 99 --failed"), calls())
        assertStopped("main is broken: CI failed again after a rerun, see https://ci/99")
    }

    @Test
    fun mainInProgressIsWaitedFor() {
        assertEquals(0, autopilot("none", "1 queued", "1 in_progress", "1 completed success"))
        assertEquals(listOf("merge"), calls())
        assertEquals("Every state was read", "1 completed success", File(fake, "main").readText().trim())
    }

    @Test
    fun mainThatDoesNotFinishStopsAtTheTimeLimit() {
        assertEquals(1, autopilot("1 in_progress", limit = 1))
        assertEquals(emptyList<String>(), calls())
        assertStopped("CI on main did not finish in 1 seconds: https://ci/99 is in_progress")
    }

    @Test
    fun mainWithoutARunStopsAtTheTimeLimit() {
        assertEquals(1, autopilot("none", limit = 1))
        assertEquals(emptyList<String>(), calls())
        assertStopped("no CI run found for commit")
    }

    @Test
    fun mainBrokenByTheLastMergeStopsTheRun() {
        assertEquals(1, autopilot("1 completed success", "1 completed failure", "2 completed failure"))
        assertEquals(listOf("merge", "run rerun 99 --failed"), calls())
        assertStopped("main is broken")
    }

    @Test
    fun onlyPullRequestRunsShareAConcurrencyGroup() {
        val group =
            File("../.github/workflows/ci.yml").readLines().map { it.trim() }.single { it.startsWith("group:") }
        val expected = "group: ci-\${{ github.event_name == 'pull_request' && github.ref || github.run_id }}"
        assertEquals(expected, group)
    }

    private fun autopilot(vararg main: String, limit: Int = 60): Int {
        File(fake, "main").writeText(main.joinToString("\n", postfix = "\n"))
        return run("scripts/autopilot.sh", "7", limit = limit)
    }

    private fun calls(): List<String> = File(fake, "calls").takeIf { it.exists() }?.readLines().orEmpty()

    private fun assertStopped(message: String) {
        val report = File(repo, ".git/autopilot/report.md").readText()
        assertTrue(report, report.contains("- Stopped: ") && report.contains(message))
    }

    private fun script(file: File, text: String) {
        file.parentFile?.mkdirs()
        file.writeText(text)
        file.setExecutable(true)
    }

    private fun run(vararg command: String, limit: Int = 60): Int {
        val builder =
            ProcessBuilder(*command)
                .directory(repo)
                .redirectErrorStream(true)
                .redirectOutput(output)
        builder.environment().apply {
            keys.removeAll { it.startsWith("GIT_") }
            put("PATH", "${fake.path}:${get("PATH")}")
            put("FAKE", fake.path)
            put("GIT_CONFIG_GLOBAL", "/dev/null")
            for (role in listOf("AUTHOR", "COMMITTER")) {
                put("GIT_${role}_NAME", "Test")
                put("GIT_${role}_EMAIL", "test@example.com")
            }
            // Set, so the script does not start itself again through systemd-inhibit.
            put("AUTOPILOT_AWAKE", "1")
            put("AUTOPILOT_POLL", "0.1")
            put("AUTOPILOT_MAIN_LIMIT", "$limit")
        }
        val process = builder.start()
        val ended = process.waitFor(60, TimeUnit.SECONDS)
        if (!ended) process.destroyForcibly()
        assertTrue("The script did not end:\n${output.readText()}", ended)
        return process.exitValue()
    }
}
