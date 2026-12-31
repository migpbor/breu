package dev.migpbor.breu.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.platform.AppLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

/**
 * The apps the user can open, read in [scope]. Create only one, so that every module shares the same list.
 *
 * @param pause gets each app that the user opens, and opens it now, later or never by calling `start`.
 */
class AppsSource(
    private val context: Context,
    private val scope: CoroutineScope,
    private val pause: (app: App, start: () -> Unit) -> Unit = { _, start -> start() }
) {
    /**
     * The apps sorted by label, and a new list when one is installed, updated or removed. The system is only listened to
     * while someone collects. Whoever collects later gets the last list at once, then a new one if it changed meanwhile.
     */
    val apps: Flow<DataResult<List<App>>> =
        packageChanges()
            .map { readApps() }
            .catch {
                Log.w("Breu", "The app list could not be read", it)
                emit(DataResult.Invalid)
            }
            .shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)
            .distinctUntilChanged()

    private val mutableOpened =
        MutableSharedFlow<App>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Each app as [open] opens it, from anywhere in Breu, but not Breu itself. */
    val opened: SharedFlow<App> = mutableOpened.asSharedFlow()

    /** Opens [app], after its pause if it has one, or does nothing if it is already gone. */
    fun open(app: App) = pause(app) {
        val isOpen = AppLauncher(context).open(app.packageName, app.activityName)
        if (isOpen && app.packageName != context.packageName) mutableOpened.tryEmit(app)
    }

    /** What Android offers for [app] now. What cannot be read, or an app that is gone, offers nothing. */
    suspend fun offers(app: App): AppOffers = withContext(scope.coroutineContext.minusKey(Job)) {
        AppOffers(
            shortcuts = readingOffer(emptyList()) { shortcutsOf(app) },
            canUninstall = readingOffer(false) { canUninstall(app) }
        )
    }

    private fun <T> readingOffer(nothing: T, read: () -> T): T = try {
        read()
    } catch (_: RuntimeException) {
        // Without the exception, whose text can have the name of the app.
        Log.w("Breu", "What an app offers could not be read")
        nothing
    }

    /** Opens a [shortcut] of [app], which counts as opening the app and has the same pause. */
    fun openShortcut(app: App, shortcut: AppShortcut) = pause(app) {
        val isOpen = AppLauncher(context).openShortcut(app.packageName, shortcut.id)
        if (isOpen && app.packageName != context.packageName) mutableOpened.tryEmit(app)
    }

    /** Opens the page of [app] in the settings of Android. */
    fun openInfo(app: App) {
        AppLauncher(context).openInfo(app.packageName, app.activityName)
    }

    /** Android asks the user first. Once the app is gone, it leaves [apps]. */
    fun uninstall(app: App) {
        AppLauncher(context).uninstall(app.packageName)
    }

    /** The fixed ones come first and then the ones that change, each in the order of the app. */
    private fun shortcutsOf(app: App): List<AppShortcut> {
        val launcherApps = launcherApps()
        // Android only lets the Home app read them.
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(ComponentName(app.packageName, app.activityName))
            .setQueryFlags(ShortcutQuery.FLAG_MATCH_MANIFEST or ShortcutQuery.FLAG_MATCH_DYNAMIC)
        return launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty()
            .filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .mapNotNull { shortcut ->
                val label = shortcut.shortLabel?.ifBlank { null } ?: shortcut.longLabel?.ifBlank { null }
                label?.let { AppShortcut(shortcut.id, it.toString()) }
            }
            .take(MAX_SHORTCUTS)
    }

    /** An app that came with the phone can only lose its updates, so it counts as one that has to stay. */
    private fun canUninstall(app: App): Boolean {
        val users = context.getSystemService(UserManager::class.java)
        val forbidden = listOf(UserManager.DISALLOW_UNINSTALL_APPS, UserManager.DISALLOW_APPS_CONTROL)
        if (forbidden.any(users::hasUserRestriction)) return false
        val installed = launcherApps().getActivityList(app.packageName, Process.myUserHandle()).firstOrNull()
        return installed != null && installed.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0
    }

    /** Emits once at the start, then on every change. Changes that come while the list is being read count as one. */
    private fun packageChanges(): Flow<Unit> = callbackFlow {
        val callback = PackageCallback { trySend(Unit) }
        val launcherApps = launcherApps()
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        trySend(Unit)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }.conflate()

    private fun readApps(): DataResult<List<App>> {
        val apps = launcherApps().getActivityList(null, Process.myUserHandle()).map {
            App(
                packageName = it.componentName.packageName,
                activityName = it.componentName.className,
                label = it.label.toString(),
                apkPath = it.applicationInfo.sourceDir.orEmpty()
            )
        }
        return if (apps.isEmpty()) DataResult.Missing else DataResult.Ok(apps.sortedByLabel().tellingApartSameNames())
    }

    private fun launcherApps() = context.getSystemService(LauncherApps::class.java)

    private companion object {
        /** As many as Android itself advises an app to have. */
        const val MAX_SHORTCUTS = 4
    }
}

private class PackageCallback(private val onChange: () -> Unit) : LauncherApps.Callback() {
    override fun onPackageAdded(packageName: String, user: UserHandle) = onChange()

    override fun onPackageRemoved(packageName: String, user: UserHandle) = onChange()

    override fun onPackageChanged(packageName: String, user: UserHandle) = onChange()

    override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChange()

    override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
        onChange()
}
