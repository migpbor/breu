package dev.migpbor.breu

import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Runs the autopilot on one open PR, with a fake `gh` that decides what CI says, and fake agents. */
class AutopilotTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val repo by lazy { File(folder.root, "repo") }
    private val fake by lazy { File(folder.root, "fake") }
    private val output by lazy { File(folder.root, "output.txt") }

    @Before
    fun createRepo() {
        fake.mkdirs()
        for (tool in listOf("gh", "claude", "agy")) {
            script(File(fake, tool), File("src/test/resources/autopilot/$tool").readText())
        }
        for (name in listOf("autopilot.sh", "review-pr.sh", "read-github.sh")) {
            script(File(repo, "scripts/$name"), File("../scripts/$name").readText())
        }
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
    fun mainThatFailsTwiceIsRepairedAndTheRunGoesOn() {
        // GitHub may still list the old run right after the repair was merged: "none" stands for that.
        val exit =
            autopilot("1 completed failure", "2 in_progress", "2 completed failure", "none", "1 completed success")
        assertEquals(0, exit)
        assertEquals(listOf("run rerun 99 --failed", "claude repair-99", "merge repair", "merge"), calls())
        val report = report()
        assertTrue(report, report.contains("- CI failed twice on main: https://ci/99"))
        assertTrue(report, report.contains("- repair of main merged: fix: main (PR #9)"))
    }

    @Test
    fun mainBrokenByTheLastMergeIsRepaired() {
        val exit =
            autopilot("1 completed success", "1 completed failure", "2 completed failure", "1 completed success")
        assertEquals(0, exit)
        assertEquals(listOf("merge", "run rerun 99 --failed", "claude repair-99", "merge repair"), calls())
    }

    @Test
    fun repairSessionAndReviewerGetTheRunAndTheRules() {
        assertEquals(0, autopilot("2 completed failure", "1 completed success"))
        val session = File(fake, "claude-args").readText()
        assertTrue(session, session.contains("https://ci/99"))
        assertTrue(session, session.contains("Never weaken, retry, skip or delete a test"))
        assertTrue(session, session.contains("never raise a tolerance"))
        assertTrue(
            session,
            session.contains("Do not change a reference image unless the new picture is really correct")
        )
        val review = File(fake, "review-9").readText()
        assertTrue(review, review.contains("CI failed twice on main: https://ci/99"))
        assertTrue(review, review.contains("weakens, retries, skips or deletes a test"))
        val issueReview = File(fake, "review-8").readText()
        assertTrue(issueReview, issueReview.contains("for issue #7."))
        assertTrue(issueReview, !issueReview.contains("CI failed twice on main"))
    }

    @Test
    fun reviewerSeesOnlyACopyOfTheCommittedFiles() {
        assertEquals(
            0,
            run("bash", "-ec", "echo rules > AGENTS.md; git add AGENTS.md; git commit -qm rules; git push -q")
        )
        File(repo, "local.properties").writeText("untracked")
        assertEquals(0, autopilot("1 completed success"))
        val reviewer = File(fake, "reviewer-8").readLines()
        val work = reviewer.first { it.startsWith("work ") }.removePrefix("work ")
        assertEquals("cwd $work/repo", reviewer.first())
        assertEquals(listOf("file ./AGENTS.md"), reviewer.filter { it.startsWith("file ") })
        val args = reviewer.first { it.startsWith("args ") }
        assertTrue(args, args.contains("\"toolPermission\":\"request-review\""))
        assertTrue(args, args.contains("\"allow\":[\"read_file($work)\"]"))
        assertTrue(args, !args.contains("--dangerously-skip-permissions"))
        // The model got the paths of the real checkout wrong, so it must not see them.
        val prompt = File(fake, "review-8").readText()
        assertTrue(prompt, prompt.contains("Read $work/repo/AGENTS.md"))
        assertTrue(prompt, !prompt.contains(repo.path) && !args.contains(repo.path))
    }

    @Test
    fun repairWithABlockingReviewIsFixedBeforeTheMerge() {
        File(fake, "reviews").writeText("The cause is not fixed\n")
        assertEquals(0, autopilot("2 completed failure", "1 completed success"))
        assertEquals(listOf("claude repair-99", "claude resumed", "merge repair", "merge"), calls())
        val fix = File(fake, "claude-args").readText().substringAfter("The reviewer found blocking problems")
        assertTrue(fix, fix.contains("The cause is not fixed"))
        assertTrue(fix, fix.contains("Never weaken, retry, skip or delete a test"))
    }

    @Test
    fun repairSessionThatFailsStopsTheRun() {
        File(fake, "claude-result").writeText("error")
        assertEquals(1, autopilot("2 completed failure"))
        assertEquals(listOf("claude repair-99"), calls())
        assertStopped("repair of main: Claude ended with an error")
    }

    @Test
    fun repairWithoutAPullRequestStopsTheRun() {
        File(fake, "claude-result").writeText("no pr")
        assertEquals(1, autopilot("2 completed failure"))
        assertEquals(listOf("claude repair-99"), calls())
        assertStopped("repair of main: no PR was opened")
    }

    @Test
    fun repairThatStaysRedStopsAfterALastFixWithHighEffort() {
        failUntilFixed(pr = 9, fixes = 5)
        assertEquals(1, autopilot("2 completed failure"))
        assertEquals(listOf("claude repair-99") + allFixes, calls())
        assertStopped("repair of main: PR #9 still has problems after three fixes")
    }

    @Test
    fun repairThatPassesOnTheLastTryIsMerged() {
        failUntilFixed(pr = 9, fixes = 4)
        assertEquals(0, autopilot("2 completed failure", "1 completed success"))
        assertEquals(listOf("claude repair-99") + allFixes + listOf("merge repair", "merge"), calls())
    }

    @Test
    fun lastTryNeedsACleanReviewToo() {
        File(fake, "reviews").writeText("The cause is not fixed\n".repeat(5))
        assertEquals(1, autopilot("2 completed failure"))
        assertEquals(listOf("claude repair-99") + allFixes, calls())
        assertStopped("repair of main: PR #9 still has problems after three fixes")
    }

    @Test
    fun issueThatStaysRedStopsAfterALastFixWithHighEffort() {
        startSession()
        failUntilFixed(pr = 8, fixes = 5)
        assertEquals(1, autopilot("1 completed success"))
        assertEquals(allFixes, calls())
        val sessions = Regex("--resume (\\S+)").findAll(File(fake, "claude-args").readText())
        assertEquals(List(4) { "session-7" }, sessions.map { it.groupValues[1] }.toList())
        val log = output.readLines().map { it.substringAfter("] ") }
        val lastTry = log.indexOf("#7: last try, Claude is fixing the problems with high effort")
        assertEquals("#7: PR #8, round 5, waiting for CI and Gemini", log[lastTry + 1])
        assertEquals(3, log.take(lastTry).count { it == "#7: Claude is fixing the problems" })
        // ~/breu-relay.sh looks for these words.
        assertEquals("STOPPED: #7: PR #8 still has problems after three fixes", log.last())
    }

    @Test
    fun issueThatPassesOnTheLastTryIsMerged() {
        startSession()
        failUntilFixed(pr = 8, fixes = 4)
        assertEquals(0, autopilot("1 completed success"))
        assertEquals(allFixes + "merge", calls())
    }

    @Test
    fun issueThatPassesAfterThreeFixesNeverUsesHighEffort() {
        startSession()
        failUntilFixed(pr = 8, fixes = 3)
        assertEquals(0, autopilot("1 completed success"))
        assertEquals(List(3) { "claude resumed" } + "merge", calls())
        val session = File(fake, "claude-args").readText()
        assertTrue(session, !session.contains("--effort"))
    }

    @Test
    fun mainStillRedAfterTheRepairStopsWithoutASecondOne() {
        val exit = autopilot("2 completed failure", "1 completed failure", "2 completed failure")
        assertEquals(1, exit)
        assertEquals(listOf("claude repair-99", "merge repair", "run rerun 100 --failed"), calls())
        assertStopped("main is still broken after the repair, see https://ci/100")
    }

    @Test
    fun newFailureAfterAGreenMainIsRepairedAgain() {
        val exit =
            autopilot("2 completed failure", "1 completed success", "2 completed failure", "2 completed failure")
        assertEquals(1, exit)
        val repairs = listOf("claude repair-99", "merge repair", "merge", "claude repair-100", "merge repair")
        assertEquals(repairs, calls())
        assertStopped("main is still broken after the repair, see https://ci/101")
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

    /** Claude writes the PR of the issue, as if the other one did not exist. */
    @Test
    fun pullRequestOfAForkIsNeverUsed() = assertPullRequestIsNeverUsed("pr-8-fork")

    @Test
    fun pullRequestOfAnotherAuthorIsNeverUsed() = assertPullRequestIsNeverUsed("pr-8-author")

    @Test
    fun pullRequestThatIsOfAForkAfterItsReviewIsNotMerged() = assertCheckedAgainBeforeTheMerge("pr-8-fork")

    @Test
    fun pullRequestThatIsOfAnotherAuthorAfterItsReviewIsNotMerged() = assertCheckedAgainBeforeTheMerge("pr-8-author")

    @Test
    fun issueOfAnotherAuthorIsNeverUsed() {
        ofAStranger("issue-author")
        assertEquals(1, autopilot("1 completed success"))
        assertEquals(emptyList<String>(), calls())
        assertTrue("No agent ran", !File(fake, "claude-args").exists() && !File(fake, "review-8").exists())
        assertStopped("#7: the issue is not known to be of the owner")
    }

    @Test
    fun reviewerIsNotStartedForTextOfAnotherAuthor() {
        for (what in listOf("pr-8-fork", "pr-8-author", "issue-author")) {
            ofAStranger(what)
            assertEquals(what, 1, run("scripts/review-pr.sh", "8"))
            assertTrue(output.readText(), output.readText().contains("Refused: "))
            assertTrue(what, !File(fake, "review-8").exists())
            File(fake, what).delete()
        }
        assertEquals(0, run("scripts/review-pr.sh", "8"))
    }

    @Test
    fun commentOfAnotherAuthorDoesNotReachTheReviewer() {
        assertEquals(0, autopilot("1 completed success"))
        assertOnlyOwner(File(fake, "review-8").readText())
    }

    /** The first step of the skill names the command that gives the issue to Claude, so that command runs here. */
    @Test
    fun commentOfAnotherAuthorDoesNotReachClaude() {
        val skill = File("../.claude/skills/work-issue/SKILL.md").readText()
        val command = checkNotNull(Regex("1\\. Read it with `(.+?)`").find(skill)).groupValues[1]
        assertEquals(0, run("bash", "-c", command.replace("\$ARGUMENTS", "7")))
        assertOnlyOwner(output.readText())
        assertEquals(0, run("scripts/read-github.sh", "pr-comments", "8"))
        assertOnlyOwner(output.readText())
        assertEquals("Comment, review and line", 3, output.readText().split("owner says").size - 1)
        assertEquals(0, run("scripts/read-github.sh", "issues"))
        assertEquals("#7 OPEN Test", output.readText().trim())
    }

    @Test
    fun agentsAreToldOnlyTheCommandsThatFilter() {
        val unfiltered = listOf("gh issue view", "gh issue list", "gh pr view", "gh pr list")
        val skills = File("../.claude/skills").walk().filter { it.isFile }.toList()
        assertTrue("There are skills", skills.isNotEmpty())
        for (file in skills) {
            assertEquals(file.path, emptyList<String>(), unfiltered.filter { it in file.readText() })
        }
        val settings = File("../.claude/settings.json").readText()
        for (command in unfiltered) assertTrue(command, settings.contains("\"Bash($command *)\""))
        assertEquals(0, autopilot("2 completed failure", "1 completed success"))
        val session = File(fake, "claude-args").readText()
        assertTrue(session, session.contains("comments only with scripts/read-github.sh"))
    }

    @Test
    fun onlyPullRequestRunsShareAConcurrencyGroup() {
        val group =
            File("../.github/workflows/ci.yml").readLines().map { it.trim() }.single { it.startsWith("group:") }
        val expected = "group: ci-\${{ github.event_name == 'pull_request' && github.ref || github.run_id }}"
        assertEquals(expected, group)
    }

    private fun ofAStranger(what: String) = File(fake, what).writeText("stranger\n")

    private fun assertPullRequestIsNeverUsed(what: String) {
        ofAStranger(what)
        assertEquals(0, autopilot("1 completed success"))
        // The fake gives PR 9 the same name in its calls, whatever it is for.
        assertEquals(listOf("claude issue-7", "merge repair"), calls())
        assertTrue("PR 8 was not reviewed", !File(fake, "review-8").exists())
    }

    private fun assertCheckedAgainBeforeTheMerge(what: String) {
        File(fake, "after-review-8").writeText("$what\n")
        assertEquals(1, autopilot("1 completed success"))
        assertEquals(emptyList<String>(), calls())
        assertTrue("PR 8 was reviewed", File(fake, "review-8").exists())
        assertStopped("#7: PR #8 is not known to be of the owner, so it is not merged")
    }

    private fun assertOnlyOwner(text: String) {
        assertTrue(text, text.contains("owner says"))
        assertTrue(text, !text.contains("stranger"))
    }

    private fun autopilot(vararg main: String, limit: Int = 60): Int {
        File(fake, "main").writeText(main.joinToString("\n", postfix = "\n"))
        return run("scripts/autopilot.sh", "7", limit = limit)
    }

    private val ownVariables = listOf("GIT_", "AUTOPILOT_", "REVIEW_")

    /** Every fix that one PR can get, as the fake `claude` writes them. */
    private val allFixes = List(3) { "claude resumed" } + "claude resumed high"

    /** The autopilot wrote PR 8 in an earlier run, so it has a session to continue. */
    private fun startSession() {
        File(repo, ".git/autopilot").mkdirs()
        File(repo, ".git/autopilot/7.session").writeText("session-7\n")
    }

    private fun failUntilFixed(pr: Int, fixes: Int) = File(fake, "red-$pr").writeText("$fixes\n")

    private fun calls(): List<String> = File(fake, "calls").takeIf { it.exists() }?.readLines().orEmpty()

    private fun report(): String = File(repo, ".git/autopilot/report.md").readText()

    private fun assertStopped(message: String) {
        val report = report()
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
            // The autopilot runs these tests too, with its own variables, which would change what the script does.
            keys.removeAll { name -> ownVariables.any { name.startsWith(it) } }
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
