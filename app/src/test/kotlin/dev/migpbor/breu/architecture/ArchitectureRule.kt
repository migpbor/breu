package dev.migpbor.breu.architecture

import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration

private const val ROOT = "dev.migpbor.breu"

/** The Architecture row of docs/VERIFICATION.md. Each rule tells whether a file breaks it. */
enum class ArchitectureRule(private val matches: (packageName: String, code: String) -> Boolean) {
    ModulesStandAlone({ packageName, code ->
        moduleOf(packageName)?.let { own ->
            PLATFORM.containsMatchIn(code) || MODULE.findAll(code).any { it.groupValues[1] != own }
        } ?: false
    }),

    /** Only the registry knows the modules, and only `data` uses `platform`. `MainActivity` puts all of them together. */
    LayersPointDown({ packageName, code ->
        when {
            packageName.isIn("platform") -> UPPER_LAYERS.containsMatchIn(code) || DATA.containsMatchIn(code)

            packageName.isIn("data") -> UPPER_LAYERS.containsMatchIn(code)

            packageName.isIn("core", "ui") -> PLATFORM.containsMatchIn(code) ||
                (!packageName.isIn("core.module") && MODULE.containsMatchIn(code))

            else -> false
        }
    }),

    ModulesReachThePhoneThroughData({ packageName, code ->
        moduleOf(packageName) != null && listOf(FILES, PHONE_DATA, ACTIVITIES).any { it.containsMatchIn(code) }
    }),

    /** The theme draws the parts, so a module asks for them, as in `BreuDivider()`. */
    ModulesLeaveTheDrawingToTheTheme({ packageName, code ->
        moduleOf(packageName) != null && listOf(DRAWING, MATERIAL_PARTS).any { it.containsMatchIn(code) }
    }),

    /** Only what is written in one expression. A measure with a name, such as one from a drawing, is left to the review. */
    LooksComeFromTheTheme({ packageName, code ->
        packageName.isIn("core", "ui", "modules", "preview") && !packageName.isIn("ui.theme") &&
            OWN_LOOKS.containsMatchIn(code)
    }),

    /** Every screen of settings, of edit mode, of a setup and of a module has the one of `ScreenFrame`, with its margins and title. */
    SettingsShareOneFrame({ packageName, code ->
        (packageName.isIn("ui.settings", "core.edit", "core.setup") || SCREENS.containsMatchIn(code)) &&
            FRAME_ITSELF !in code && FRAME.containsMatchIn(code)
    }),

    OnlyNewsUsesTheNetwork({ packageName, code ->
        !packageName.isIn("modules.news", "data.rss") && NETWORK.containsMatchIn(code)
    }),

    OnlyNewsAndTasksWorkInTheBackground({ packageName, code ->
        !packageName.isIn("modules.news", "modules.tasks", "data.rss", "data.tasks") &&
            BACKGROUND.containsMatchIn(code)
    }),

    /**
     * News refreshes with WorkManager and tasks remind with alarms, so not even they need any of this. The one exception
     * is the class that Android needs to give the notifications.
     */
    NothingKeepsThePhoneBusy({ packageName, code ->
        val others = if (packageName == NOTIFICATIONS_PACKAGE) code.withoutTheNotificationsService() else code
        listOf(AWAKE, JOBS_AND_SERVICES, TIMERS).any { it.containsMatchIn(others) }
    }),

    /** What a notification says is never saved, logged or exported. */
    NotificationsStayInMemory({ packageName, code ->
        when {
            packageName == NOTIFICATIONS_PACKAGE -> listOf(FILES, SAVES_OR_LOGS).any { it.containsMatchIn(code) }
            packageName.isIn("data") -> NOTIFICATIONS.containsMatchIn(code)
            else -> false
        }
    }),

    /** Breu's own data, such as the folder choice or a cache, is saved in another data package. */
    KoreaderFilesAreReadOnly({ packageName, code ->
        packageName.isIn("data.koreader") && CHANGES_FILES.containsMatchIn(code)
    }),

    DataSourcesDoNotThrow({ packageName, code ->
        packageName.isIn("data") && THROWING.containsMatchIn(code)
    });

    /** The names of the files in [scope] that break this rule. */
    fun violations(scope: KoScope): List<String> = scope.files
        .filter { isBrokenBy(it.packageName, it.text) }
        .map { it.name }
        .sorted()

    fun isBrokenBy(packageName: String, text: String): Boolean = matches(packageName, text.withoutComments())
}

private val PLATFORM = Regex("""\bdev\.migpbor\.breu\.platform\b""")
private val DATA = Regex("""\bdev\.migpbor\.breu\.data\b""")
private val UPPER_LAYERS = Regex("""\bdev\.migpbor\.breu\.(core|ui|modules)\b""")
private val MODULE = Regex("""\bdev\.migpbor\.breu\.modules\.(\w+)""")

/** The folders have no import when they come from a Context. Settings files and databases are files too. */
private val FILES =
    Regex(
        """\bjava\.io\.(?!IOException\b)|\bjava\.nio\.(file|channels)\b|\bkotlin\.io\.path\b|""" +
            """\b\w*([fF]iles|[cC]ache|[dD]ata)Dirs?\b|\bgetDir\b|\bopenFile(Input|Output)\b|""" +
            """\bandroid\.os\.(Environment|ParcelFileDescriptor)\b|[sS]haredPreferences|""" +
            """\bandroid\.database\b|\bandroidx\.(datastore|documentfile|room|sqlite)\b"""
    )
private val PHONE_DATA =
    Regex(
        """[cC]ontentResolver\b|\bContentProviderClient\b|\bandroid\.provider\.|""" +
            """[pP]ackageManager\b|\bLauncherApps\b|\bandroid\.content\.pm\.|\bandroid\.appwidget\."""
    )
private val ACTIVITIES =
    Regex(
        """\b(start|launch)(Next)?(Matching)?Activit(y|ies)|\bstartIntentSender|\bPendingIntent\b|""" +
            """\brememberLauncherForActivityResult\b|\bregisterForActivityResult\b|""" +
            """UriHandler\b|\bLinkAnnotation\.Url\b|\bCustomTabsIntent\b"""
    )

/** Imports count too, because one can give the function another name. `clipToBounds` gives nothing a shape. */
private val DRAWING =
    Regex(
        """\b(border|background|clip|(drop|inner)?[sS]hadow|draw(Behind|WithContent|WithCache))\s*[({]|""" +
            """\bandroidx\.compose\.foundation\.(border|background)\b|""" +
            """\bandroidx\.compose\.ui\.draw\.(clip|(drop|inner)?[sS]hadow|draw\w+)\b|""" +
            """\b(Canvas|DrawScope|DrawModifier(Node)?|BorderStroke|ColorPainter)\b|\b(\w+S|[sS])hapes?\b"""
    )

/** The ones of Material that draw a line, a shape or a background. The ones of Breu start with its name. */
private val MATERIAL_PARTS =
    Regex(
        """\b((Horizontal|Vertical)?Divider|(TriState)?Checkbox|RadioButton|Switch|Surface|""" +
            """(Linear|Circular)\w*ProgressIndicator|(Elevated|Outlined)?Card|(Outlined|Secure)?TextField|""" +
            """(Range)?Slider)\b|(?<![.\w])(Elevated|FilledTonal|Outlined|Text)?Button\s*[({]|""" +
            """\bandroidx\.compose\.material3\.\w*Button\b"""
    )

/** Transparent is no color, and a color that comes from content, such as an icon, is a value and not a number. */
private val OWN_LOOKS =
    Regex(
        """\bColor\s*\(\s*(0[xX]|red\b|\d)|""" +
            """\bColor\.(Black|White|\w*Gray|Red|Green|Blue|Yellow|Cyan|Magenta|hsl|hsv)\b|""" +
            """\b(\w+Corner|Circle|Rectangle)Shape\b|\bFontFamily\b|""" +
            """\b(fontSize|lineHeight|letterSpacing)\s*=\s*[\d.]+f?\.(sp|em)\b|""" +
            """\b(\w*[pP]adding|spacedBy)\s*\([^()]*(?<![\w.])(?!0+\.dp)\d[\d.]*\.dp\b"""
    )
private val SCREENS = Regex(""":\s*Module(Setup|Screen)\b""")
private const val FRAME_ITSELF = "fun ScreenFrame("

/** Backgrounds of a whole screen, the space of the bars of Android, the margins of a page and the style of a title. */
private val FRAME =
    Regex(
        """\b(BreuScreen|BreuPageBackground|Surface|Scaffold)\s*[({]|\bpageContent\b|\bWindowInsets\b|""" +
            """\b(safe(Drawing|Content|Gestures)|systemBars|statusBars|navigationBars|windowInsets)Padding\b|""" +
            """\bBreuTheme\.margins\b|\.(pageTitle|moduleTitle)\b"""
    )
private val NETWORK =
    Regex(
        """\bjava\.net\.(?!(URI|URISyntaxException|URLEncoder|URLDecoder)\b)|\btoURL\b|""" +
            """\b(javax\.net|okhttp3|retrofit2|io\.ktor|android\.net\.http|android\.webkit|coil3\.network)\.|""" +
            """\bDownloadManager\b|(Socket|Datagram)Channel\b|\bConnectivityManager\b|\bandroid\.net\.Network\b"""
    )
private val BACKGROUND = Regex("""\bandroidx\.work\.|\bAlarmManager""")
private val AWAKE = Regex("""WakeLock|(?i:keep_?screen_?on)""")

/** Every class with a name that ends in Service, because each kind of Android has one, such as `TileService`. */
private val JOBS_AND_SERVICES =
    Regex(
        """\b([A-Z]\w*)?Service\b|""" +
            """\bandroid\.app\.job\b|\bJobScheduler\b|""" +
            """\b(start|startForeground|bind)Service\b|\bstartForeground\b|\bForegroundInfo\b"""
    )

private const val NOTIFICATIONS_PACKAGE = "$ROOT.data.notifications"
private val NOTIFICATIONS = Regex("""\bdev\.migpbor\.breu\.data\.notifications\b""")
private val SAVES_OR_LOGS =
    Regex("""\b(JsonFile|SavedChoices|keepCorruptCopy|Serializable|Log|println?|printStackTrace)\b""")

/** Its import, its first line and its name. Everything else that it does, and every other service, is still found. */
private val NOTIFICATIONS_SERVICE =
    Regex(
        """\bimport android\.service\.notification\.NotificationListenerService(?=\s*\n)|""" +
            """\bclass NotificationsService : NotificationListenerService\(\)|\bNotificationsService\b"""
    )

private fun String.withoutTheNotificationsService(): String = replace(NOTIFICATIONS_SERVICE, " ")

/** A single `delay` is not a timer. A regular expression cannot tell when one repeats, so that is left to the review. */
private val TIMERS =
    Regex(
        """\bjava\.util\.Timer|\bTimerTask\b|(?<![.\w])Timer\s*\(|\bCountDownTimer\b|""" +
            """\bkotlin\.concurrent\.(timer|fixedRateTimer|schedule)|\bkotlinx\.coroutines\.channels\.ticker\b|""" +
            """\bScheduled(Executor|ThreadPool)|ScheduledThreadPool\b|ScheduledExecutor\b|""" +
            """\b(postDelayed|postAtTime|sendMessageDelayed|sendEmptyMessageDelayed)\b"""
    )

/** Calls and references (`File::delete`) that write, rename or delete, and what opens a file for writing. */
private val CHANGES_FILES = run {
    val functions = listOf(
        "write(Text|Bytes|Lines?)|append(Text|Bytes|Lines)|copy(To|Recursively|ToRecursively)",
        "(print|buffered)?[wW]riter|outputStream|openOutputStream|openFileOutput|openOrCreateDatabase|execSQL",
        "(rename|move)(To|Document)|(copy|remove)Document|mkdirs?",
        "delete(OnExit|IfExists|Existing|Recursively|Document|Database|File)?",
        "create(New|Temp)?(File|Dir|Directory|Directories|Document)|createParentDirectories",
        "set(LastModified|LastModifiedTime|ReadOnly|Readable|Writable|Executable|Length)"
    ).joinToString("|")
    Regex(
        """\b($functions)\s*\(|::\s*($functions)\b|""" +
            """\bFiles\.(write|move|copy|create|delete|set|new(Buffered)?(Writer|OutputStream))|""" +
            """\b(?!ByteArrayOutputStream\b)\w*OutputStream\b|\b(?!StringWriter\b)\w+Writer\b|""" +
            """\bRandomAccessFile\b|\bStandardOpenOption\b|\bandroid\.system\.Os\b|\bandroidx\.datastore\b|""" +
            """\bContentValues\b|\bContentProviderOperation\b|\bFLAG_GRANT_WRITE_URI_PERMISSION\b|""" +
            """\bMODE_(READ_WRITE|WRITE_ONLY|APPEND|CREATE|TRUNCATE)\b|\bOPEN_READWRITE\b|""" +
            // The modes of openFileDescriptor and openAssetFileDescriptor.
            """"(w[at]?|rw[dst]?)""""
    )
}
private val THROWING =
    Regex(
        """\bthrow\b|@Throws\b|!!|\bgetOrThrow\s*\(|""" +
            """(?<!\.)\b(error|require|requireNotNull|check|checkNotNull|TODO)\s*\("""
    )

private val KoFileDeclaration.packageName: String
    get() = packagee?.name.orEmpty()

private fun moduleOf(packageName: String): String? = MODULE.find(packageName)?.groupValues?.get(1)

private fun String.isIn(vararg packages: String): Boolean =
    packages.any { this == "$ROOT.$it" || startsWith("$ROOT.$it.") }

/** Matches strings too, so that the start of a comment inside one, as in "image/\*", is left alone. */
private val STRING_OR_COMMENT =
    Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|/\\*[\\s\\S]*?\\*/|//[^\\n]*")

private fun String.withoutComments(): String =
    STRING_OR_COMMENT.replace(this) { if (it.value.startsWith("/")) " " else Regex.escapeReplacement(it.value) }
