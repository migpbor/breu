package dev.migpbor.breu.preview

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** Open with `adb shell am start -n dev.migpbor.breu/.preview.ThemePreviewActivity`. */
class ThemePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        setContent {
            ThemePreviewScreen(
                onOpenOneAtATime = { startActivity(Intent(this, OneOpenActivity::class.java)) },
                onOpenReticula = { startActivity(Intent(this, ReticulaActivity::class.java)) },
                onOpenPersiana = { startActivity(Intent(this, PersianaActivity::class.java)) }
            )
        }
    }
}
