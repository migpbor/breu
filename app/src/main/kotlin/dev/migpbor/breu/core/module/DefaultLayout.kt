package dev.migpbor.breu.core.module

import kotlinx.serialization.json.JsonPrimitive

/** The ids of the pages of the default layouts. They have no saved name, so their labels follow the phone's language. */
object DefaultPages {
    const val LIBRARY = "library"
    const val READING = "reading"
    const val EVERYDAY = "everyday"

    /** Only in [EarlierDefaultLayout], and so in many saved layouts. */
    const val APPS = "apps"
    const val DAY = "day"
}

/**
 * What a new install starts with, and what the user can go back to. Each page fills one screen. The search and the
 * alphabet index have every app, so there is no app list. The library is on the left of the page that Home opens. A
 * change here never reaches a layout that already exists.
 */
val DefaultLayout = Layout(
    start = DefaultPages.READING,
    pages = listOf(
        Page(DefaultPages.LIBRARY, modules = listOf(first("library", rows = PAGE_ROWS))),
        Page(
            DefaultPages.READING,
            modules = listOf(
                first(ModuleIds.CLOCK, rows = 6),
                first(ModuleIds.CURRENT_BOOK, rows = 12),
                first("recent_books", rows = 4, settings = RecentBooks),
                first(ModuleIds.FAVORITES, rows = 8)
            )
        ),
        Page(
            DefaultPages.EVERYDAY,
            modules = listOf(
                // In one place, with the calendar visible until the user swipes to the tasks.
                first(ModuleIds.CALENDAR, rows = 19).copy(stack = "stack_1", shown = true),
                first(ModuleIds.TASKS, rows = 19).copy(stack = "stack_1"),
                first(ModuleIds.FAVORITES, "2", rows = 8),
                first("gesture_tips", rows = 3)
            )
        )
    )
)

/**
 * What a new install started with before [DefaultLayout]. It was saved only with the first change, so an install from
 * then can still have no file. It must never change.
 */
val EarlierDefaultLayout = Layout(
    pages = listOf(
        Page(DefaultPages.READING, modules = listOf(first(ModuleIds.CLOCK), first(ModuleIds.CURRENT_BOOK, rows = 9))),
        Page(DefaultPages.APPS, modules = listOf(first(ModuleIds.FAVORITES))),
        Page(DefaultPages.DAY, modules = listOf(first(ModuleIds.CALENDAR), first(ModuleIds.TASKS)))
    )
)

/** As many as there is room for. A module that the user adds starts with five. */
private val RecentBooks
    get() = ModuleSettings(mapOf("count" to JsonPrimitive("2")))

private fun first(
    moduleId: String,
    number: String = "1",
    rows: Int? = null,
    settings: ModuleSettings = ModuleSettings()
) = ModuleInstance(
    id = "${moduleId}_$number",
    moduleId = moduleId,
    settings = settings,
    size = rows?.let(::ModuleSize)
)

/**
 * Whether the pages, the start page, the navigation, the index and the shared settings are the ones of [DefaultLayout],
 * whatever ids its modules and stacks have, whoever chose their heights and whichever module of a stack is visible.
 */
fun Layout.isDefault(): Boolean = navigation == DefaultLayout.navigation && index == DefaultLayout.index &&
    shared == DefaultLayout.shared && startIndex == DefaultLayout.startIndex &&
    pages.withoutModuleIds() == DefaultLayout.pages.withoutModuleIds()

private fun List<Page>.withoutModuleIds() = map { page ->
    val stacks = page.modules.mapNotNull { it.stack }.distinct()
    page.copy(
        modules = page.modules.map { module ->
            val stack = module.stack?.let { stacks.indexOf(it).toString() }
            module.copy(id = "", heightChosen = false, stack = stack, shown = false)
        }
    )
}

/**
 * The default layout, with this one kept in [Layout.previous] in place of an older one. The theme, the spaces and
 * the text size are not part of it.
 * Changes nothing when this is already the default, so that restoring twice does not lose what was kept.
 */
fun Layout.restoringDefault(): Layout {
    if (isDefault()) return this
    // The modules that are kept still have their ids, and no two modules may share one. A removed one ends here, and
    // with its id in use again it would not be cleaned up.
    val taken = (instances + removed?.instances.orEmpty() + imported?.before?.keptInstances.orEmpty())
        .map { it.id }.toMutableList()
    return copy(
        navigation = DefaultLayout.navigation,
        index = DefaultLayout.index,
        shared = DefaultLayout.shared,
        start = DefaultLayout.start,
        pages = DefaultLayout.pages.map { page ->
            page.copy(modules = page.modules.map { it.copy(id = freeId(it.moduleId, taken).also(taken::add)) })
        },
        previous = copy(previous = null, removed = null, imported = null),
        removed = null
    )
}

/**
 * Brings back the layout that [restoringDefault] kept, with the look of now: the theme, dark or paper, its covers, the
 * spaces and the text size, and with the last import still there to undo. What else changed since then is lost.
 */
fun Layout.undoingRestore(): Layout = previous?.copy(
    theme = theme,
    themeId = themeId,
    coversInDots = coversInDots,
    moduleSpace = moduleSpace,
    lineSpace = lineSpace,
    textSize = textSize,
    imported = imported
) ?: this
