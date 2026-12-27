package dev.migpbor.breu.data.apps

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.Log
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.platform.AppLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/** The apps the user can open, read in [scope]. Create only one, so that every module shares the same list. */
class AppsSource(private val context: Context, scope: CoroutineScope) {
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

    /**
     * One entry of each of [apps], from the last installed to the first. An update does not count, and Breu itself is
     * left out.
     */
    internal fun newestFirst(apps: List<App>): List<App> = apps
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { it to installTime(it) }
        .sortedByDescending { (_, time) -> time }
        .map { (app, _) -> app }

    /** Zero, so the last place, for an app that is already gone. */
    private fun installTime(app: App): Long = try {
        context.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime
    } catch (_: PackageManager.NameNotFoundException) {
        0
    }

    /** Opens [app], or does nothing if it is already gone. */
    fun open(app: App) = AppLauncher(context).open(app.packageName, app.activityName)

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
        return if (apps.isEmpty()) DataResult.Missing else DataResult.Ok(apps.sortedByLabel())
    }

    private fun launcherApps() = context.getSystemService(LauncherApps::class.java)
}

private class PackageCallback(private val onChange: () -> Unit) : LauncherApps.Callback() {
    override fun onPackageAdded(packageName: String, user: UserHandle) = onChange()

    override fun onPackageRemoved(packageName: String, user: UserHandle) = onChange()

    override fun onPackageChanged(packageName: String, user: UserHandle) = onChange()

    override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChange()

    override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
        onChange()
}
