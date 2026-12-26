package dev.migpbor.breu

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.platform.HomeRole
import dev.migpbor.breu.ui.settings.SettingsScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val homeRole by lazy { HomeRole(this) }
    private val layoutStore by lazy { (application as BreuApplication).layoutStore }
    private val saveScope by lazy { (application as BreuApplication).saveScope }
    private val modules by lazy { (application as BreuApplication).modules }
    private val home = HomeState()
    private var isHomeApp by mutableStateOf(true)

    /** How many changes in a row could not be saved. */
    private var saveFailures by mutableIntStateOf(0)
    private var layoutWasReset by mutableStateOf(false)

    /** Null until the saved layout is read. */
    private var layout by mutableStateOf<Layout?>(null)

    // onResume reads the new state, so the result itself is not needed.
    private val homeRoleRequest = registerForActivityResult(StartActivityForResult()) {}

    // Each module shows by itself what it cannot do without its permissions.
    private val permissionRequest = registerForActivityResult(RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let(home::restore)
        // The theme is in the layout, so nothing is drawn until it is read.
        window.holdFirstFrameUntil { layout != null }
        lifecycleScope.launch {
            // Collects again on every start, because the flow ends when the file cannot be read.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { layoutStore.wasReset.collect { layoutWasReset = it } }
                layoutStore.layout.collect {
                    if (it.theme != layout?.theme) showTheme(it.theme)
                    home.keepPageIn(it)
                    layout = it
                }
            }
        }
        setContent {
            // The settings and edit mode have their own, which come first. Without this one, Android may close the
            // launcher and build it again.
            BackHandler(onBack = home::openFirstPage)
            layout?.let {
                BreuTheme(darkTheme = it.theme == ThemeStyle.Dark) { Launcher(it) }
            }
        }
    }

    @Composable
    private fun Launcher(layout: Layout) {
        when {
            home.settingsOpen -> {
                BackHandler(onBack = home::close)
                SettingsScreen(
                    navigation = layout.navigation,
                    onNavigationChange = { style -> change({ it.copy(navigation = style) }) },
                    theme = layout.theme,
                    onThemeChange = { style -> change({ it.copy(theme = style) }) },
                    saveFailures = saveFailures,
                    layoutWasReset = layoutWasReset,
                    onDismissReset = ::dismissReset,
                    isHomeApp = isHomeApp,
                    onSetAsHomeApp = ::requestHomeRole
                )
            }

            home.editing -> EditScreen(
                layout = layout,
                registry = modules,
                pageId = home.pageId,
                saveFailures = saveFailures,
                layoutWasReset = layoutWasReset,
                onDismissReset = ::dismissReset,
                onChange = ::change,
                onRequestPermissions = { permissionRequest.launch(it.toTypedArray()) },
                onOpenSettings = {
                    saveFailures = 0
                    home.openSettings()
                },
                onClose = home::close
            )

            else -> NavigationHost(
                layout = layout,
                registry = modules,
                pageId = home.pageId,
                onPageChange = { home.pageId = it },
                onEdit = {
                    saveFailures = 0
                    home.edit(layout.pages.getOrNull(layout.indexOfPage(home.pageId))?.id)
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            home.goHome()
            modules.modules.forEach { it.onHome() }
        }
    }

    override fun onResume() {
        super.onResume()
        isHomeApp = homeRole.isHeld()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        home.save(outState)
    }

    private fun change(change: (Layout) -> Layout, onFailed: () -> Unit = {}) {
        saveScope.launch {
            if (layoutStore.update(change)) {
                saveFailures = 0
            } else {
                saveFailures++
                onFailed()
            }
        }
    }

    private fun dismissReset() {
        saveScope.launch { layoutStore.dismissReset() }
    }

    private fun requestHomeRole() {
        try {
            homeRoleRequest.launch(homeRole.requestIntent())
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no screen to choose the Home app", e)
        }
    }
}
