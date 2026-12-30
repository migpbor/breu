package dev.migpbor.breu

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.nav.OpenModuleScreen
import dev.migpbor.breu.core.nav.SettingsPage

/** Where the user is in the launcher. */
class HomeState {
    /** Null means the start page of the layout. */
    var pageId by mutableStateOf<String?>(null)

    /**
     * The open screens of the settings of Breu, each opened from the one before. The last one is on screen, over the
     * page or over edit mode. Empty while the settings are closed.
     */
    var settings by mutableStateOf<List<SettingsPage>>(emptyList())
        private set

    val settingsOpen
        get() = settings.isNotEmpty()

    /** The page whose own screen is open in the Pages of the settings, or null for the list. */
    var openPageId by mutableStateOf<String?>(null)

    /** The page that [SettingsPage.EditPage] edits. */
    var pageInEditor by mutableStateOf<String?>(null)
        private set

    /** Whether the user is changing the modules of a page, from the page itself or from the settings. */
    val editorOpen
        get() = if (settingsOpen) settings.last() == SettingsPage.EditPage else editing

    var searchOpen by mutableStateOf(false)
        private set

    /** Whether the app list of the alphabet index is over the page. */
    var indexOpen by mutableStateOf(false)
        private set

    /** Whether the page is in edit mode, which can have the settings of Breu over it. */
    var editing by mutableStateOf(false)
        private set

    /** The screen that a module opened over the page, or null. */
    var moduleScreen by mutableStateOf<OpenModuleScreen?>(null)
        private set

    /**
     * Over the page or over edit mode, which is there again when the user leaves them. Also ends the search.
     *
     * @param page where they start. Leaving it leads back, and not to the other settings.
     */
    fun openSettings(page: SettingsPage = SettingsPage.Home) {
        if (!editing) close()
        searchOpen = false
        openPageId = null
        settings = listOf(page)
    }

    /** From another screen of the settings. */
    fun openInSettings(page: SettingsPage) {
        settings = settings + page
    }

    /**
     * Opens the editor of a page over Pages, also from the editor of another page. Back then leads to the screen of the
     * page when that one is open, or else to the list, as for a new page.
     */
    fun editFromPages(pageId: String) {
        if (openPageId != pageId) openPageId = null
        pageInEditor = pageId
        settings =
            settings - setOf(SettingsPage.Pages, SettingsPage.EditPage) + SettingsPage.Pages + SettingsPage.EditPage
    }

    /** Back to the screen from which this one was opened. */
    fun leaveSettingsPage() {
        settings = settings.dropLast(1)
    }

    /** Over the page, or over the settings, which have a button for it. */
    fun openSearch() {
        if (!settingsOpen) close()
        searchOpen = true
    }

    /** Back to where it was opened from. */
    fun leaveSearch() {
        searchOpen = false
    }

    /** Over the page. */
    fun openIndex() {
        close()
        indexOpen = true
    }

    /** Over the page, which is there again when the user leaves it. */
    fun openModuleScreen(instance: ModuleInstance, about: String) {
        close()
        moduleScreen = OpenModuleScreen(instance.id, about)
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
        settings = emptyList()
        openPageId = null
        pageInEditor = null
        moduleScreen = null
    }

    /** What Back does on a page. On the start page it changes nothing. */
    fun openStartPage() {
        pageId = null
    }

    /** Forgets a page or a module that was deleted, because a new one can get the same id. */
    fun keepPageIn(layout: Layout) {
        val ids = layout.pages.map { it.id }
        if (pageId !in ids) openStartPage()
        if (openPageId !in ids) openPageId = null
        if (pageInEditor !in ids) {
            pageInEditor = null
            settings = settings - SettingsPage.EditPage
        }
        if (layout.instances.none { it.id == moduleScreen?.instanceId }) moduleScreen = null
    }

    /** What the Home button does: back to the start page. */
    fun goHome() {
        openStartPage()
        close()
    }

    fun save(state: Bundle) {
        state.putString(PAGE_ID, pageId)
        state.putStringArrayList(SETTINGS_KEY, ArrayList(settings.map { it.name }))
        state.putString(OPEN_PAGE_ID, openPageId)
        state.putString(EDITED_PAGE_ID, pageInEditor)
        state.putBoolean(EDITING_KEY, editing)
        state.putBoolean(SEARCH_OPEN_KEY, searchOpen)
        state.putBoolean(INDEX_OPEN_KEY, indexOpen)
        state.putString(SCREEN_MODULE_ID, moduleScreen?.instanceId)
        state.putString(SCREEN_ABOUT_KEY, moduleScreen?.about)
    }

    fun restore(state: Bundle) {
        pageId = state.getString(PAGE_ID)
        settings = state.getStringArrayList(SETTINGS_KEY).orEmpty()
            .mapNotNull { name -> SettingsPage.entries.find { it.name == name } }
        openPageId = state.getString(OPEN_PAGE_ID)
        pageInEditor = state.getString(EDITED_PAGE_ID)
        editing = state.getBoolean(EDITING_KEY)
        searchOpen = state.getBoolean(SEARCH_OPEN_KEY)
        indexOpen = state.getBoolean(INDEX_OPEN_KEY)
        moduleScreen = state.getString(SCREEN_MODULE_ID)
            ?.let { OpenModuleScreen(it, about = state.getString(SCREEN_ABOUT_KEY).orEmpty()) }
    }

    private companion object {
        const val PAGE_ID = "page_id"
        const val SETTINGS_KEY = "settings"
        const val OPEN_PAGE_ID = "open_page_id"
        const val EDITED_PAGE_ID = "edited_page_id"
        const val EDITING_KEY = "editing"
        const val SEARCH_OPEN_KEY = "search_open"
        const val INDEX_OPEN_KEY = "index_open"
        const val SCREEN_MODULE_ID = "screen_module_id"
        const val SCREEN_ABOUT_KEY = "screen_about"
    }
}
