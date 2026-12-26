package dev.migpbor.breu

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.platform.HomeRole
import dev.migpbor.breu.ui.settings.SettingsScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val homeRole by lazy { HomeRole(this) }
    private val layoutStore by lazy { (application as BreuApplication).layoutStore }
    private val modules by lazy { (application as BreuApplication).modules }
    private val home = HomeState()
    private var isHomeApp by mutableStateOf(true)
    private var saveFailed by mutableStateOf(false)

    /** Null until the saved layout is read. */
    private var layout by mutableStateOf<Layout?>(null)

    // onResume reads the new state, so the result itself is not needed.
    private val homeRoleRequest = registerForActivityResult(StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let(home::restore)
        val darkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBars, navigationBarStyle = darkBars)
        lifecycleScope.launch {
            // Collects again on every start, because the flow ends when the file cannot be read.
            repeatOnLifecycle(Lifecycle.State.STARTED) { layoutStore.layout.collect { layout = it } }
        }
        setContent {
            BreuTheme { layout?.let { Launcher(it) } }
        }
    }

    @Composable
    private fun Launcher(layout: Layout) {
        if (home.settingsOpen) {
            BackHandler { home.settingsOpen = false }
            SettingsScreen(
                navigation = layout.navigation,
                onNavigationChange = ::changeNavigation,
                saveFailed = saveFailed,
                isHomeApp = isHomeApp,
                onSetAsHomeApp = ::requestHomeRole
            )
        } else {
            NavigationHost(
                layout = layout,
                registry = modules,
                pageId = home.pageId,
                onPageChange = { home.pageId = it },
                onOpenSettings = {
                    saveFailed = false
                    home.settingsOpen = true
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) home.goHome()
    }

    override fun onResume() {
        super.onResume()
        isHomeApp = homeRole.isHeld()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        home.save(outState)
    }

    private fun changeNavigation(style: NavigationStyle) {
        lifecycleScope.launch { saveFailed = !layoutStore.update { it.copy(navigation = style) } }
    }

    private fun requestHomeRole() {
        try {
            homeRoleRequest.launch(homeRole.requestIntent())
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no screen to choose the Home app", e)
        }
    }
}
