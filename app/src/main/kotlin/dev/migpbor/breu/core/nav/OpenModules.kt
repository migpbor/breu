package dev.migpbor.breu.core.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue

/**
 * What the user opened on each screen, for a theme that does not show every module open. It is only in memory, so a
 * restart of the launcher forgets it, and it never reaches the layout.
 */
class OpenModules {
    /** The id of the opened place, by the id of its screen. A stack has one place, whichever module is visible. */
    private val places = mutableStateMapOf<String, String>()

    /** Null while the screen is as it starts. */
    internal fun on(screenId: String): String? = places[screenId]

    internal fun open(screenId: String, placeId: String) {
        places[screenId] = placeId
    }

    /** How many times [reset] ran, for what the modules themselves keep until then. */
    internal var resets by mutableIntStateOf(0)
        private set

    /** Every screen goes back to how it starts, as on Home. */
    fun reset() {
        places.clear()
        resets++
    }
}
