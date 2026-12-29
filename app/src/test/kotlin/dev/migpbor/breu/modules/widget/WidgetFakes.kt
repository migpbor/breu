package dev.migpbor.breu.modules.widget

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.annotation.Resetter
import org.robolectric.shadows.ShadowAppWidgetHost
import org.robolectric.util.ReflectionHelpers

/** The system's side of a widget host, which Robolectric only has in part: the reserved numbers and the drawing. */
@Implements(AppWidgetHost::class)
class FakeWidgetHost : ShadowAppWidgetHost() {
    @RealObject
    private lateinit var host: AppWidgetHost

    @Implementation
    override fun allocateAppWidgetId(): Int = (++last).also(ids::add)

    @Implementation
    fun getAppWidgetIds(): IntArray = ids.toIntArray()

    @Implementation
    fun deleteAppWidgetId(id: Int) {
        ids -= id
    }

    @Implementation
    fun clearViews() {
        clears++
    }

    @Implementation
    override fun createView(context: Context, id: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        super.createView(context, id, info).also {
            // Robolectric keeps the number to itself, and the view needs it to tell the widget its size.
            ReflectionHelpers.setField(AppWidgetHostView::class.java, it, "mAppWidgetId", id)
            it.updateAppWidget(content.getValue(info.provider.packageName))
            views[id] = it
        }

    @Implementation
    override fun startListening() {
        if (failing) throw IllegalStateException("The widget service failed")
        super.startListening()
        listening = true
        wasListening = true
        current = host
    }

    @Implementation
    override fun stopListening() {
        super.stopListening()
        listening = false
    }

    /** The system starts it by itself, so the app only sees that it was asked to. */
    @Implementation
    fun startAppWidgetConfigureActivityForResult(
        activity: Activity,
        id: Int,
        flags: Int,
        requestCode: Int,
        options: Bundle?
    ) = activity.startActivityForResult(
        Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        requestCode
    )

    companion object {
        val ids = sortedSetOf<Int>()
        val content = mutableMapOf<String, RemoteViews>()
        var listening = false

        /** Whether the system fails to show any widget. */
        var failing = false

        /** Whether anything ever listened. */
        var wasListening = false
        var clears = 0

        /** The last view of each widget. The system sends it what changes. */
        val views = mutableMapOf<Int, AppWidgetHostView>()

        /** The last one that listened. */
        private var current: AppWidgetHost? = null
        private var last = 0

        /** As the system does after an app with widgets was installed, uninstalled or disabled. */
        fun tellProvidersChanged() {
            if (listening) {
                ReflectionHelpers.callInstanceMethod<Unit>(checkNotNull(current), "onProvidersChanged")
            }
        }

        @Resetter
        @JvmStatic
        fun reset() {
            ids.clear()
            content.clear()
            listening = false
            failing = false
            wasListening = false
            clears = 0
            views.clear()
            current = null
            last = 0
        }
    }
}

/** Installs an app whose only widget shows [text] on [color]. A tap on it opens [text] as an action. */
@Suppress("DEPRECATION")
fun installWidget(packageName: String, appLabel: String, text: String, color: Int, configurable: Boolean = false) {
    val context = ApplicationProvider.getApplicationContext<Application>()
    val app = ApplicationInfo().also {
        it.packageName = packageName
        it.name = appLabel
        it.nonLocalizedLabel = appLabel
    }
    shadowOf(context.packageManager).installPackage(
        PackageInfo().also {
            it.packageName = packageName
            it.applicationInfo = app
        }
    )
    val receiver = ActivityInfo().also {
        it.packageName = packageName
        it.name = "$packageName.Widget"
        it.applicationInfo = app
        it.nonLocalizedLabel = text
    }
    val info = AppWidgetProviderInfo().also {
        it.provider = ComponentName(packageName, receiver.name)
        it.label = text
        if (configurable) it.configure = ComponentName(packageName, "$packageName.Configure")
        ReflectionHelpers.setField(it, "providerInfo", receiver)
    }
    shadowOf(AppWidgetManager.getInstance(context)).addInstalledProvider(info)
    val tap = PendingIntent.getActivity(context, 0, Intent(text), PendingIntent.FLAG_IMMUTABLE)
    FakeWidgetHost.content[packageName] =
        RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
            setTextViewText(android.R.id.text1, text)
            setTextColor(android.R.id.text1, Color.WHITE)
            setInt(android.R.id.text1, "setBackgroundColor", color)
            setOnClickPendingIntent(android.R.id.text1, tap)
        }
}

/** Uninstalls or disables the app of the widget in [id]. The system forgets the widget at once. */
fun removeWidgetApp(id: Int) {
    val context = ApplicationProvider.getApplicationContext<Application>()
    val manager = shadowOf(AppWidgetManager.getInstance(context))
    val gone = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)
    manager.removeInstalledProvider(gone)
    // Robolectric has no way to forget a widget.
    ReflectionHelpers.getField<MutableMap<Int, *>>(manager, "widgetInfos").remove(id)
    FakeWidgetHost.ids -= id
    FakeWidgetHost.tellProvidersChanged()
}
