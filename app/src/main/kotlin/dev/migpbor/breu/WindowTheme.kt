package dev.migpbor.breu

import android.graphics.Color
import android.os.Build
import android.view.ViewTreeObserver
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import dev.migpbor.breu.core.module.ThemeStyle

/** Makes what Compose does not draw follow [theme]: the window background, the system bars and the next cold start. */
internal fun ComponentActivity.showTheme(theme: ThemeStyle) {
    val dark = theme == ThemeStyle.Dark
    window.setBackgroundDrawableResource(if (dark) android.R.color.black else R.color.paper)
    val bars =
        if (dark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    // Android draws the start of the app before any of this code runs, and remembers this theme for it. Before
    // Android 12 it always uses the theme in the manifest, which is dark.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        splashScreen.setSplashScreenTheme(if (dark) R.style.Theme_Breu else R.style.Theme_Breu_Light)
    }
}

/** Keeps the starting window of Android on screen until [ready], which is asked again on every frame. */
internal fun Window.holdFirstFrameUntil(ready: () -> Boolean) {
    val view = decorView
    view.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready()) return false
                view.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        }
    )
}
