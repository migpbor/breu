package dev.migpbor.breu.core.nav

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withStarted
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.App
import dev.migpbor.breu.data.apps.AppIconSource
import dev.migpbor.breu.data.apps.ButtonColor
import dev.migpbor.breu.data.apps.ButtonLook
import dev.migpbor.breu.data.apps.ButtonStyle
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.ui.theme.ButtonApp
import dev.migpbor.breu.ui.theme.ColorPolicy

/** The icons for what shows an app outside the modules, and whether they and their colors are in color. */
@Immutable
class AppLooks(val icons: AppIconSource, val colorPolicy: ColorPolicy)

/** The icon of [app], or null until it is read and when it cannot be. */
@Composable
internal fun appIcon(app: App, icons: AppIconSource): State<Bitmap?> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(initialValue = icons.cachedIcon(app), app, icons, lifecycle) {
        lifecycle.untilOnScreen()
        value = (icons.icon(app) as? DataResult.Ok)?.value
    }
}

/** The main color of the icon of [app], transparent until it is read, or null when it has none or cannot be read. */
@Composable
internal fun appColor(app: App, icons: AppIconSource): Color? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val read by produceState(initialValue = icons.cachedMainColor(app), app, icons, lifecycle) {
        lifecycle.untilOnScreen()
        value = icons.mainColor(app)
    }
    return when (val result = read) {
        null -> Color.Transparent
        is DataResult.Ok -> Color(result.value)
        DataResult.Missing, DataResult.Invalid -> null
    }
}

/** A page that is ready beside the one on screen reads no icon. */
private suspend fun Lifecycle.untilOnScreen() = withStarted {}

/**
 * The app that the action opens, as the shortcut button shows it, or null when it opens none. Reads only what is asked.
 *
 * @param looks null draws every app without its color and its icon.
 */
@Composable
internal fun QuickAction.buttonApp(looks: AppLooks?, withColor: Boolean, withIcon: Boolean): ButtonApp? {
    val app = (this as? QuickAction.OpenApp)?.app ?: return null
    if (looks == null) return ButtonApp(color = null)
    return ButtonApp(
        color = if (withColor) appColor(app, looks.icons) else null,
        icon = if (withIcon) appIcon(app, looks.icons).value else null
    )
}

/** Whether the button shows the color of the app of the tap. */
internal val ButtonStyle.showsAppColor: Boolean
    get() = look == ButtonLook.AsTheme || (look.hasColor && color == ButtonColor.App)
