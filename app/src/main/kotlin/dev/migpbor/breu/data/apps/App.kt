package dev.migpbor.breu.data.apps

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** An entry of the app list. An app with several launcher icons has one entry for each. */
data class App(
    val packageName: String,
    val activityName: String,
    val label: String,
    /** Android changes it on every update, so an updated app is a new value and its icon is read again. */
    val apkPath: String = ""
)

/**
 * Sorts by label as the phone's language does, so "Água" comes before "Banco". Apps with the same label always keep the
 * same order.
 */
fun List<App>.sortedByLabel(): List<App> = sortedWith(
    compareBy<App, String>(Collator.getInstance()) { it.label }
        .thenBy { it.packageName }
        .thenBy { it.activityName }
)

/** The apps with [query] anywhere in the label, in the same order. Case and accents make no difference. */
fun List<App>.matching(query: String): List<App> {
    val wanted = query.trim().simplified()
    return if (wanted.isEmpty()) this else filter { wanted in it.label.simplified() }
}

private val Accents = Regex("\\p{M}+")

/** Lower case comes first, because it can add accents of its own, as "İ" does. */
private fun String.simplified(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Accents, "")
