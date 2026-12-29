package dev.migpbor.breu

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutEditor
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.isDefault
import dev.migpbor.breu.core.module.restoringDefault
import dev.migpbor.breu.core.module.showing
import dev.migpbor.breu.core.module.undoingRestore
import dev.migpbor.breu.core.nav.LauncherScreen
import dev.migpbor.breu.core.nav.LauncherScreens
import dev.migpbor.breu.core.nav.LocalMotion
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.core.nav.PressMenuHost
import dev.migpbor.breu.core.nav.rememberSearchPull
import dev.migpbor.breu.core.setup.SetupScreen
import dev.migpbor.breu.core.setup.SetupState
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.data.tips.Gesture
import dev.migpbor.breu.modules.apps.ActionPicker
import dev.migpbor.breu.modules.apps.AppListLook
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.LocalAppListLook
import dev.migpbor.breu.platform.HomeRole
import dev.migpbor.breu.ui.settings.ButtonSettingsScreen
import dev.migpbor.breu.ui.settings.SettingsScreen
import dev.migpbor.breu.ui.settings.ThemeScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.themeWithId
import kotlinx.coroutines.launch

open class MainActivity : ComponentActivity() {
    /** Shown instead of the chosen theme. Only the previews of the debug builds have one. */
    protected open val previewTheme: Theme? = null

    private val homeRole by lazy { HomeRole(this) }
    private val layoutStore by lazy { (application as BreuApplication).layoutStore }
    private val saveScope by lazy { (application as BreuApplication).saveScope }
    private val modules by lazy { (application as BreuApplication).modules }
    private val editor by lazy { LayoutEditor(layoutStore, modules) }
    private val search by lazy { (application as BreuApplication).appSearch }
    private val appPicker by lazy { (application as BreuApplication).appPicker }
    private val index by lazy { (application as BreuApplication).alphabetIndex }
    private val suggestedApps by lazy { (application as BreuApplication).suggestedAppsSource }
    private val tips by lazy { (application as BreuApplication).gestureTipsSource }
    private val webSearch by lazy { (application as BreuApplication).webSearchSource }
    private val apps by lazy { (application as BreuApplication).appsSource }
    private val buttonSource by lazy { (application as BreuApplication).shortcutButtonSource }
    private val motionSource by lazy { (application as BreuApplication).motionSource }
    private val openModules by lazy { (application as BreuApplication).openModules }
    private val setup by lazy {
        SetupState(modules, saveScope, openScreen = { it.open(this, SETUP_REQUEST) }, change = ::save)
    }
    private val home = HomeState()
    private var isHomeApp by mutableStateOf(true)

    /** How many changes in a row could not be saved. */
    private var saveFailures by mutableIntStateOf(0)
    private var layoutWasReset by mutableStateOf(false)

    private var suggestsApps by mutableStateOf(true)
    private var searchesWeb by mutableStateOf(false)
    private var canSearchWeb by mutableStateOf(true)

    private var motionRemoved by mutableStateOf(false)

    /** Null until it is read, and nothing moves before that. */
    private var chosenMotion by mutableStateOf<Motion?>(null)
    private val motion
        get() = chosenMotion.takeUnless { motionRemoved } ?: Motion.None

    /** Null until it is read. */
    private var button by mutableStateOf<ShortcutButton?>(null)

    /** Null until the saved layout is read. */
    private var layout by mutableStateOf<Layout?>(null)

    // onResume reads the new state, so the result itself is not needed.
    private val homeRoleRequest = registerForActivityResult(StartActivityForResult()) {}

    // Each module shows by itself what it cannot do without its permissions.
    private val permissionRequest = registerForActivityResult(RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let(home::restore)
        if (savedInstanceState == null) openModules.reset()
        savedInstanceState?.getString(SETUP_KEY)?.let(setup::restore)
        // With a saved state, a setup may be open or its answer may be on its way to the file.
        if (savedInstanceState == null) saveScope.launch { editor.freeLeftovers() }
        // The theme is in the layout, so nothing is drawn until it is read. The button must not come after the page.
        window.holdFirstFrameUntil { layout != null && button != null }
        lifecycleScope.launch {
            // Collects again on every start, because the flow ends when the file cannot be read.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { layoutStore.wasReset.collect { layoutWasReset = it } }
                launch { suggestedApps.enabled.collect { suggestsApps = it } }
                launch { webSearch.enabled.collect { searchesWeb = it } }
                launch { webSearch.available.collect { canSearchWeb = it } }
                launch { motionSource.chosen.collect { chosenMotion = it } }
                launch { motionSource.removedByAndroid.collect { motionRemoved = it } }
                launch { buttonSource.button.collect { button = it } }
                layoutStore.layout.collect {
                    if (it.theme != layout?.theme) showTheme(it.theme)
                    home.keepPageIn(it)
                    // Without the letters there is nothing to show about them.
                    if (it.index == IndexEdge.Off) tips.done(Gesture.Index)
                    layout = it
                }
            }
        }
        setContent {
            // The settings, the search and edit mode have their own, which come first. Without this one, Android may close the
            // launcher and build it again.
            BackHandler(onBack = home::openStartPage)
            layout?.let {
                BreuTheme(
                    darkTheme = it.theme == ThemeStyle.Dark,
                    theme = remember(it.themeId) { previewTheme ?: themeWithId(it.themeId) },
                    appMarker = AppMarkerChoice.chosenIn(it)
                ) {
                    CompositionLocalProvider(
                        LocalMotion provides motion,
                        LocalAppListLook provides AppListLook.of(it)
                    ) {
                        Launcher(it)
                    }
                }
            }
        }
    }

    @Composable
    private fun Launcher(layout: Layout) {
        // Closing the search or the alphabet index returns to the page as it was. Going back from a setup returns to the same module's
        // settings, but edit mode always starts on the page.
        val states = rememberSaveableStateHolder()
        if (!home.editing) SideEffect { states.removeState(EDIT_MODE_KEY) }
        if (!home.settingsOpen) SideEffect { states.removeState(SETTINGS_KEY) }
        val inSetup = setup.moduleIn(layout)
        val current = when {
            inSetup != null -> LauncherScreen.Setup(inSetup)
            home.buttonSettingsOpen -> LauncherScreen.ButtonSettings
            home.themesOpen -> LauncherScreen.Themes
            home.settingsOpen -> LauncherScreen.Settings
            home.editing -> LauncherScreen.Edit
            home.searchOpen -> LauncherScreen.Search
            else -> LauncherScreen.Pages(home.indexOpen)
        }
        val pull = rememberSearchPull(isOpen = home.searchOpen)
        LauncherScreens(current, pull) { screen ->
            when (screen) {
                is LauncherScreen.Setup -> SetupScreen(screen.placed, setup, saveFailures)

                LauncherScreen.ButtonSettings -> {
                    BackHandler(onBack = home::closeButtonSettings)
                    ButtonSettingsScreen(
                        button = button ?: ShortcutButton(),
                        onSideChange = { side -> saveChoice { buttonSource.setSide(side) } },
                        onActionChange = { gesture, action ->
                            saveChoice { buttonSource.setAction(gesture, action) }
                        },
                        saveFailures = saveFailures
                    ) { gesture, action, onChoose -> ActionPicker(appPicker, gesture, action, onChoose) }
                }

                LauncherScreen.Themes -> {
                    BackHandler(onBack = home::closeThemes)
                    ThemeScreen(
                        themeId = layout.themeId,
                        onThemeChange = { id -> change({ it.copy(themeId = id) }) },
                        style = layout.theme,
                        onStyleChange = { style -> change({ it.copy(theme = style) }) },
                        saveFailures = saveFailures
                    )
                }

                // Keeps its place while the settings of the button or the themes are over it.
                LauncherScreen.Settings -> states.SaveableStateProvider(SETTINGS_KEY) {
                    BackHandler(onBack = home::close)
                    SettingsScreen(
                        navigation = layout.navigation,
                        onNavigationChange = { style -> change({ it.copy(navigation = style) }) },
                        themeId = layout.themeId,
                        style = layout.theme,
                        onOpenThemes = ::openThemes,
                        motion = chosenMotion ?: Motion.Subtle,
                        motionRemoved = motionRemoved,
                        onMotionChange = { motion -> saveChoice { motionSource.choose(motion) } },
                        index = layout.index,
                        onIndexChange = { edge -> change({ it.copy(index = edge) }) },
                        saveFailures = saveFailures,
                        layoutWasReset = layoutWasReset,
                        onDismissReset = ::dismissReset,
                        isHomeApp = isHomeApp,
                        onSetAsHomeApp = ::requestHomeRole,
                        suggestsApps = suggestsApps,
                        onSuggestAppsChange = { on -> saveChoice { suggestedApps.setEnabled(on) } },
                        searchesWeb = searchesWeb,
                        canSearchWeb = canSearchWeb,
                        onSearchWebChange = { on -> saveChoice { webSearch.setEnabled(on) } },
                        onOpenSearch = home::openSearch,
                        onOpenButtonSettings = ::openButtonSettings,
                        isDefaultLayout = layout.isDefault(),
                        onRestoreLayout = { change(Layout::restoringDefault) },
                        canUndoRestore = layout.previous != null,
                        onUndoRestore = { change(Layout::undoingRestore) }
                    )
                }

                LauncherScreen.Edit -> states.SaveableStateProvider(EDIT_MODE_KEY) {
                    EditScreen(
                        layout = layout,
                        registry = modules,
                        pageId = home.pageId,
                        saveFailures = saveFailures,
                        layoutWasReset = layoutWasReset,
                        onDismissReset = ::dismissReset,
                        onChange = ::change,
                        onRequestPermissions = { permissionRequest.launch(it.toTypedArray()) },
                        onSetUp = { startSetup(it) },
                        onSetupEntry = { instance, entry -> startSetup(instance, entry.draft) },
                        onOpenSettings = ::openSettings,
                        onClose = home::close,
                        openModuleId = home.editedModuleId,
                        hasButton = (button ?: ShortcutButton()).side != ButtonSide.Off
                    )
                }

                LauncherScreen.Search -> {
                    if (home.searchOpen) SearchBackHandler()
                    PressMenuHost(onEditPage = { edit(layout) }, onOpenSettings = ::openSettings) {
                        search.Screen(
                            style = AppStyle.chosenIn(layout),
                            onClose = ::closeSearch,
                            onOpenSettings = ::openSettings,
                            typing = home.searchOpen
                        )
                    }
                }

                is LauncherScreen.Pages -> {
                    if (screen.indexOpen) BackHandler(onBack = home::close)
                    PressMenuHost(onEditPage = { edit(layout) }, onOpenSettings = ::openSettings) {
                        index.Around(
                            edge = layout.index,
                            navigation = layout.navigation,
                            style = AppStyle.chosenIn(layout),
                            open = screen.indexOpen,
                            onOpen = {
                                home.openIndex()
                                tips.done(Gesture.Index)
                            }
                        ) { strip ->
                            states.SaveableStateProvider(PAGES_KEY) {
                                NavigationHost(
                                    layout = layout,
                                    registry = modules,
                                    pageId = home.pageId,
                                    onPageChange = { home.pageId = it },
                                    onEdit = { edit(layout) },
                                    onSetUp = { startSetup(it) },
                                    onSearch = {
                                        home.openSearch()
                                        tips.done(Gesture.Search)
                                    },
                                    strip = strip,
                                    onShow = { id -> change({ it.showing(id) }) },
                                    onSettingsChange = { id, new -> change({ it.configuring(id, new) }) },
                                    onConfigure = { id -> edit(layout, moduleId = id) },
                                    onSetupEntry = { instance, entry -> startSetup(instance, entry.draft) },
                                    onOpenSettings = ::openSettings,
                                    onMenuOpen = { tips.done(Gesture.LongPress) },
                                    button = button ?: ShortcutButton(),
                                    onAction = ::run,
                                    onButtonSettings = ::openButtonSettings,
                                    openModules = openModules,
                                    searchPull = pull
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** One Back closes the search. Before Android 13, the first one only hides the keyboard while it is open. */
    @Composable
    private fun SearchBackHandler() {
        BackHandler(onBack = ::closeSearch)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            DisposableEffect(Unit) {
                val callback = OnBackInvokedCallback(::closeSearch)
                // Comes before the one of the keyboard.
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                    callback
                )
                onDispose { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            setup.cancel()
            closeSearch()
            home.goHome()
            openModules.reset()
        }
    }

    override fun onResume() {
        super.onResume()
        isHomeApp = homeRole.isHeld()
    }

    /**
     * An app opened from the search or the alphabet index, or anything else that covers Breu, closes them. Turning the
     * phone does not.
     */
    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        closeSearch()
        if (home.indexOpen) home.close()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        home.save(outState)
        outState.putString(SETUP_KEY, setup.save())
    }

    // The newer way to get a result takes only intents, and the system starts some setup screens by itself.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SETUP_REQUEST) {
            setup.onScreenClosed(ScreenResult(accepted = resultCode == RESULT_OK, uri = data?.dataString))
        }
    }

    private fun change(change: (Layout) -> Layout, onFailed: () -> Unit = {}) =
        save(change) { saved -> if (!saved) onFailed() }

    private fun save(change: (Layout) -> Layout, onEnd: (saved: Boolean) -> Unit) {
        saveScope.launch {
            val added = editor.update(change)
            if (added != null) saveFailures = 0 else saveFailures++
            onEnd(added != null)
            added?.forEach { startSetupOfNew(it) }
        }
    }

    private fun startSetup(instance: ModuleInstance, draft: ModuleSettings = ModuleSettings()) {
        saveFailures = 0
        setup.start(instance, draft)
    }

    /** Does nothing if the user has already left edit mode. */
    private suspend fun startSetupOfNew(placed: PlacedModule) {
        if (placed.module.setup?.startsWhenAdded() == true && home.editing) startSetup(placed.instance)
    }

    private fun edit(layout: Layout, moduleId: String? = null) {
        saveFailures = 0
        closeSearch()
        home.edit(layout.pages.getOrNull(layout.indexOfPage(home.pageId))?.id, moduleId)
    }

    private fun openSettings() {
        saveFailures = 0
        closeSearch()
        home.openSettings()
    }

    private fun openButtonSettings() {
        saveFailures = 0
        home.openButtonSettings()
    }

    private fun openThemes() {
        saveFailures = 0
        home.openThemes()
    }

    /** Does what the user chose for a gesture. */
    private fun run(action: QuickAction) {
        when (action) {
            QuickAction.Nothing -> Unit
            QuickAction.Search -> home.openSearch()
            QuickAction.Settings -> openSettings()
            is QuickAction.OpenApp -> action.app?.let(apps::open)
        }
    }

    private fun closeSearch() {
        if (home.searchOpen) home.close()
        search.clear()
    }

    /** For the choices that are not in the layout. [save] returns false when it fails. */
    private fun saveChoice(save: suspend () -> Boolean) {
        saveScope.launch { if (save()) saveFailures = 0 else saveFailures++ }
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

    private companion object {
        const val SETUP_KEY = "setup"
        const val EDIT_MODE_KEY = "editing"
        const val PAGES_KEY = "pages"
        const val SETTINGS_KEY = "settings"

        /** Below the codes that the registered requests above use. */
        const val SETUP_REQUEST = 1
    }
}
