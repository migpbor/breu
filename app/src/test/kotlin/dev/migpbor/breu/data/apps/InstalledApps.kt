package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val ICON_ID = 1

/** Makes Robolectric list [app], with Android's default icon when [icon] is null. */
fun installApp(app: App, icon: Drawable? = null) {
    val context = ApplicationProvider.getApplicationContext<Application>()
    icon?.let { shadowOf(context.packageManager).addDrawableResolution(app.packageName, ICON_ID, it) }
    shadowOf(context.getSystemService(LauncherApps::class.java))
        .addActivity(Process.myUserHandle(), app.toLauncherActivityInfo(if (icon == null) 0 else ICON_ID))
}

/** Android has no public way to create one. */
private fun App.toLauncherActivityInfo(iconId: Int): LauncherActivityInfo {
    val app = this
    val activity = ActivityInfo().apply {
        packageName = app.packageName
        name = app.activityName
        nonLocalizedLabel = app.label
        icon = iconId
        applicationInfo = ApplicationInfo().apply {
            packageName = app.packageName
            sourceDir = app.apkPath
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
