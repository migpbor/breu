package dev.migpbor.breu.architecture

import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration

private const val ROOT = "dev.migpbor.breu"

/** The Architecture row of docs/VERIFICATION.md. Each rule tells whether a file breaks it. */
enum class ArchitectureRule(private val isBrokenBy: (packageName: String, code: String) -> Boolean) {
    ModulesStandAlone({ packageName, code ->
        moduleOf(packageName)?.let { own ->
            PLATFORM.containsMatchIn(code) || MODULE.findAll(code).any { it.groupValues[1] != own }
        } ?: false
    }),

    OnlyNewsUsesTheNetwork({ packageName, code ->
        !packageName.isIn("modules.news", "data.rss") && NETWORK.containsMatchIn(code)
    }),

    OnlyNewsAndTasksWorkInTheBackground({ packageName, code ->
        !packageName.isIn("modules.news", "modules.tasks", "data.rss", "data.tasks") &&
            BACKGROUND.containsMatchIn(code)
    }),

    DataSourcesDoNotThrow({ packageName, code ->
        packageName.isIn("data") && THROWING.containsMatchIn(code)
    });

    /** The names of the files in [scope] that break this rule. */
    fun violations(scope: KoScope): List<String> = scope.files
        .filter { isBrokenBy(it.packageName, it.text.withoutComments()) }
        .map { it.name }
        .sorted()
}

private val PLATFORM = Regex("""\bdev\.migpbor\.breu\.platform\b""")
private val MODULE = Regex("""\bdev\.migpbor\.breu\.modules\.(\w+)""")
private val NETWORK =
    Regex(
        """\bjava\.net\.(?!(URI|URISyntaxException|URLEncoder|URLDecoder)\b)|""" +
            """\b(javax\.net|okhttp3|retrofit2|io\.ktor|android\.net\.http|android\.webkit|coil3\.network)\."""
    )
private val BACKGROUND = Regex("""\bandroidx\.work\.|\bAlarmManager|WakeLock""")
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
