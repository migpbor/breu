package dev.migpbor.breu.data.apps

import kotlinx.serialization.Serializable

/** What identifies an app across updates and renames. */
@Serializable
internal data class Pin(val packageName: String, val activityName: String)

internal val App.pin
    get() = Pin(packageName, activityName)

/** Finds which entry of the app list a pin stands for. */
internal class InstalledEntries(apps: List<App>) {
    private val byPin = apps.associateBy { it.pin }
    private val byPackage = apps.groupBy { it.packageName }

    /**
     * The exact entry. When it is gone, as after the user picks an alternative icon, the only entry of the same app, or
     * null if it has several.
     */
    fun entryOf(pin: Pin): App? = byPin[pin] ?: byPackage[pin.packageName]?.singleOrNull()
}

/** Each entry once. One that is pinned itself keeps its own place, whatever older pins also stand for it. */
internal fun List<Pin>.shownIn(installed: InstalledEntries): List<App> = shownPins(installed).values.toList()

/** The pins that [shownIn] shows, in order, each with its entry. */
internal fun List<Pin>.shownPins(installed: InstalledEntries): Map<Pin, App> {
    val pinned = toSet()
    return mapNotNull { pin ->
        installed.entryOf(pin)?.takeIf { it.pin == pin || it.pin !in pinned }?.let { pin to it }
    }.distinctBy { (_, app) -> app }.toMap()
}
