package dev.migpbor.breu

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The script that lets CI on main finish at once, with a fake `gh`. In doubt it finds nothing, and CI runs every gate. */
class TestedTreeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tree = "a".repeat(40)
    private val ci = ".github/workflows/ci.yml"

    @Test
    fun aRunThatPassedOnTheSameTreeIsNamed() {
        tested(7, "$tree 2100")
        assertEquals(0 to "https://ci/7 2100", find("7 false completed success $ci"))
    }

    @Test
    fun aRunThatDidNotPassIsSkipped() {
        listOf(7, 8, 9, 10).forEach { tested(it, "$tree 2100") }
        val runs =
            arrayOf(
                "7 false completed failure $ci",
                "8 false in_progress null $ci",
                "9 true completed success $ci",
                "10 false completed success .github/workflows/other.yml"
            )
        assertEquals(1 to "", find(*runs))
        tested(11, "$tree 2200")
        assertEquals(0 to "https://ci/11 2200", find(*runs, "11 false completed success $ci"))
    }

    /** A fork can change its own `ci.yml`, skip every gate and keep any tree. */
    @Test
    fun aRunOfAForkIsSkipped() {
        listOf(7, 8, 9).forEach { tested(it, "$tree 2100") }
        val forks = arrayOf("7 false completed success $ci 2", "8 false completed success $ci null")
        assertEquals(1 to "", find(*forks))
        assertEquals(0 to "https://ci/9 2100", find(*forks, "9 false completed success $ci 1"))
    }

    @Test
    fun anArtifactThatIsMissingDamagedOrOfOtherFilesIsSkipped() {
        val run = "7 false completed success $ci"
        assertEquals(1 to "", find(run))
        listOf("", tree, "$tree 0", "$tree many", "${"b".repeat(40)} 2100").forEach {
            tested(7, it)
            assertEquals(it, 1 to "", find(run))
        }
    }

    @Test
    fun noRunOrNoAnswerFindsNothing() {
        assertEquals(1 to "", find())
        File(folder.root, "runs").delete()
        assertEquals(1 to "", run(tree))
    }

    @Test
    fun onlyAWholeTreeIsAccepted() {
        listOf("", "main", tree.take(12)).forEach { assertEquals(it, 2, run(it).first) }
    }

    private fun tested(run: Int, text: String) = File(folder.root, "$run.txt").writeText("$text\n")

    private fun find(vararg runs: String): Pair<Int, String> {
        File(folder.root, "runs").writeText(runs.joinToString("") { "$it\n" })
        return run(tree)
    }

    private fun run(argument: String): Pair<Int, String> {
        val gh = File(folder.root, "gh")
        gh.writeText(File("src/test/resources/tested-tree/gh").readText())
        gh.setExecutable(true)
        val output = File(folder.root, "output.txt")
        val process =
            ProcessBuilder("bash", "../scripts/find-tested-tree.sh", argument)
                .redirectError(File(folder.root, "errors.txt"))
                .redirectOutput(output)
                .apply {
                    environment()["PATH"] = "${folder.root.path}:${environment()["PATH"]}"
                    environment()["FAKE"] = folder.root.path
                    environment()["TREE"] = tree
                }.start()
        assertTrue("The script did not end", process.waitFor(30, TimeUnit.SECONDS))
        return process.exitValue() to output.readText().trim()
    }
}
