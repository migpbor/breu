package dev.migpbor.breu.core.module

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The ids of the modules that reach every app. A layout must always hold at least one of them. */
object AppAccess {
    const val APP_LIST = "app_list"
    const val APP_SEARCH = "app_search"

    val moduleIds = setOf(APP_LIST, APP_SEARCH)
}

@Serializable
enum class NavigationStyle { Pages, Tabs }

@Serializable
enum class ThemeStyle { Dark, Light }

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
    val pages: List<Page> = emptyList()
) {
    val hasAppAccess: Boolean
        get() = instances.any { it.moduleId in AppAccess.moduleIds }

    /** The modules of every page. */
    internal val instances: List<ModuleInstance>
        get() = pages.flatMap { it.modules }

    /** The first page when [id] is null or no longer exists. */
    fun indexOfPage(id: String?): Int = pages.indexOfFirst { it.id == id }.coerceAtLeast(0)

    /** This layout, plus a last page with the app list when nothing else reaches the apps. */
    fun repaired(): Layout {
        if (hasAppAccess) return this
        val module = ModuleInstance(
            id = freeId(AppAccess.APP_LIST, taken = instances.map { it.id }),
            moduleId = AppAccess.APP_LIST
        )
        return copy(
            pages =
                pages + Page(id = freeId(AppAccess.APP_LIST, taken = pages.map { it.id }), modules = listOf(module))
        )
    }

    fun toJson(): String = LayoutJson.encodeToString(this)

    companion object {
        /**
         * Raise it, and add a fixture of the new version to the tests, whenever a saved field is added. Add a migration
         * with a test too when an older layout can no longer be read as it is.
         */
        const val CURRENT_VERSION = 3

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
     * [fitted] gives a size to the others.
     */
    val size: ModuleSize? = null
)

/** Always the same for the same layout, so repairing it again on the next read changes nothing. */
internal fun freeId(prefix: String, taken: List<String>): String =
    generateSequence(1) { it + 1 }.map { "${prefix}_$it" }.first { it !in taken }

private val LayoutJson =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
