package dev.migpbor.breu.data.apps

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Bundle
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.CopyOnWriteArrayList
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * Robolectric cannot open a shortcut or the page of an app, so this keeps what was asked. It also only gives the
 * shortcuts that change, and not the fixed ones, so this answers for both.
 */
@Implements(LauncherApps::class)
class OpensFromLauncherApps : ShadowLauncherApps() {
    /** "package/id" of each shortcut, and "info package" of each page of an app. */
    val opened = CopyOnWriteArrayList<String>()

    /** What Android answers instead of opening anything. */
    var failure: RuntimeException? = null

    val shortcuts = CopyOnWriteArrayList<ShortcutInfo>()

    @Implementation
    override fun getShortcuts(query: ShortcutQuery, user: UserHandle): List<ShortcutInfo> {
        if (!hasShortcutHostPermission()) throw SecurityException("Not the Home app")
        val packageName = ReflectionHelpers.getField<String>(query, "mPackage")
        val activity = ReflectionHelpers.getField<ComponentName>(query, "mActivity")
        val flags = ReflectionHelpers.getField<Int>(query, "mQueryFlags")
        fun asks(flag: Int) = flags and flag != 0
        return shortcuts
            .filter { it.`package` == packageName && it.activity == activity }
            .filter {
                asks(
                    if (it.isDeclaredInManifest) ShortcutQuery.FLAG_MATCH_MANIFEST else ShortcutQuery.FLAG_MATCH_DYNAMIC
                )
            }
    }

    @Implementation
    override fun startShortcut(
        packageName: String,
        shortcutId: String,
        sourceBounds: Rect?,
        options: Bundle?,
        user: UserHandle
    ) {
        failure?.let { throw it }
        opened += "$packageName/$shortcutId"
    }

    @Implementation
    override fun startAppDetailsActivity(
        component: ComponentName,
        user: UserHandle,
        sourceBounds: Rect?,
        opts: Bundle?
    ) {
        failure?.let { throw it }
        opened += "info ${component.packageName}"
    }
}

val launcherAppsShadow: OpensFromLauncherApps
    get() = shadowOf(
        ApplicationProvider.getApplicationContext<Application>().getSystemService(LauncherApps::class.java)
    ) as OpensFromLauncherApps

/** Makes [app] offer a shortcut. Android gives them only to the Home app, which Breu then is. */
fun addShortcut(app: App, id: String, label: String, rank: Int = 0, fixed: Boolean = false, enabled: Boolean = true) {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val context = application.createPackageContextOf(app)
    val shortcut = ShortcutInfo.Builder(context, id)
        .setActivity(ComponentName(app.packageName, app.activityName))
        .setShortLabel(label)
        .setRank(rank)
        .build()
    fun flag(name: String) = ReflectionHelpers.getStaticField<Int>(ShortcutInfo::class.java, name)
    val flags =
        (if (fixed) flag("FLAG_MANIFEST") else flag("FLAG_DYNAMIC")) or if (enabled) 0 else flag("FLAG_DISABLED")
    ReflectionHelpers.callInstanceMethod<Unit>(
        shortcut,
        "addFlags",
        ClassParameter.from(Int::class.javaPrimitiveType, flags)
    )
    launcherAppsShadow.setHasShortcutHostPermission(true)
    launcherAppsShadow.shortcuts += shortcut
}

/** A shortcut belongs to the package of the context that builds it. */
private fun Application.createPackageContextOf(app: App): Context = object : ContextWrapper(this) {
    override fun getPackageName() = app.packageName
}
