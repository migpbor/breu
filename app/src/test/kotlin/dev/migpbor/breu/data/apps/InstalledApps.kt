package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Process
import android.os.UserHandle
import android.util.Pair
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val ICON_ID = 1

/**
 * Makes Robolectric list [app], with Android's default icon when [icon] is null. Nobody is told, so use it only before
 * anyone reads the list, and [installNewApp] after.
 *
 * @param cameWithPhone whether it is part of the system, so nobody can uninstall it.
 */
fun installApp(app: App, icon: Drawable? = null, cameWithPhone: Boolean = false) {
    val context = ApplicationProvider.getApplicationContext<Application>()
    icon?.let { shadowOf(context.packageManager).addDrawableResolution(app.packageName, ICON_ID, it) }
    shadowOf(context.getSystemService(LauncherApps::class.java))
        .addActivity(
            Process.myUserHandle(),
            app.toLauncherActivityInfo(
                if (icon ==
                    null
                ) {
                    0
                } else {
                    ICON_ID
                },
                cameWithPhone
            )
        )
}

/** Lists [app] and tells who listens, as Android does when the user installs it. */
fun installNewApp(app: App) {
    installApp(app)
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.getSystemService(LauncherApps::class.java)).notifyPackageAdded(app.packageName)
}

/** Puts [app] in the place of the version that is installed and tells who listens, as Android does after an update. */
fun updateApp(app: App, icon: Drawable? = null) {
    unlist(app)
    installApp(app, icon)
    notifyPackageChanged(app)
}

/** Takes [app] off the list and tells who listens, as Android does when the user disables it. */
fun disableApp(app: App) {
    unlist(app)
    notifyPackageChanged(app)
}

/** Lists [app] again and tells who listens, as Android does when the user enables it. */
fun enableApp(app: App) {
    installApp(app)
    notifyPackageChanged(app)
}

/** Takes [app] off the list and tells who listens, as Android does when the user uninstalls it. */
fun uninstallApp(app: App) {
    unlist(app)
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.getSystemService(LauncherApps::class.java)).notifyPackageRemoved(app.packageName)
}

/** Robolectric has no way to do it, so this reaches into its list. */
private fun unlist(app: App) {
    val listed = ReflectionHelpers.getStaticField<Any>(ShadowLauncherApps::class.java, "activityList")
    val activities = ReflectionHelpers.callInstanceMethod<MutableCollection<LauncherActivityInfo>>(
        listed,
        "get",
        ClassParameter.from(Any::class.java, Process.myUserHandle())
    )
    check(activities.removeAll { it.componentName.packageName == app.packageName }) { "$app is not installed" }
}

/** Robolectric only tells about installed and removed apps, so this calls the same listeners. */
private fun notifyPackageChanged(app: App) {
    val listeners = ReflectionHelpers.getStaticField<List<Pair<LauncherApps.Callback, Handler>>>(
        ShadowLauncherApps::class.java,
        "callbacks"
    )
    listeners.forEach { (callback, handler) ->
        handler.post { callback.onPackageChanged(app.packageName, Process.myUserHandle()) }
    }
}

private operator fun <A> Pair<A, *>.component1(): A = first

private operator fun <B> Pair<*, B>.component2(): B = second

/** Android has no public way to create one. */
private fun App.toLauncherActivityInfo(iconId: Int, cameWithPhone: Boolean): LauncherActivityInfo {
    val app = this
    val activity = ActivityInfo().apply {
        packageName = app.packageName
        name = app.activityName
        nonLocalizedLabel = app.label
        icon = iconId
        applicationInfo = ApplicationInfo().apply {
            packageName = app.packageName
            sourceDir = app.apkPath
            if (cameWithPhone) flags = ApplicationInfo.FLAG_SYSTEM
        }
    }
    val internalClass = Class.forName("android.content.pm.LauncherActivityInfoInternal")
    val statesClass = Class.forName("android.content.pm.IncrementalStatesInfo")
    val internal = ReflectionHelpers.callConstructor(
        internalClass,
        ClassParameter.from(ActivityInfo::class.java, activity),
        ClassParameter(statesClass, null),
        ClassParameter.from(UserHandle::class.java, Process.myUserHandle()),
        ClassParameter.from(Boolean::class.javaPrimitiveType, false)
    )
    return ReflectionHelpers.callConstructor(
        LauncherActivityInfo::class.java,
        ClassParameter.from(Context::class.java, ApplicationProvider.getApplicationContext()),
        ClassParameter(internalClass, internal)
    )
}
