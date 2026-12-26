package dev.migpbor.breu.data.apps

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Process
import android.util.Log
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import dev.migpbor.breu.data.DataResult
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The icons of the apps and their main colors. Each is read once, on [dispatcher], and kept in memory. Create only one. */
class AppIconSource(private val context: Context, private val dispatcher: CoroutineDispatcher) {
    private val icons = object : LruCache<App, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: App, value: Bitmap) = value.allocationByteCount
    }
    private val colors = ConcurrentHashMap<App, DataResult<Int>>()

    /** The icon if it was already read, so that a list can draw it at once. */
    fun cachedIcon(app: App): Bitmap? = icons.get(app)

    /** The icon in its own colors. */
    suspend fun icon(app: App): DataResult<Bitmap> {
        cachedIcon(app)?.let { return DataResult.Ok(it) }
        return withContext(dispatcher) {
            reading(app) { icon -> DataResult.Ok(icon.also { icons.put(app, it) }) }
        }
    }

    /** The color if it was already computed. */
    fun cachedMainColor(app: App): DataResult<Int>? = colors[app]

    /** The color that covers most of the icon, as ARGB; a gray only when there is no real color. Missing when the icon is only black and white. */
    suspend fun mainColor(app: App): DataResult<Int> {
        cachedMainColor(app)?.let { return it }
        return withContext(dispatcher) {
            reading(app) { icon ->
                val color = Palette.from(icon).generate().mainColor()
                val result = if (color == null) DataResult.Missing else DataResult.Ok(color)
                result.also { colors[app] = it }
            }
        }
    }

    /** Palette already leaves out what is almost black or white. The largest light gray may still be the background. */
    private fun Palette.mainColor(): Int? {
        val colorful = swatches.filter {
            val channels = listOf(Color.red(it.rgb), Color.green(it.rgb), Color.blue(it.rgb))
            channels.max() - channels.min() >= MIN_COLORFULNESS
        }
        return (colorful.maxByOrNull { it.population } ?: dominantSwatch)?.rgb
    }

    /** Failures are not cached, so the next time can work. */
    private fun <T> reading(app: App, use: (Bitmap) -> DataResult<T>): DataResult<T> = try {
        readIcon(app)?.let(use) ?: DataResult.Missing
    } catch (e: RuntimeException) {
        Log.w("Breu", "An app icon could not be read", e)
        DataResult.Invalid
    }

    private fun readIcon(app: App): Bitmap? {
        val size = (ICON_DP * context.resources.displayMetrics.density).roundToInt()
        return context.getSystemService(LauncherApps::class.java)
            .getActivityList(app.packageName, Process.myUserHandle())
            .find { it.componentName.className == app.activityName }
            ?.getIcon(0)
            ?.toBitmap(size, size)
    }

    private companion object {
        const val ICON_DP = 48

        /** How far apart the red, green and blue of a color must be, out of 255, for it not to look gray. */
        const val MIN_COLORFULNESS = 48

        /** Room for about 200 icons on a phone with three pixels per dp. */
        const val MAX_BYTES = 16 * 1024 * 1024
    }
}
