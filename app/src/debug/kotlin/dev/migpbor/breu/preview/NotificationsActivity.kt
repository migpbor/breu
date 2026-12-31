package dev.migpbor.breu.preview

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.migpbor.breu.BreuApplication
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Turns on the service that reads the notifications, and shows them, while no module does. Open it with
 * `adb shell am start -n dev.migpbor.breu/.preview.NotificationsActivity`. Add `--ez light true` for the light theme.
 */
class NotificationsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = (application as BreuApplication).notificationSource
        val dark = !intent.getBooleanExtra(LIGHT, false)
        val bars =
            if (dark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            // Reads again each time this comes back, also from the screen of Android.
            val now by source.now.collectAsStateWithLifecycle(initialValue = null)
            BreuTheme(darkTheme = dark) {
                NotificationsScreen(
                    now = now,
                    onTurnOn = source::turnOn,
                    onAllow = { source.accessScreen.open(this, ACCESS_REQUEST) },
                    onTurnOff = source::turnOff
                )
            }
        }
    }

    private companion object {
        const val ACCESS_REQUEST = 1
        const val LIGHT = "light"
    }
}
