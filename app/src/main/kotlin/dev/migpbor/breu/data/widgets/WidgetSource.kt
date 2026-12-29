package dev.migpbor.breu.data.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.SystemScreen
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** A widget that an installed app offers. [provider] identifies it. */
data class Widget(val provider: String, val label: String, val appLabel: String) {
    /** The one of its app when it has none. */
    val name: String
        get() = label.ifBlank { appLabel }

    /** The name of the app, or null when the [name] already has it. */
    val otherAppLabel: String?
        get() = appLabel.takeUnless { it.isBlank() || name.contains(it.trim(), ignoreCase = true) }
}

/**
 * The widgets of other apps. Android knows each one that Breu shows by a number, which stays reserved until [free]. The
 * list is read on [dispatcher]; what is not a suspend function belongs to the main thread. Create only one.
 */
class WidgetSource(private val context: Context, private val dispatcher: CoroutineDispatcher) {
    private val host by lazy { Host(context, onProvidersChanged = { providerChanges.update { it + 1 } }) }

    /** Null on a device without widgets. */
    private val manager: AppWidgetManager? by lazy { AppWidgetManager.getInstance(context) }

    /** The numbers this process reserved. A setup or a save on its way may still need one that no layout has. */
    private val reserved: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** How many times an app with widgets came, went or changed while a slot was listening. */
    private val providerChanges = MutableStateFlow(0)

    /** How many slots are listening, and how many views they hold. The system has only one listener for all. */
    private var listeners = 0
    private var views = 0

    /** Every widget the user can choose, sorted by app and then by name. Missing when there is none. */
    suspend fun installed(): DataResult<List<Widget>> = withContext(dispatcher) {
        reading("The widgets could not be read") {
            val byLabel = Collator.getInstance()
            val widgets = manager?.installedProviders.orEmpty()
                .filterNot { it.isHidden() }
                .map { it.toWidget() }
                .sortedWith(compareBy(byLabel, Widget::appLabel).thenBy(byLabel, Widget::label))
            if (widgets.isEmpty()) DataResult.Missing else DataResult.Ok(widgets)
        }
    }

    /** Reserves the number of one more widget. */
    fun reserve(): DataResult<Int> = reading("No widget could be reserved") {
        DataResult.Ok(host.allocateAppWidgetId().also(reserved::add))
    }

    /** Puts [widget] in [id]. False when Android has to ask the user first, with [permissionScreen]. */
    fun bind(id: Int, widget: Widget): DataResult<Boolean> = reading("The widget could not be bound") {
        val provider = ComponentName.unflattenFromString(widget.provider)
        val manager = manager
        if (provider == null || manager == null) {
            DataResult.Missing
        } else {
            DataResult.Ok(manager.bindAppWidgetIdIfAllowed(id, provider))
        }
    }

    /** Asks the user to let Breu show [widget], and puts it in [id] if they accept. */
    fun permissionScreen(id: Int, widget: Widget) = SystemScreen { activity, requestCode ->
        val request = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(
                AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,
                ComponentName.unflattenFromString(widget.provider)
            )
        opening { activity.startActivityForResult(request, requestCode) }
    }

    /** The widget's own configuration. Missing when it has none. */
    fun configurationScreen(id: Int): DataResult<SystemScreen> = reading("The widget could not be read") {
        if (manager?.getAppWidgetInfo(id)?.configure == null) {
            DataResult.Missing
        } else {
            DataResult.Ok(
                SystemScreen { activity, requestCode ->
                    // Only the host may start it, because the app does not have to open it to others.
                    opening { host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null) }
                }
            )
        }
    }

    /**
     * Whether the widget in [id] can be shown with [createView]. While it is collected, the system sends what changes
     * in the widgets. Missing from the moment the widget is gone, for example with its app.
     */
    fun widget(id: Int): Flow<DataResult<Unit>> = flow {
        startListening()
        try {
            emitAll(
                providerChanges
                    .map { if (manager?.getAppWidgetInfo(id) == null) DataResult.Missing else DataResult.Ok(Unit) }
                    .distinctUntilChanged()
            )
        } finally {
            stopListening()
        }
    }.catch {
        Log.w(TAG, "The widget could not be read", it)
        emit(DataResult.Invalid)
    }

    /**
     * Which widget is in [id], with its names. Read once, each time someone starts to collect, without listening to the
     * widget. Missing when the widget is gone.
     */
    fun chosen(id: Int): Flow<DataResult<Widget>> = flow {
        emit(
            reading("The widget could not be read") {
                manager?.getAppWidgetInfo(id)?.let {
                    DataResult.Ok(it.toWidget())
                } ?: DataResult.Missing
            }
        )
    }.flowOn(dispatcher)

    /** The smallest size, in dp, that the app of the widget in [id] lets it have. Missing when the widget is gone. */
    fun smallestSize(id: Int): DataResult<SizeF> = reading("The widget could not be read") {
        manager?.getAppWidgetInfo(id)?.let {
            val padding = AppWidgetHostView.getDefaultPaddingForWidget(context, it.provider, null)
            val density = context.resources.displayMetrics.density
            DataResult.Ok(
                SizeF(
                    (it.widthLimits(density).first + padding.left + padding.right) / density,
                    (it.heightLimits(density).first + padding.top + padding.bottom) / density
                )
            )
        } ?: DataResult.Missing
    }

    /** The widget in [id], drawn by its app, or an empty view if it has just gone. Needs [releaseView] at the end. */
    fun createView(context: Context, id: Int): View {
        views++
        return try {
            manager?.getAppWidgetInfo(id)?.let { host.createView(context, id, it) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "The widget could not be shown", e)
            null
        } ?: View(context)
    }

    /** While [view] is [paused], what the system sends for its widget waits, and only the last of it is then drawn. */
    fun pauseView(view: View, paused: Boolean) {
        (view as? HostView)?.isPaused = paused
    }

    /**
     * [view] is no longer needed. The host keeps every view it made, and with it the screen it was on, until the last
     * one is released, so until then this one ignores what the system sends for its widget.
     */
    fun releaseView(view: View) {
        (view as? HostView)?.isReleased = true
        if (--views == 0) host.clearViews()
    }

    /** The user no longer wants the widget in [id]. */
    suspend fun free(id: Int) = withContext(dispatcher) { delete(id) }

    /** Frees what an earlier run of Breu reserved and is not [inUse], such as a setup that never ended. */
    suspend fun freeAllExcept(inUse: Set<Int>) = withContext(dispatcher) {
        val kept = inUse + reserved
        val ids = reading("The reserved widgets could not be read") { DataResult.Ok(host.appWidgetIds.toList()) }
        if (ids is DataResult.Ok) ids.value.filterNot(kept::contains).forEach(::delete)
    }

    private fun delete(id: Int) {
        try {
            host.deleteAppWidgetId(id)
            reserved -= id
        } catch (e: RuntimeException) {
            Log.w(TAG, "The widget could not be freed", e)
        }
    }

    private fun startListening() {
        if (listeners == 0) host.startListening()
        listeners++
    }

    private fun stopListening() {
        if (--listeners > 0) return
        try {
            host.stopListening()
        } catch (e: RuntimeException) {
            Log.w(TAG, "The widgets are still listened to", e)
        }
    }

    private fun AppWidgetProviderInfo.isHidden() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0

    private fun AppWidgetProviderInfo.toWidget() =
        Widget(provider.flattenToString(), loadLabel(context.packageManager).orEmpty(), app())

    private fun AppWidgetProviderInfo.app(): String {
        val packages = context.packageManager
        return try {
            packages.getApplicationLabel(packages.getApplicationInfo(provider.packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            provider.packageName
        }
    }

    /** The widget service throws when the system fails, and when an app goes away halfway. */
    private fun <T> reading(failure: String, read: () -> DataResult<T>): DataResult<T> = try {
        read()
    } catch (e: RuntimeException) {
        Log.w(TAG, failure, e)
        DataResult.Invalid
    }

    private fun opening(open: () -> Unit): Boolean = try {
        open()
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "The screen could not be opened", e)
        false
    }

    private class Host(context: Context, private val onProvidersChanged: () -> Unit) :
        AppWidgetHost(context, HOST_ID) {
        public override fun clearViews() = super.clearViews()

        override fun onProvidersChanged() = onProvidersChanged.invoke()

        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?) = HostView(context)
    }

    /**
     * Tells the widget how big it is, because some draw nothing until they know. It never gets larger than its app
     * allows: the rest of the slot stays empty.
     */
    private class HostView(context: Context) : AppWidgetHostView(context) {
        var isReleased = false
        var isPaused = false
            set(value) {
                field = value
                if (!value && hasWaiting) updateAppWidget(waiting)
            }

        /** What came while this was paused. Null can come too, when the app has nothing to show yet. */
        private var waiting: RemoteViews? = null
        private var hasWaiting = false

        override fun updateAppWidget(remoteViews: RemoteViews?) {
            hasWaiting = isPaused && !isReleased
            waiting = remoteViews.takeIf { hasWaiting }
            if (!isPaused && !isReleased) super.updateAppWidget(remoteViews)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val density = resources.displayMetrics.density
            val width = appWidgetInfo?.widthLimits(density)?.last
            val height = appWidgetInfo?.heightLimits(density)?.last
            super.onMeasure(
                widthMeasureSpec.atMost(width, paddingLeft + paddingRight),
                heightMeasureSpec.atMost(height, paddingTop + paddingBottom)
            )
        }

        private fun Int.atMost(limit: Int?, padding: Int): Int {
            if (limit == null || limit == Int.MAX_VALUE) return this
            return MeasureSpec.makeMeasureSpec(
                minOf(MeasureSpec.getSize(this), limit + padding),
                MeasureSpec.getMode(this)
            )
        }

        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            super.onSizeChanged(width, height, oldWidth, oldHeight)
            val density = resources.displayMetrics.density
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    updateAppWidgetSize(Bundle(), listOf(SizeF(width / density, height / density)))
                } else {
                    val widthDp = (width / density).toInt()
                    val heightDp = (height / density).toInt()
                    @Suppress("DEPRECATION")
                    updateAppWidgetSize(null, widthDp, heightDp, widthDp, heightDp)
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "The widget does not know its size", e)
            }
        }
    }

    private companion object {
        /** The least and the most that the widget can measure, in pixels and without the space around it. */
        fun AppWidgetProviderInfo.widthLimits(density: Float) = limits(
            resizable = resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
            start = minWidth,
            least = minResizeWidth,
            most = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) maxResizeWidth else 0,
            startCells = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) targetCellWidth else 0,
            cell = CELL_WIDTH * density,
            cellGap = CELL_GAP * density
        )

        fun AppWidgetProviderInfo.heightLimits(density: Float) = limits(
            resizable = resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
            start = minHeight,
            least = minResizeHeight,
            most = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) maxResizeHeight else 0,
            startCells = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) targetCellHeight else 0,
            cell = CELL_HEIGHT * density,
            cellGap = CELL_GAP * density
        )

        /** As Android documents each field: a limit that contradicts the size the widget starts with is ignored. */
        private fun limits(
            resizable: Boolean,
            start: Int,
            least: Int,
            most: Int,
            startCells: Int,
            cell: Float,
            cellGap: Float
        ): IntRange {
            if (resizable) {
                val smallest = if (least in 1..start) least else start
                return smallest..(if (most > 0 && most >= start) most else Int.MAX_VALUE)
            }
            val fixed = maxOf(start, if (startCells > 0) (startCells * cell - cellGap).toInt() else 0)
            // It declares nothing.
            return if (fixed <= 0) 0..Int.MAX_VALUE else fixed..fixed
        }

        /** The size in dp of the cells that apps count in, as Android's guide gives it for a phone. */
        const val CELL_WIDTH = 73
        const val CELL_HEIGHT = 118
        const val CELL_GAP = 16

        const val TAG = "Breu"

        /** Tells this host from others of the same app. The system saves it, so it must never change. */
        const val HOST_ID = 1
    }
}
