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

    /** What Back does on a page. On the first one it changes nothing. */
    fun openFirstPage() {
        pageId = null
    }

    /** What the Home button does: back to the first page. */
    fun goHome() {
        openFirstPage()
        close()
    }

    fun save(state: Bundle) {
        state.putString(PAGE_ID, pageId)
        state.putBoolean(SETTINGS_OPEN_KEY, settingsOpen)
        state.putBoolean(EDITING_KEY, editing)
    }

    fun restore(state: Bundle) {
        pageId = state.getString(PAGE_ID)
        settingsOpen = state.getBoolean(SETTINGS_OPEN_KEY)
        editing = state.getBoolean(EDITING_KEY)
    }

    private companion object {
        const val PAGE_ID = "page_id"
        const val SETTINGS_OPEN_KEY = "settings_open"
        const val EDITING_KEY = "editing"
    }
}
