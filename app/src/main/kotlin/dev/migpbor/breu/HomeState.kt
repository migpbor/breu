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
        private set

    /** Whether the page is in edit mode. */
    var editing by mutableStateOf(false)
        private set

    /** Also ends edit mode, so that leaving the settings goes back to the page. */
    fun openSettings() {
        editing = false
        settingsOpen = true
    }

    fun edit() {
        editing = true
    }

    /** Back to the page. */
    fun close() {
        editing = false
        settingsOpen = false
    }

    /** What the Home button does: back to the first page. */
    fun goHome() {
        pageId = null
        close()
    }

    fun save(state: Bundle) {
        state.putString(PAGE_ID, pageId)
        state.putBoolean(SETTINGS_OPEN, settingsOpen)
        state.putBoolean(EDITING, editing)
    }

    fun restore(state: Bundle) {
        pageId = state.getString(PAGE_ID)
        settingsOpen = state.getBoolean(SETTINGS_OPEN)
        editing = state.getBoolean(EDITING)
    }

    private companion object {
        const val PAGE_ID = "page_id"
        const val SETTINGS_OPEN = "settings_open"
        const val EDITING = "editing"
    }
}
