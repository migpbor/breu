package dev.migpbor.breu.data.apps

import java.text.Collator

/** An entry of the app list. An app with several launcher icons has one entry for each. */
data class App(val packageName: String, val activityName: String, val label: String)

/**
 * Sorts by label as the phone's language does, so "Água" comes before "Banco". Apps with the same label always keep the
 * same order.
 */
fun List<App>.sortedByLabel(): List<App> = sortedWith(
    compareBy<App, String>(Collator.getInstance()) { it.label }
        .thenBy { it.packageName }
        .thenBy { it.activityName }
)
