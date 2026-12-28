package dev.migpbor.breu.data.apps

import java.util.Locale

/**
 * This list with an [App.detail] in every app that has the same name as another one. It is who made the app, as its
 * package says, or else the end of the package or of the launcher entry, which are never the same.
 */
internal fun List<App>.tellingApartSameNames(): List<App> {
    val details = groupBy { it.label.trim().lowercase(Locale.ROOT) }.values
        .filter { it.size > 1 }
        .flatMap { it.details() }
        .toMap()
    return map { app -> details[app.pin]?.let { app.copy(detail = it) } ?: app }
}

private fun List<App>.details(): List<Pair<Pin, String>> = groupBy { it.maker() }.flatMap { (maker, apps) ->
    val byPackage = apps.groupBy { it.packageName }
    val packageEnds = byPackage.keys.toList().differentEnds()
    byPackage.entries.zip(packageEnds).flatMap { (entry, packageEnd) ->
        val entries = entry.value
        val entryEnds = entries.map { it.activityName }.differentEnds()
        entries.zip(entryEnds).map { (app, entryEnd) ->
            app.pin to when {
                apps.size == 1 -> maker
                entries.size == 1 -> packageEnd
                byPackage.size == 1 -> entryEnd
                else -> "$packageEnd $entryEnd"
            }
        }
    }
}

/** "Google" for com.google.android.deskclock, and "Itau" for br.com.itau. */
private fun App.maker(): String {
    val parts = packageName.split('.')
    val maker = parts.drop(1).dropWhile { it in NotMakers }.firstOrNull() ?: parts.last()
    return (OtherNames[maker] ?: maker).replaceFirstChar { it.titlecase(Locale.ROOT) }
}

/** Each name without the parts that all of them start with. The last part always stays. */
private fun List<String>.differentEnds(): List<String> {
    val parts = map { it.split('.') }
    val shared = (0 until parts.minOf { it.size } - 1).takeWhile { place -> parts.all { it[place] == parts[0][place] } }
    return parts.map { it.drop(shared.size).joinToString(".") }
}

/** What can come between the first part of a package and who made the app. */
private val NotMakers = setOf("com", "org", "net", "gov", "co", "edu", "github", "gitlab")

/** Makers whose packages do not have the name that people know. */
private val OtherNames = mapOf("sec" to "samsung")
