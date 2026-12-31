package dev.migpbor.breu

import android.app.Application
import android.os.Environment
import dev.migpbor.breu.core.module.DefaultLayout
import dev.migpbor.breu.core.module.EarlierDefaultLayout
import dev.migpbor.breu.core.module.LastKnown
import dev.migpbor.breu.core.module.LayoutEditor
import dev.migpbor.breu.core.module.LayoutImport
import dev.migpbor.breu.core.module.LayoutStore
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.UndoOffers
import dev.migpbor.breu.core.module.appModules
import dev.migpbor.breu.core.module.toExport
import dev.migpbor.breu.core.nav.OpenModules
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.AppsSource
import dev.migpbor.breu.data.apps.FavoritesSource
import dev.migpbor.breu.data.apps.ShortcutButtonSource
import dev.migpbor.breu.data.apps.SuggestedAppsSource
import dev.migpbor.breu.data.books.EpubSource
import dev.migpbor.breu.data.calendar.CalendarSource
import dev.migpbor.breu.data.clock.ClockSource
import dev.migpbor.breu.data.export.ExportSource
import dev.migpbor.breu.data.export.ImportSource
import dev.migpbor.breu.data.focus.AppPause
import dev.migpbor.breu.data.focus.FocusSource
import dev.migpbor.breu.data.folders.FoldersSource
import dev.migpbor.breu.data.koreader.KoreaderApp
import dev.migpbor.breu.data.koreader.KoreaderBooksSource
import dev.migpbor.breu.data.library.LibrarySource
import dev.migpbor.breu.data.library.OwnOrderSource
import dev.migpbor.breu.data.motion.MotionSource
import dev.migpbor.breu.data.notifications.NotificationSource
import dev.migpbor.breu.data.notifications.NotificationsOwner
import dev.migpbor.breu.data.permissions.PermissionSource
import dev.migpbor.breu.data.search.WebSearchSource
import dev.migpbor.breu.data.start.FirstRunSource
import dev.migpbor.breu.data.tasks.ReminderOwner
import dev.migpbor.breu.data.tasks.ReminderPermissions
import dev.migpbor.breu.data.tasks.ReminderSource
import dev.migpbor.breu.data.tasks.TasksSource
import dev.migpbor.breu.data.themes.ThemesSource
import dev.migpbor.breu.data.tips.GestureTipsSource
import dev.migpbor.breu.data.widgets.WidgetSource
import dev.migpbor.breu.modules.apps.AlphabetIndex
import dev.migpbor.breu.modules.apps.AppPicker
import dev.migpbor.breu.modules.apps.AppSearch
import dev.migpbor.breu.platform.DefaultApps
import dev.migpbor.breu.platform.wasUsedBeforeUpdate
import dev.migpbor.breu.ui.settings.ExportState
import dev.migpbor.breu.ui.settings.ImportState
import dev.migpbor.breu.ui.theme.CustomThemeFormat
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

open class BreuApplication :
    Application(),
    ReminderOwner,
    NotificationsOwner {
    /** Where the sources of the modules read. Only the UI tests change it. */
    protected open val sourceDispatcher: CoroutineDispatcher = Dispatchers.IO

    override val sourceScope by lazy { CoroutineScope(sourceDispatcher + SupervisorJob()) }

    /** Saves what the user changes. Lives here so that a save goes on after the screen that started it is destroyed. */
    val saveScope by lazy { MainScope() }

    /** Lives here because a file can only have one store per process. */
    val layoutStore by lazy {
        LayoutStore(
            File(filesDir, "layout.json"),
            { modules },
            beforeFirst = { if (!wasUsedBefore) firstRunSource.begin() },
            first = { if (wasUsedBefore) EarlierDefaultLayout else DefaultLayout }
        )
    }

    private val firstRunFile by lazy { File(filesDir, "first_run.json") }

    /** Asked once, because the first file of a new install would change the answer. Only a new install has this one. */
    private val wasUsedBefore by lazy { !firstRunFile.exists() && wasUsedBeforeUpdate() }

    /** Lives here because a file can only have one store per process. */
    val firstRunSource by lazy { FirstRunSource(firstRunFile, sourceScope) }

    /** Lives here so that turning the phone, or leaving the screen where something was removed, keeps the offer. */
    val undoOffers by lazy { UndoOffers(saveScope) }

    /** Runs once, before anything new can be removed. */
    val oldRemovalEnds: Job by lazy { saveScope.launch { LayoutEditor(layoutStore, modules).endOldRemoval() } }

    /** Lives here so that every module shares the same list. */
    val appsSource: AppsSource by lazy {
        AppsSource(this, sourceScope, pause = { app, start -> appPause.before(app, start) })
    }

    /** Lives here so that turning the phone does not start the wait again. */
    val appPause: AppPause by lazy {
        AppPause(focusSource, CoroutineScope(Dispatchers.Main.immediate + SupervisorJob()))
    }

    /** Lives here because a file can only have one store per process. */
    val favoritesSource by lazy { FavoritesSource(appsSource, File(filesDir, "favorites.json"), sourceScope) }

    /** Lives here so that each icon is read once. */
    val appIconSource by lazy { AppIconSource(this, sourceDispatcher) }

    /** Lives here because a file can only have one store per process. */
    val suggestedAppsSource by lazy {
        SuggestedAppsSource(appsSource, favoritesSource, File(filesDir, "suggested_apps.json"), sourceScope)
    }

    /** Lives here because a file can only have one store per process. */
    val shortcutButtonSource by lazy {
        ShortcutButtonSource(appsSource, File(filesDir, "shortcut_button.json"), sourceScope)
    }

    /** Lives here because a file can only have one store per process. */
    val focusSource: FocusSource by lazy {
        FocusSource(appsSource, DefaultApps(this), File(filesDir, "focus.json"), sourceScope)
    }

    /** Lives here so that the screen is whole at once after the phone turns. */
    val focusGroups by lazy { LastKnown(focusSource.groups) }

    /** Lives here because a file can only have one store per process. */
    val webSearchSource by lazy { WebSearchSource(this, File(filesDir, "web_search.json"), sourceScope) }

    /** Lives here because a file can only have one store per process. */
    val motionSource by lazy { MotionSource(this, File(filesDir, "motion.json"), sourceScope) }

    /** Lives here because a file can only have one store per process. */
    val gestureTipsSource by lazy { GestureTipsSource(File(filesDir, "gesture_tips.json"), sourceScope) }

    /** Lives here because a file can only have one store per process. */
    val permissionSource by lazy { PermissionSource(this, File(filesDir, "permissions.json"), sourceScope) }

    /** Lives here so that turning the phone keeps what was typed. */
    val appSearch by lazy {
        AppSearch(appsSource, appIconSource, favoritesSource, suggestedAppsSource, webSearchSource)
    }

    /** Lives here so that turning the phone keeps the same module open, and the end of the process does not. */
    val openModules = OpenModules()

    /** For the choices outside the modules. */
    val appPicker by lazy { AppPicker(appsSource, appIconSource) }

    val alphabetIndex by lazy { AlphabetIndex(appsSource, appIconSource, favoritesSource) }

    /** Lives here so that every reading module uses the same folders, and because a file can only have one store. */
    val foldersSource by lazy {
        FoldersSource(this, File(filesDir, "folders.json"), Environment.getExternalStorageDirectory(), sourceScope)
    }

    /** Lives here because the cache of the books can only have one owner. */
    private val epubSource by lazy { EpubSource(this, File(cacheDir, "books"), sourceDispatcher) }

    /** Lives here so that what was read is kept while the screen is away. */
    val koreaderBooksSource by lazy { KoreaderBooksSource(this, foldersSource, epubSource, sourceDispatcher) }

    /** Lives here so that what was read is kept, and because its cache can only have one owner. */
    val librarySource by lazy {
        LibrarySource(
            this,
            foldersSource,
            koreaderBooksSource,
            epubSource,
            File(cacheDir, "library"),
            sourceDispatcher
        )
    }

    /** Lives here because a file can only have one store per process. A choice of the user, so never in the cache. */
    val ownOrderSource by lazy { OwnOrderSource(File(filesDir, "library_order.json"), sourceScope) }

    /** Lives here because a folder can only have one source per process. */
    val themesSource by lazy { ThemesSource(File(filesDir, "themes"), CustomThemeFormat, sourceDispatcher) }

    /** Lives here so that the picker is whole at once after the phone turns. */
    val customThemes by lazy { LastKnown(themesSource.all) }

    /** Lives here because a database can only have one owner. */
    val tasksSource by lazy { TasksSource(this, getDatabasePath("tasks.db"), sourceScope) }

    /** Lives here so that turning the phone keeps the result, and a file is written to its end without the screen. */
    val exportState by lazy {
        val source = ExportSource(
            this,
            layout = { layoutStore.saved()?.let { DataResult.Ok(it.toExport(modules)) } ?: DataResult.Invalid },
            favorites = favoritesSource,
            libraryOrder = ownOrderSource,
            focus = focusSource,
            customThemes = themesSource,
            tasks = tasksSource,
            sourceDispatcher
        )
        ExportState(source, saveScope)
    }

    /** Lives here because its files can only have one store per process. */
    private val importSource by lazy {
        ImportSource(
            this,
            LayoutImport(layoutStore) { modules },
            favorites = favoritesSource,
            libraryOrder = ownOrderSource,
            focus = focusSource,
            customThemes = themesSource,
            tasks = tasksSource,
            reminders = reminderSource,
            pendingFile = File(filesDir, "import_pending.json"),
            keptFile = File(filesDir, "import_kept.json"),
            sourceScope
        )
    }

    /** Lives here for the same reasons as [exportState]. */
    val importState by lazy { ImportState(importSource, saveScope) }

    /** Lives here because it also works while no screen is there, and because a file can only have one store. */
    override val reminderSource: ReminderSource by lazy {
        ReminderSource(
            this,
            File(filesDir, "reminders.json"),
            tasksSource,
            isOn = layoutStore.layout.map { it.pageWith(ModuleIds.TASKS) != null },
            sourceScope,
            settleImport = { importSource.settle() },
            openTasks = { MainActivity.openingTasks(this) }
        )
    }

    /** Lives here because Android starts its service without a screen, and what it gives is only in memory. */
    override val notificationSource by lazy { NotificationSource(this, sourceDispatcher) }

    /** Only the UI tests change it. */
    open val modules: ModuleRegistry by lazy {
        appModules(
            apps = appsSource,
            icons = appIconSource,
            favorites = favoritesSource,
            clock = ClockSource(this),
            widgets = WidgetSource(this, sourceDispatcher),
            folders = foldersSource,
            books = koreaderBooksSource,
            library = librarySource,
            libraryOrder = ownOrderSource,
            koreader = KoreaderApp(this),
            tips = gestureTipsSource,
            tasks = tasksSource,
            reminders = ReminderPermissions(this, permissionSource),
            calendar = CalendarSource(this, sourceDispatcher),
            permissions = permissionSource
        )
    }
}
