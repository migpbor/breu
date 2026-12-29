package dev.migpbor.breu

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.core.module.Layout

/** Where the user is in the launcher. */
class HomeState {
    /** Null means the start page of the layout. */
    var pageId by mutableStateOf<String?>(null)
    var settingsOpen by mutableStateOf(false)
        private set

    /** Whether the settings of the shortcut button are open, over the page or over the settings of Breu. */
    var buttonSettingsOpen by mutableStateOf(false)
        private set

    /** Whether the choice of a theme is open, over the settings of Breu. */
    var themesOpen by mutableStateOf(false)
        private set

    var searchOpen by mutableStateOf(false)
        private set

    /** Whether the app list of the alphabet index is over the page. */
    var indexOpen by mutableStateOf(false)
        private set

    /** Whether the page is in edit mode. */
    var editing by mutableStateOf(false)
        private set

    /** Over the page. Also ends edit mode and the search, so that leaving the settings goes back to the page. */
    fun openSettings() {
        close()
        settingsOpen = true
    }

    /** Leaving them goes back to where they were opened from. */
    fun openButtonSettings() {
        if (!settingsOpen) close()
        buttonSettingsOpen = true
    }

    fun closeButtonSettings() {
        buttonSettingsOpen = false
    }

    /** Leaving it goes back to the settings. */
    fun openThemes() {
        themesOpen = true
    }

    fun closeThemes() {
        themesOpen = false
    }

    /** Over the page. Also ends the settings, which have a button for it. */
    fun openSearch() {
        close()
        searchOpen = true
    }

    /** Over the page. */
    fun openIndex() {
        close()
        indexOpen = true
    }

    /** The module whose settings edit mode starts on, or null when it starts on the page. */
    var editedModuleId by mutableStateOf<String?>(null)
        private set

    /**
     * Also ends the search and the alphabet index, so that leaving edit mode goes back to the page. Keeps the page by its
     * id, so that it stays open when the user puts another one first.
     */
    fun edit(pageId: String?, moduleId: String? = null) {
        close()
        this.pageId = pageId
        editedModuleId = moduleId
        editing = true
    }

    /** Back to the page. */
    fun close() {
        searchOpen = false
        indexOpen = false
        editing = false
        settingsOpen = false
        buttonSettingsOpen = false
        themesOpen = false
    }

    /** What Back does on a page. On the start page it changes nothing. */
    fun openStartPage() {
        pageId = null
    }

    /** Forgets a page that was deleted, because a new one can get the same id. */
    fun keepPageIn(layout: Layout) {
        if (layout.pages.none { it.id == pageId }) openStartPage()
    }

    /** What the Home button does: back to the start page. */
    fun goHome() {
        openStartPage()
        close()
    }

    fun save(state: Bundle) {
        state.putString(PAGE_ID, pageId)
        state.putBoolean(SETTINGS_OPEN_KEY, settingsOpen)
        state.putBoolean(BUTTON_SETTINGS_OPEN_KEY, buttonSettingsOpen)
        state.putBoolean(THEMES_OPEN_KEY, themesOpen)
        state.putBoolean(EDITING_KEY, editing)
        state.putBoolean(SEARCH_OPEN_KEY, searchOpen)
        state.putBoolean(INDEX_OPEN_KEY, indexOpen)
    }

    fun restore(state: Bundle) {
        pageId = state.getString(PAGE_ID)
        settingsOpen = state.getBoolean(SETTINGS_OPEN_KEY)
        buttonSettingsOpen = state.getBoolean(BUTTON_SETTINGS_OPEN_KEY)
        themesOpen = state.getBoolean(THEMES_OPEN_KEY)
        editing = state.getBoolean(EDITING_KEY)
        searchOpen = state.getBoolean(SEARCH_OPEN_KEY)
        indexOpen = state.getBoolean(INDEX_OPEN_KEY)
    }

    private companion object {
        const val PAGE_ID = "page_id"
        const val SETTINGS_OPEN_KEY = "settings_open"
        const val BUTTON_SETTINGS_OPEN_KEY = "button_settings_open"
        const val THEMES_OPEN_KEY = "themes_open"
        const val EDITING_KEY = "editing"
        const val SEARCH_OPEN_KEY = "search_open"
        const val INDEX_OPEN_KEY = "index_open"
    }
}
