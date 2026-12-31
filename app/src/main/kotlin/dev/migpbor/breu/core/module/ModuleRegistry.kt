package dev.migpbor.breu.core.module

import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.data.tips.GestureTipsSource
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.modules.apps.AppListModule
import dev.migpbor.breu.modules.apps.FavoritesModule
import dev.migpbor.breu.modules.calendar.CalendarModule
import dev.migpbor.breu.modules.clock.ClockModule
import dev.migpbor.breu.modules.reading.CurrentBookModule
import dev.migpbor.breu.modules.reading.LibraryModule
import dev.migpbor.breu.modules.reading.RecentBooksModule
import dev.migpbor.breu.modules.tasks.NotesModule
import dev.migpbor.breu.modules.tasks.TasksModule
import dev.migpbor.breu.modules.tips.GestureTipsModule
import dev.migpbor.breu.modules.widget.WidgetModule

/** The modules this version of the app knows. */
class ModuleRegistry(val modules: List<BreuModule>) {
    private val byId = modules.associateBy { it.id }

    /** The ones that the user can add to a page. */
    val addable: List<BreuModule> = modules.filter { it.canBeAdded }

    init {
        require(byId.size == modules.size) { "Two modules have the same id" }
    }

    fun find(moduleId: String): BreuModule? = byId[moduleId]

    /** The modules to render on [page], in order. Unknown ones are skipped. */
    fun resolve(page: Page): List<PlacedModule> = page.modules.mapNotNull(::place)

    /** Null when this version does not know the module. */
    fun place(instance: ModuleInstance): PlacedModule? = find(instance.moduleId)?.let { PlacedModule(instance, it) }
}

data class PlacedModule(val instance: ModuleInstance, val module: BreuModule)

/** Every module of the app. Register new ones here. */
fun appModules(
    apps: AppsSource,
    icons: AppIconSource,
    favorites: FavoritesSource,
    clock: ClockSource,
    widgets: WidgetSource,
    folders: FoldersSource,
    books: KoreaderBooksSource,
    library: LibrarySource,
    libraryOrder: OwnOrderSource,
    koreader: KoreaderApp,
    tips: GestureTipsSource,
    tasks: TasksSource,
    reminders: ReminderPermissions,
    calendar: CalendarSource,
    permissions: PermissionSource
): ModuleRegistry = ModuleRegistry(
    listOf(
        FavoritesModule(apps, icons, favorites),
        AppListModule(apps, icons, favorites),
        ClockModule(clock),
        CurrentBookModule(folders, books, koreader),
        RecentBooksModule(folders, books, koreader),
        LibraryModule(folders, library, libraryOrder, koreader),
        CalendarModule(calendar, tasks, clock, permissions),
        TasksModule(tasks, clock, reminders),
        NotesModule(tasks),
        WidgetModule(widgets),
        GestureTipsModule(tips)
    )
)
