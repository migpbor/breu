package dev.migpbor.breu

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where the user is in the launcher. */
class HomeState {
    /** Null means the first page. */
    var pageId by mutableStateOf<String?>(null)
    var settingsOpen by mutableStateOf(false)

    /** What the Home button does: back to the first page. */
    fun goHome() {
        pageId = null
        settingsOpen = false
    }

    fun save(state: Bundle) {
        state.putString(PAGE_ID, pageId)
        state.putBoolean(SETTINGS_OPEN, settingsOpen)
    }

    fun restore(state: Bundle) {
        pageId = state.getString(PAGE_ID)
        settingsOpen = state.getBoolean(SETTINGS_OPEN)
    }

    private companion object {
        const val PAGE_ID = "page_id"
        const val SETTINGS_OPEN = "settings_open"
    }
}
