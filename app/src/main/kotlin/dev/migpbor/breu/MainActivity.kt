package dev.migpbor.breu

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.migpbor.breu.platform.HomeRole
import dev.migpbor.breu.ui.theme.BreuTheme

class MainActivity : ComponentActivity() {
    private val homeRole by lazy { HomeRole(this) }
    private var isHomeApp by mutableStateOf(true)

    // onResume reads the new state, so the result itself is not needed.
    private val homeRoleRequest = registerForActivityResult(StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        setContent {
            BreuTheme {
                HelloScreen(isHomeApp = isHomeApp, onSetAsHomeApp = ::requestHomeRole)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isHomeApp = homeRole.isHeld()
    }

    private fun requestHomeRole() {
        try {
            homeRoleRequest.launch(homeRole.requestIntent())
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no screen to choose the Home app", e)
        }
    }
}
