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
            ArchitectureRule.ModulesReachThePhoneThroughData to listOf(
                "ModuleLaunchesActivity",
                "ModuleOpensLink",
                "ModuleStartsActivity",
                "ModuleUsesAppFolder",
                "ModuleUsesContentResolver",
                "ModuleUsesFile",
                "ModuleUsesPackageManager"
            ),
            ArchitectureRule.OnlyNewsUsesTheNetwork to listOf(
                "ClockUsesDownloadManager",
                "ClockUsesNetwork",
                "ClockUsesNetworkSocket",
                "ClockUsesSocketChannel",
                "ClockUsesUriToUrl"
            ),
            ArchitectureRule.OnlyNewsAndTasksWorkInTheBackground to listOf("ClockUsesAlarm", "ClockUsesWorkManager"),
            ArchitectureRule.NothingKeepsThePhoneBusy to listOf(
                "ClockKeepsScreenOn",
                "ClockStartsService",
                "ClockUsesHandlerTimer",
                "ClockUsesJobScheduler",
                "ClockUsesService",
                "ClockUsesTimer",
                "ClockUsesWakeLock",
                "NewsUsesWakeLock"
            ),
            ArchitectureRule.KoreaderFilesAreReadOnly to
                listOf("KoreaderDeletes", "KoreaderOpensForWriting", "KoreaderRenames", "KoreaderWrites"),
            ArchitectureRule.DataSourcesDoNotThrow to listOf("DataSourceRequires", "DataSourceThrows")
        )
        assertEquals(expected, ArchitectureRule.entries.associateWith { it.violations(fixtures) })
    }

    /** Other ways to do what the fixtures do. */
    @Test
    fun everyRuleCatchesTheOtherWays() {
        assertCaught(
            ArchitectureRule.ModulesReachThePhoneThroughData,
            "modules.clock",
            "java.nio.file.Files.readString(path)",
            "context.getExternalFilesDir(null)",
            "context.cacheDir",
            "context.openFileInput(name)",
            "context.getSharedPreferences(name, 0)",
            "import androidx.datastore.core.DataStore",
            "context.getContentResolver()",
            "import android.provider.CalendarContract",
            "import android.content.pm.LauncherApps",
            "context.startActivities(intents)",
            "activity.startActivityForResult(intent, 1)",
            "LocalUriHandler.current"
        )
        assertCaught(
            ArchitectureRule.OnlyNewsUsesTheNetwork,
            "data.apps",
            "uri.let(URI::toURL)",
            "import java.nio.channels.DatagramChannel",
            "import java.nio.channels.AsynchronousSocketChannel",
            "import java.net.*"
        )
        assertCaught(
            ArchitectureRule.NothingKeepsThePhoneBusy,
            "modules.tasks",
            "class Sync : JobService()",
            "class Sync : LifecycleService()",
            "context.startService(intent)",
            "context.bindService(intent, connection, 0)",
            "ForegroundInfo(1, notification)",
            "import java.util.*\nval clock = Timer()",
            "import kotlin.concurrent.fixedRateTimer",
            "object : CountDownTimer(1, 1) {}",
            "Executors.newScheduledThreadPool(1)",
            "Executors.newSingleThreadScheduledExecutor()",
            "Modifier.keepScreenOn()",
            "WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON"
        )
        assertCaught(
            ArchitectureRule.KoreaderFilesAreReadOnly,
            "data.koreader",
            "file.writeBytes(bytes)",
            "file.appendText(text)",
            "file.outputStream()",
            "file.bufferedWriter()",
            "FileOutputStream(file)",
            "FileWriter(file)",
            "RandomAccessFile(file, mode)",
            "resolver.openOutputStream(uri)",
            "resolver.openFileDescriptor(uri, \"wt\")",
            "source.copyTo(target)",
            "file.createNewFile()",
            "file.mkdirs()",
            "file.setLastModified(0)",
            "path.moveTo(other)",
            "Files.move(path, other)",
            "DocumentsContract.renameDocument(resolver, uri, name)",
            "folder.createFile(type, name)",
            "file.delete()",
            "files.forEach(File::delete)",
            "folder.deleteRecursively()",
            "resolver.delete(uri, null, null)",
            "resolver.update(uri, ContentValues(), null, null)"
        )
    }

    private fun assertCaught(rule: ArchitectureRule, packageName: String, vararg code: String) = assertEquals(
        "Code that $rule misses",
        emptyList<String>(),
        code.filterNot { rule.isBrokenBy("dev.migpbor.breu.$packageName", it) }
    )
}
