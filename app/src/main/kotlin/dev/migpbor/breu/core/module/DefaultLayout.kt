package dev.migpbor.breu.core.module

/** The ids of the pages in [DefaultLayout]. They have no saved name, so their labels follow the phone's language. */
object DefaultPages {
    const val READING = "reading"
    const val APPS = "apps"
    const val DAY = "day"
}

/**
 * What a new install starts with. Modules that do not exist yet show up as soon as a version registers them. The
 * alphabet index has every app, so there is no app list.
 */
val DefaultLayout = Layout(
    pages = listOf(
        page(DefaultPages.READING, "clock", "current_book"),
        page(DefaultPages.APPS, ModuleIds.FAVORITES),
        page(DefaultPages.DAY, "calendar", "tasks")
    )
)

private fun page(id: String, vararg moduleIds: String) =
    Page(id = id, modules = moduleIds.map { ModuleInstance(id = "${it}_1", moduleId = it) })
