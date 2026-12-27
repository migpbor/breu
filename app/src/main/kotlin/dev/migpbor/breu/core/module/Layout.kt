package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The ids of the modules that the rest of the app needs to know. */
object ModuleIds {
    const val APP_LIST = "app_list"
    const val FAVORITES = "favorites"
}

/**
 * The ids of modules that no longer exist. An id must never be used again. The search was one until it became a screen
 * that opens from any page.
 */
private val RemovedModuleIds = setOf("app_search")

@Serializable
enum class NavigationStyle { Pages, Tabs }

@Serializable
enum class ThemeStyle { Dark, Light }

/** The edge of the screen with the letters that open the list of every app. The same one in every language. */
@Serializable
enum class IndexEdge { Right, Left, Off }

/**
 * Everything the user placed on screen. Modules and settings this version does not know stay in it. Fields it does not
 * know are dropped, so [LayoutStore] copies a layout from a newer version before it saves over it.
 */
@Serializable
data class Layout(
    /** The version that saved it, which can be older or newer than [CURRENT_VERSION]. */
    val version: Int = CURRENT_VERSION,
    val navigation: NavigationStyle = NavigationStyle.Pages,
    /** Not saved before version 2, when every layout was dark. */
    val theme: ThemeStyle = ThemeStyle.Dark,
    /** Not saved before version 4. An older layout gets the index too. */
    val index: IndexEdge = IndexEdge.Right,
    val pages: List<Page> = emptyList(),
    /**
     * What the user had before going back to the default layout, to undo it, or null. It has no [previous] of its own.
     * Not saved before version 6.
     */
    val previous: Layout? = null
) {
    /** The modules of every page. */
    internal val instances: List<ModuleInstance>
        get() = pages.flatMap { it.modules }

    /** Also the ones that [previous] keeps, which can come back and so must not be cleaned up. */
    internal val keptInstances: List<ModuleInstance>
        get() = instances + previous?.instances.orEmpty()

    /** The first page when [id] is null or no longer exists. */
    fun indexOfPage(id: String?): Int = pages.indexOfFirst { it.id == id }.coerceAtLeast(0)

    /**
     * This layout without the modules that no longer exist, whatever version saved it, and with every stack whole. Their
     * pages stay, even empty. A layout without pages gets one with the app list, because everything opens from a page.
     */
    fun repaired(): Layout {
        val kept = pages.map { page ->
            page.copy(modules = page.modules.filter { it.moduleId !in RemovedModuleIds }).withWholeStacks()
        }
        return copy(pages = kept.ifEmpty { listOf(Page("page_1", modules = listOf(FirstAppList))) })
    }

    fun toJson(): String = LayoutJson.encodeToString(this)

    companion object {
        /**
         * Raise it, and add a fixture of the new version to the tests, whenever a saved field is added. Add a migration
         * with a test too when an older layout can no longer be read as it is.
         */
        const val CURRENT_VERSION = 6

        /** Throws [IllegalArgumentException] when [json] is not a layout. */
        fun fromJson(json: String): Layout = LayoutJson.decodeFromString(json)
    }
}

/** A swipeable page or a tab. */
@Serializable
data class Page(
    val id: String,
    /** The label the user gave it, if any. */
    val name: String? = null,
    val modules: List<ModuleInstance> = emptyList()
)

/** A module placed on a page, with its own settings. */
@Serializable
data class ModuleInstance(
    val id: String,
    val moduleId: String,
    val settings: ModuleSettings = ModuleSettings(),
    /**
     * Null in a module that fills its page, in one that this version does not know, and in every one before version 3.
     * [fitted] gives a size to the others. The modules of a stack all have the size of its place.
     */
    val size: ModuleSize? = null,
    /** The same in the modules of one page that share a place, one visible at a time. Not saved before version 5. */
    val stack: String? = null,
    /** Whether it is the visible module of its stack. When none is, the first one is visible. */
    val shown: Boolean = false
)

private val FirstAppList = ModuleInstance(id = "${ModuleIds.APP_LIST}_1", moduleId = ModuleIds.APP_LIST)

/** Always the same for the same layout, so repairing it again on the next read changes nothing. */
internal fun freeId(prefix: String, taken: List<String>): String =
    generateSequence(1) { it + 1 }.map { "${prefix}_$it" }.first { it !in taken }

private val LayoutJson =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
