package dev.migpbor.breu.architecture

import com.lemonappdev.konsist.api.Konsist
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureTest {
    // Absolute paths, so that other checkouts inside the project folder (.claude/worktrees) are never read.
    private val app = Konsist.scopeFromExternalDirectory(File("src/main/kotlin").absolutePath)
    private val fixtures = Konsist.scopeFromExternalDirectory(File("src/test/resources/architecture").absolutePath)

    @Test
    fun readsTheAppSources() = assertTrue(app.files.any { it.name == "MainActivity" })

    @Test
    fun appFollowsEveryRule() = ArchitectureRule.entries.forEach { rule ->
        assertEquals("Files that break $rule", emptyList<String>(), rule.violations(app))
    }

    /** The other fixtures, such as NewsUsesNetwork, are allowed and must not be reported. */
    @Test
    fun everyRuleCatchesItsViolations() {
        val expected = mapOf(
            ArchitectureRule.ModulesStandAlone to listOf("ModuleUsesModule", "ModuleUsesPlatform"),
            ArchitectureRule.OnlyNewsUsesTheNetwork to listOf("ClockUsesNetwork"),
            ArchitectureRule.OnlyNewsAndTasksWorkInTheBackground to
                listOf("ClockUsesAlarm", "ClockUsesWakeLock", "ClockUsesWorkManager"),
            ArchitectureRule.DataSourcesDoNotThrow to listOf("DataSourceRequires", "DataSourceThrows")
        )
        assertEquals(expected, ArchitectureRule.entries.associateWith { it.violations(fixtures) })
    }
}
