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

/**
 * The apps with [query] in the label: first the labels that start with it, then the ones with a word that does, then the
 * rest. Each group keeps the order of this list. Case and accents make no difference.
 */
fun List<App>.matching(query: String): List<App> {
    val wanted = query.trim().simplified()
    if (wanted.isEmpty()) return this
    return mapNotNull { app -> app.label.simplified().placeOf(wanted)?.let { app to it } }
        .sortedBy { (_, place) -> place }
        .map { (app, _) -> app }
}

private enum class MatchPlace { Start, StartOfWord, InsideWord }

private fun String.placeOf(wanted: String): MatchPlace? {
    val places = generateSequence(indexOf(wanted)) { indexOf(wanted, startIndex = it + 1) }.takeWhile { it >= 0 }
    return places.minOfOrNull {
        when {
            it == 0 -> MatchPlace.Start
            !this[it - 1].isLetterOrDigit() -> MatchPlace.StartOfWord
            else -> MatchPlace.InsideWord
        }
    }
}

private val Accents = Regex("\\p{M}+")

/** Lower case comes first, because it can add accents of its own, as "İ" does. */
private fun String.simplified(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Accents, "")
