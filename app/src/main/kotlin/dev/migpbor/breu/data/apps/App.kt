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
    val apkPath: String = "",
    /** A short text that tells it apart from the installed apps with the same [label], or null when there are none. */
    val detail: String? = null
)

/** Something that an app lets the launcher open at once, such as a new message. */
data class AppShortcut(val id: String, val label: String)

/** What Android offers for one app. */
data class AppOffers(val shortcuts: List<AppShortcut> = emptyList(), val canUninstall: Boolean = false)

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
 * The apps with [query] in the label: first the labels that are the same, then the ones that start with it, then the ones
 * with a word that does, then the rest. In each group the [mostUsed] come first, in their order, and then the others in
 * the order of this list. Case and accents make no difference.
 */
fun List<App>.matching(query: String, mostUsed: List<App> = emptyList()): List<App> {
    val wanted = query.trim().simplified()
    if (wanted.isEmpty()) return this
    val ranks = mostUsed.withIndex().associate { (rank, app) -> app.pin to rank }
    return mapNotNull { app -> app.label.trim().simplified().placeOf(wanted)?.let { app to it } }
        .sortedWith(compareBy({ (_, place) -> place }, { (app, _) -> ranks[app.pin] ?: Int.MAX_VALUE }))
        .map { (app, _) -> app }
}

/** Whether one of [names] starts with [query], which is not blank. Case and accents make no difference. */
fun startsOneOf(query: String, names: List<String>): Boolean {
    val wanted = query.trim().simplified()
    return wanted.isNotEmpty() && names.any { it.simplified().startsWith(wanted) }
}

/** The apps whose label starts with [initial], a capital letter without accents, or [OTHER_INITIALS]. */
data class AppGroup(val initial: String, val apps: List<App>)

/** The initial of the labels that start with a number or a symbol. */
const val OTHER_INITIALS = "#"

/**
 * The apps by the first letter of the label, in the order of the phone's language, with [OTHER_INITIALS] first. Each
 * group keeps the order of this list.
 */
fun List<App>.byInitial(): List<AppGroup> = groupBy { it.label.initial() }
    .map { (initial, apps) -> AppGroup(initial, apps) }
    .sortedWith(
        compareBy<AppGroup> { it.initial != OTHER_INITIALS }.thenBy(Collator.getInstance()) { it.initial }
    )

/** Reads a whole code point, because some alphabets need two characters for a letter. */
private fun String.initial(): String {
    val first = trim().simplified().ifEmpty { return OTHER_INITIALS }.codePointAt(0)
    return if (Character.isLetter(first)) String(Character.toChars(Character.toUpperCase(first))) else OTHER_INITIALS
}

private enum class MatchPlace { Whole, Start, StartOfWord, InsideWord }

private fun String.placeOf(wanted: String): MatchPlace? {
    val places = generateSequence(indexOf(wanted)) { indexOf(wanted, startIndex = it + 1) }.takeWhile { it >= 0 }
    return places.minOfOrNull {
        when {
            this == wanted -> MatchPlace.Whole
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
