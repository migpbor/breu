package dev.migpbor.breu.core.module

import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.SpaceChoice
import dev.migpbor.breu.ui.theme.Spaces
import dev.migpbor.breu.ui.theme.TextSize
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

/** The ids of the modules that the rest of the app needs to know. */
object ModuleIds {
    const val APP_LIST = "app_list"
    const val FAVORITES = "favorites"
    const val CURRENT_BOOK = "current_book"
    const val CLOCK = "clock"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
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
    /** The dark or the paper version of the theme. Not saved before version 2, when every layout was dark. */
    @Serializable(with = ThemeStyleSerializer::class)
    val theme: ThemeStyle = ThemeStyle.Dark,
    /**
     * The id of the chosen theme. One that this version does not know stays saved. Not saved before version 11, when
     * every layout had the default theme.
     */
    @Serializable(with = ThemeIdSerializer::class)
    val themeId: String = DefaultTheme.id,
    /**
     * Whether a theme that draws covers in dots does so, or shows them as they are. The other themes ignore it. Not saved
     * before version 13, when no theme did.
     */
    @Serializable(with = CoversInDotsSerializer::class)
    val coversInDots: Boolean = true,
    /** Between two modules, in every theme. Not saved before version 14, when it always was the one of the theme. */
    @Serializable(with = SpaceChoiceSerializer::class)
    val moduleSpace: SpaceChoice = SpaceChoice.AsTheme,
    /** Between the lines inside a module, in every theme. Not saved before version 14 either. */
    @Serializable(with = SpaceChoiceSerializer::class)
    val lineSpace: SpaceChoice = SpaceChoice.AsTheme,
    /**
     * How large the text is, in every theme. Not saved before version 16, when it always was the one of the theme.
     */
    @Serializable(with = TextSizeSerializer::class)
    val textSize: TextSize = TextSize.Normal,
    /** Not saved before version 4. An older layout gets the index too. */
    val index: IndexEdge = IndexEdge.Right,
    val pages: List<Page> = emptyList(),
    /**
     * The id of the page that Home, Back and a cold start open, or null for the first one, whichever it is. Not saved
     * before version 9, when it always was the first one, so an older layout opens where it did.
     */
    val start: String? = null,
    /** The values of [BreuModule.sharedSettings]. Not saved before version 8, when all had their defaults. */
    val shared: ModuleSettings = ModuleSettings(),
    /**
     * What the user had before going back to the default layout, to undo it, or null. It has no [previous] of its own.
     * Not saved before version 6.
     */
    val previous: Layout? = null,
    /** What the user removed last, while it can still be undone, or null. Not saved before version 12. */
    val removed: Removed? = null,
    /** The last import, with what the user had before it, or null. Not saved before version 15. */
    val imported: Imported? = null
) {
    internal val spaces: Spaces
        get() = Spaces(modules = moduleSpace.factor, lines = lineSpace.factor)

    /** The modules of every page. */
    internal val instances: List<ModuleInstance>
        get() = pages.flatMap { it.modules }

    /** The first page with a module of the type [moduleId], or null when no page has one. */
    internal fun pageWith(moduleId: String): Page? = pages.find { page -> page.modules.any { it.moduleId == moduleId } }

    /** Also the ones that [previous], [removed] and [imported] keep, which can come back and so must not be cleaned up. */
    internal val keptInstances: List<ModuleInstance>
        get() = instances + previous?.instances.orEmpty() + removed?.instances.orEmpty() +
            imported?.before?.keptInstances.orEmpty()

    /** Also the one of a page in [removed]. A new page must not get any of these. */
    internal val keptPageIds: List<String>
        get() = pages.map { it.id } + listOfNotNull(removed?.page?.id)

    /** Where the page that Home opens is among [pages]. */
    val startIndex: Int
        get() = pages.indexOfFirst { it.id == start }.coerceAtLeast(0)

    /** The start page when [id] is null or no longer exists. */
    fun indexOfPage(id: String?): Int = pages.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: startIndex

    /**
     * This layout without the modules that no longer exist, whatever version saved it, and with every stack whole. Their
     * pages stay, even empty. A layout without pages gets one with the app list, because everything opens from a page.
     * A start page that is gone is forgotten, because a new page can get its id.
     */
    fun repaired(): Layout {
        val kept = pages.map { page ->
            page.copy(modules = page.modules.filter { it.moduleId !in RemovedModuleIds }).withWholeStacks()
        }
        return copy(
            pages = kept.ifEmpty { listOf(Page("page_1", modules = listOf(FirstAppList))) },
            start = start?.takeIf { id -> pages.any { it.id == id } }
        )
    }

    /**
     * This layout as the current version saves it. Before version 7 a page had 10 rows, each now [LINE_ROWS] of them, a
     * module without a size had the default of then, and the recent books always had covers. So nothing on screen
     * changes. The version of [previous] is not read, because it is saved in the format of the layout around it.
     *
     * A setting that has another key now is moved in every version, because only the module knows that it changed.
     */
    internal fun migrated(): Layout {
        val sized = if (version in 1 until 7) {
            withFinerRows().copy(previous = previous?.withFinerRows())
        } else {
            this
        }
        return sized.withSeparateBy()
    }

    private fun withSeparateBy(): Layout = copy(
        pages = pages.map { it.withSeparateBy() },
        previous = previous?.withSeparateBy(),
        removed = removed?.let { it.copy(page = it.page.withSeparateBy()) },
        imported = imported?.let { it.copy(before = it.before?.withSeparateBy()) }
    )

    private fun withFinerRows() = copy(
        version = CURRENT_VERSION,
        pages = pages.map { page -> page.copy(modules = page.modules.map { it.withFinerRows() }) }
    )

    fun toJson(): String = LayoutJson.encodeToString(this)

    companion object {
        /**
         * Raise it, and add a fixture of the new version to the tests, whenever a saved field is added. Add a migration
         * with a test too when an older layout can no longer be read as it is.
         */
        const val CURRENT_VERSION = 16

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
    val shown: Boolean = false,
    /**
     * Whether the user set the height of [size] by hand, so that a change of the settings must not change it. The
     * modules of a stack have the same value. Not saved before version 10, when nothing said it, so it is false there.
     */
    val heightChosen: Boolean = false
)

private fun ModuleInstance.withFinerRows(): ModuleInstance {
    val rows = size?.rows ?: DefaultRowsBeforeVersion7[moduleId]
    return copy(
        size = rows?.let { ModuleSize(it * LINE_ROWS, size?.width ?: ModuleWidth.Full) },
        settings = if (moduleId == "recent_books") settings.withDefault("style", JsonPrimitive("covers")) else settings
    )
}

/** The library had only an on or off choice for its tags, which are now one of the things that separate the books. */
private fun Page.withSeparateBy() = copy(
    modules = modules.map {
        if (it.moduleId == "library") {
            it.copy(
                settings = it.settings.replacing("by_tags", JsonPrimitive(true), "separate_by", JsonPrimitive("tag"))
            )
        } else {
            it
        }
    }
)

/** Of the modules that have another default now. */
private val DefaultRowsBeforeVersion7 = mapOf("current_book" to 3, "recent_books" to 5)

private val FirstAppList = ModuleInstance(id = "${ModuleIds.APP_LIST}_1", moduleId = ModuleIds.APP_LIST)

/** Always the same for the same layout, so repairing it again on the next read changes nothing. */
internal fun freeId(prefix: String, taken: List<String>): String =
    generateSequence(1) { it + 1 }.map { "${prefix}_$it" }.first { it !in taken }

/** Reads [default] in place of a value that is not text or not [valid], so that the rest of the layout can be read. */
private abstract class TextOrDefault<T : Any>(
    serializer: KSerializer<T>,
    private val default: String,
    private val valid: (String) -> Boolean
) : JsonTransformingSerializer<T>(serializer) {
    // As text, also for an enum: Json looks at the value of an enum by itself first, and then it cannot be read here.
    override val descriptor = PrimitiveSerialDescriptor("TextOrDefault.$default", PrimitiveKind.STRING)

    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonPrimitive && element.isString && valid(element.content)) element else JsonPrimitive(default)
}

private object ThemeStyleSerializer : TextOrDefault<ThemeStyle>(
    ThemeStyle.serializer(),
    default = ThemeStyle.Dark.name,
    valid = { name -> ThemeStyle.entries.any { it.name == name } }
)

private object SpaceChoiceSerializer : TextOrDefault<SpaceChoice>(
    SpaceChoice.serializer(),
    default = SpaceChoice.AsTheme.name,
    valid = { name -> SpaceChoice.entries.any { it.name == name } }
)

private object TextSizeSerializer : TextOrDefault<TextSize>(
    TextSize.serializer(),
    default = TextSize.Normal.name,
    valid = { name -> TextSize.entries.any { it.name == name } }
)

private object ThemeIdSerializer : TextOrDefault<String>(
    String.serializer(),
    default = DefaultTheme.id,
    valid = String::isNotBlank
)

/** True in place of a value that is not one of the two. */
private object CoversInDotsSerializer : JsonTransformingSerializer<Boolean>(Boolean.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        JsonPrimitive(element != JsonPrimitive(false))
}

private val LayoutJson =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
