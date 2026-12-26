package dev.migpbor.breu.modules.apps

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow

/** What links the search module to the app lists on the same page. */
class AppSearch {
    val input = TextFieldState()

    val query: String
        get() = input.text.toString()

    /** Tells the search field on screen to give up the focus. */
    val ended = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun end() {
        input.clearText()
        ended.tryEmit(Unit)
    }

    /** How many app lists are on screen. Without one, the search shows its own results. */
    var visibleLists by mutableIntStateOf(0)
}
