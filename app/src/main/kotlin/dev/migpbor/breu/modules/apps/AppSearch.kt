package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** What links the search module to the app lists on the same page. */
class AppSearch {
    val input = TextFieldState()

    val query: String
        get() = input.text.toString()

    /** How many app lists are on screen. Without one, the search shows its own results. */
    var visibleLists by mutableIntStateOf(0)
}
