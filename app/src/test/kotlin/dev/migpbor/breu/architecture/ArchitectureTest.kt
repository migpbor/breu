package dev.migpbor.breu.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureTest {
    // Absolute paths, so that other checkouts inside the project folder (.claude/worktrees) are never read.
    private val app = Konsist.scopeFromExternalDirectory(File("src/main/kotlin").absolutePath)
    private val fixtures = Konsist.scopeFromExternalDirectory(File("src/test/resources/architecture").absolutePath)
    private val textFixtures =
        Konsist.scopeFromExternalDirectory(File("src/test/resources/architecture/text").absolutePath)

    @Test
    fun readsTheAppSources() = assertTrue(app.files.any { it.name == "MainActivity" })

    @Test
    fun appFollowsEveryRule() = ArchitectureRule.entries.forEach { rule ->
        assertEquals("Files that break $rule", emptyList<String>(), rule.violations(app))
    }

    /**
     * The other fixtures, such as NewsUsesNetwork, ModuleUsesSlots and NotificationsService, are allowed and must not be
     * reported.
     */
    @Test
    fun everyRuleCatchesItsViolations() {
        val expected = mapOf(
            ArchitectureRule.ModulesStandAlone to listOf("ModuleUsesModule", "ModuleUsesPlatform"),
            ArchitectureRule.LayersPointDown to listOf("DataUsesLayout", "PlatformUsesData", "ScreenUsesModule"),
            ArchitectureRule.ModulesReachThePhoneThroughData to listOf(
                "ModuleLaunchesActivity",
                "ModuleOpensLink",
                "ModuleStartsActivity",
                "ModuleUsesAppFolder",
                "ModuleUsesContentResolver",
                "ModuleUsesFile",
                "ModuleUsesPackageManager"
            ),
            ArchitectureRule.ModulesLeaveTheDrawingToTheTheme to
                listOf("ModuleDrawsCheckbox", "ModuleDrawsDivider", "ModuleDrawsProgress"),
            ArchitectureRule.LooksComeFromTheTheme to listOf("ScreenDrawsItsColor"),
            ArchitectureRule.SettingsShareOneFrame to
                listOf("ModuleScreenDrawsItsFrame", "SettingsDrawTheirFrame", "SetupDrawsItsFrame"),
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
                "ClockListensToNotifications",
                "ClockStartsService",
                "ClockUsesHandlerTimer",
                "ClockUsesJobScheduler",
                "ClockUsesService",
                "ClockUsesTimer",
                "ClockUsesWakeLock",
                "NewsUsesWakeLock",
                "NotificationsHaveAnotherService"
            ),
            ArchitectureRule.NotificationsStayInMemory to
                listOf("ExportUsesNotifications", "NotificationsAreLogged", "NotificationsAreSaved"),
            ArchitectureRule.KoreaderFilesAreReadOnly to
                listOf("KoreaderDeletes", "KoreaderOpensForWriting", "KoreaderRenames", "KoreaderWrites"),
            ArchitectureRule.DataSourcesDoNotThrow to listOf("DataSourceRequires", "DataSourceThrows")
        )
        assertEquals(expected, ArchitectureRule.entries.associateWith { it.violations(fixtures) })
    }

    /**
     * The two caches are made again from the books when they are damaged, so they have nothing of the user to keep.
     * `TasksSource` has a database, which is no small file but is copied in the same way. `ExportSource` writes a file
     * outside Breu and never reads it.
     */
    @Test
    fun smallFilesShareOneWayToReadAndSave() {
        val ownCode = Regex("DataStoreFactory|AtomicFile|decodeFromString|encodeToString\\(|keepCorruptCopy\\(")
        assertEquals(
            listOf("BookCache", "CorruptCopy", "ExportSource", "JsonFile", "LibraryCache", "TasksSource"),
            app.files.filter { it.packagee?.name.orEmpty().startsWith("dev.migpbor.breu.data") }
                .filter { ownCode.containsMatchIn(it.text) }
                .map { it.name }
                .sorted()
        )
    }

    /** The rule above says what a screen must not draw, and this one that it has the frame. */
    @Test
    fun everyScreenOfSettingsHasTheFrame() {
        val packages = listOf("ui.settings", "core.edit", "core.setup").map { "dev.migpbor.breu.$it" }
        // A module has the ones about apps, because it knows how apps look.
        val ofModules = listOf("AppsScreen", "FocusScreen", "PauseScreen")
        val screens = app.files.filter { it.packagee?.name in packages || it.name in ofModules }
            .flatMap { it.functions() }
            .filter { it.name.endsWith("Screen") && it.hasPublicOrDefaultModifier }
        assertEquals(
            listOf(
                "AppearanceScreen",
                "AppsScreen",
                "ButtonSettingsScreen",
                "EditScreen",
                "FirstRunScreen",
                "FocusScreen",
                "HelpScreen",
                "PagesScreen",
                "PauseScreen",
                "PositionScreen",
                "RestoreScreen",
                "SettingsScreen",
                "SetupScreen",
                "ThemeScreen"
            ),
            screens.map { it.name }.sorted()
        )
        assertEquals(emptyList<String>(), screens.filterNot { "ScreenFrame(" in it.text }.map { it.name })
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
            "import android.appwidget.AppWidgetHost",
            "context.startActivities(intents)",
            "activity.startActivityForResult(intent, 1)",
            "LocalUriHandler.current"
        )
        assertCaught(
            ArchitectureRule.ModulesLeaveTheDrawingToTheTheme,
            "modules.reading",
            "Modifier.border(1.dp, color)",
            "Modifier.background(color)",
            "import androidx.compose.foundation.border as edge",
            "Modifier.drawBehind { drawLine(color, start, end) }",
            "Modifier.drawWithContent { drawContent() }",
            "Modifier.clip(edges)",
            "Modifier.shadow(1.dp)",
            "Canvas(Modifier.size(8.dp)) { drawCircle(color) }",
            "val edges = RoundedCornerShape(4.dp)",
            "val edges = BreuTheme.shapes.other",
            "BorderStroke(1.dp, color)",
            "VerticalDivider()",
            "Surface(color = color) {}",
            "RadioButton(selected = true, onClick = null)",
            "Switch(checked = true, onCheckedChange = null)",
            "LinearProgressIndicator(progress = { 0.5f })",
            "CircularProgressIndicator()",
            "OutlinedCard {}",
            "OutlinedTextField(text)",
            "Button(onClick) {}",
            "import androidx.compose.material3.TextButton"
        )
        assertCaught(
            ArchitectureRule.LayersPointDown,
            "ui.settings",
            "import dev.migpbor.breu.platform.HomeRole",
            "import dev.migpbor.breu.modules.apps.AppPicker"
        )
        assertCaught(
            ArchitectureRule.LooksComeFromTheTheme,
            "modules.clock",
            "Text(text, color = Color(0xFF888888))",
            "Text(text, color = Color(red = 1f, green = 1f, blue = 1f))",
            "Text(text, color = Color.DarkGray)",
            "val edges = RoundedCornerShape(4.dp)",
            "TextStyle(fontFamily = FontFamily.Serif)",
            "style.copy(fontSize = 14.sp)",
            "Modifier.padding(horizontal = 12.dp)",
            "Arrangement.spacedBy(8.dp)"
        )
        assertCaught(
            ArchitectureRule.SettingsShareOneFrame,
            "core.edit",
            "BreuScreen { }",
            "Surface(color = color) {}",
            "Scaffold { }",
            "Modifier.systemBarsPadding()",
            "Modifier.windowInsetsPadding(WindowInsets.systemBars)",
            "Modifier.padding(start = BreuTheme.margins.left)",
            "Text(text, style = BreuTheme.typography.moduleTitle)"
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
            "class Tile : TileService()",
            "class Watcher : AccessibilityService()",
            "import android.service.notification.NotificationListenerService",
            "class NotificationsService : NotificationListenerService()",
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
            ArchitectureRule.NothingKeepsThePhoneBusy,
            "data.notifications",
            "class Other : NotificationListenerService()",
            "import android.service.notification.NotificationListenerService as Listener",
            "class NotificationsService : Service()",
            "class NotificationsService : NotificationListenerService() { fun stay() = startForeground(1, it) }"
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

    /** The previews show the tokens, so they must use them too. */
    @Test
    fun previewsTakeTheirLooksFromTheTheme() {
        val previews = Konsist.scopeFromExternalDirectory(File("src/debug/kotlin").absolutePath)
        assertTrue(previews.files.any { it.name == "ThemePreviewScreen" })
        assertEquals(emptyList<String>(), ArchitectureRule.LooksComeFromTheTheme.violations(previews))
    }

    @Test
    fun looksOfTheThemeAreAllowed() = assertEquals(
        emptyList<String>(),
        listOf(
            "Modifier.background(Color.Transparent, BreuTheme.shapes.other)",
            "val marker = Color(result.value)",
            "Modifier.padding(start = 0.dp, end = BreuTheme.spacing.small)",
            "style.copy(fontSize = size.sp)"
        ).filter { ArchitectureRule.LooksComeFromTheTheme.isBrokenBy("dev.migpbor.breu.modules.clock", it) }
    )

    /**
     * The rule about the looks finds only a number written in the padding itself. These two are in a drawing, and no token
     * has their size. Another one belongs here only for the same reason.
     */
    @Test
    fun distancesWithANameAreTokensToo() = assertEquals(
        listOf("AboveWeekList", "TitleGap"),
        namedDistances(app.files.filterNot { it.packagee?.name == "dev.migpbor.breu.ui.theme" }.map { it.text })
    )

    @Test
    fun aDistanceWithANameIsCaught() {
        assertEquals(
            listOf("AboveTitle", "Around", "Below", "Beside", "LeastGap"),
            namedDistances(
                listOf(
                    "Modifier.padding(horizontal = Beside, vertical = BreuTheme.spacing.small)",
                    "Arrangement.spacedBy(LeastGap)",
                    "Modifier.padding(top = if (isFirst(row)) AboveTitle else 0.dp)",
                    "PaddingValues(Around)",
                    "Modifier.padding(\n    bottom = Below\n)",
                    "val LeastGap = 6.dp\nprivate val AboveTitle: Dp = 12.dp\ninternal val Beside = 18.dp",
                    "val Around = 2.5.dp\nval Below = 16.dp"
                )
            )
        )
        assertEquals(
            "A size, and a distance from the tokens",
            emptyList<String>(),
            namedDistances(
                listOf("val Height = 44.dp\nval gap = BreuTheme.spacing.small\nModifier.height(Height).padding(gap)")
            )
        )
    }

    /**
     * `rememberSaves` stops waiting when the page is left or Breu is paused, and a scope of the page does not, because the
     * page stays composed. `FoldersSetup` has nothing to show once its screen is gone.
     */
    @Test
    fun modulesWaitForASaveWithRememberSaves() = assertEquals(
        listOf("FoldersSetup"),
        app.files.filter { it.packagee?.name.orEmpty().startsWith("dev.migpbor.breu.modules.") }
            .filter { "rememberCoroutineScope()" in it.text }
            .map { it.name }
    )

    @Test
    fun appTextComesFromStringResources() =
        assertEquals("Text that belongs in strings.xml", emptyMap<String, List<String>>(), textIn(app))

    @Test
    fun hardCodedTextIsCaught() = assertEquals(
        mapOf(
            "HardCodedActionLabel" to listOf("\"Open the book\""),
            "HardCodedDescription" to listOf("\"Book cover\""),
            "HardCodedText" to listOf("\"Current book\"")
        ),
        textIn(textFixtures)
    )

    /** Other ways to show text, and code that is hard to read around it. */
    @Test
    fun hardCodedTextIsCaughtTheOtherWays() = assertEquals(
        "Text that the check misses",
        emptyList<String>(),
        listOf(
            "val title = \"Book\"\nText(title)",
            "val title: String get() = \"Book\"",
            "QuietLine(\"Book\")",
            "fun Line(text: String = \"Book\") = Text(text)",
            "Text(if (id == other) \"Book\" else name)",
            "Text(text = name + \"Book\")",
            "Text(\"\"\"Book\"\"\")",
            "Text(\"\\u00c1\")",
            "Text(\"\${pages}p\")",
            "Text(\"\${if (many) \"Books\" else name}\")",
            "Text(\"\${link(\"//\")}\", \"Book\")",
            "Text(name.trim('\"'), \"Book\")",
            "Text(\"Book\", Modifier.testTag(\"title\"))",
            "Item(key = \"book\", label = \"Book\")",
            "Item(key = \"book\") { Text(\"Book\") }",
            "fun Line(style: Style, id: Int) = Text(\"Book\")",
            "val id = \"book\"\nval title = \"Book\"",
            "customActions = listOf(CustomAccessibilityAction(\"Book\") { true })",
            "Toast.makeText(context, \"Book\", Toast.LENGTH_SHORT)"
        ).filter { hardCodedText("import androidx.compose.material3.Text\n$it").isEmpty() }
    )

    @Test
    fun textWithoutLanguageIsAllowed() = assertEquals(
        emptyList<String>(),
        listOf(
            "Text(\"\")",
            "Text(\"\\n\")",
            "Text(\"\$count / \${total}%\")",
            "/* Text(\"Book\") */",
            "val id: String =\n    \"book\"",
            "items(books, key = { \"book \${it.path}\" }) {}",
            "Modifier.semantics { testTag = \"book\" }",
            "throw IllegalStateException(\"No book\")"
        ).flatMap { hardCodedText("import androidx.compose.material3.Text\n$it") }
    )

    /** The measures with a name that some file of [code] uses as a distance. */
    private fun namedDistances(code: List<String>): List<String> {
        val all = code.joinToString("\n")
        val named = Regex("""\bval (\w+)(?:: Dp)? = \d[\d.]*\.dp\b""").findAll(all).map { it.groupValues[1] }.toSet()
        // With calls inside, two levels deep.
        return Regex(
            """\b(?:\w*[pP]adding(?:Values)?|spacedBy)\(((?:[^()]|\((?:[^()]|\([^()]*\))*\))*)\)"""
        ).findAll(all)
            .flatMap { Regex("""\w+""").findAll(it.groupValues[1]) }
            .map { it.value }
            .filter { it in named }
            .distinct()
            .sorted()
            .toList()
    }

    /** The literals to move to strings.xml, by file. */
    private fun textIn(scope: KoScope): Map<String, List<String>> =
        scope.files.associate { it.name to hardCodedText(it.text) }.filterValues { it.isNotEmpty() }.toSortedMap()

    private fun assertCaught(rule: ArchitectureRule, packageName: String, vararg code: String) = assertEquals(
        "Code that $rule misses",
        emptyList<String>(),
        code.filterNot { rule.isBrokenBy("dev.migpbor.breu.$packageName", it) }
    )
}
