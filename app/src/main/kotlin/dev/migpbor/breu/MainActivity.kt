package dev.migpbor.breu

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.migpbor.breu.core.edit.EditScreen
import dev.migpbor.breu.core.edit.PagesScreen
import dev.migpbor.breu.core.module.IndexEdge
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LayoutEditor
import dev.migpbor.breu.core.module.LocalChangeSettings
import dev.migpbor.breu.core.module.LocalSharedSettings
import dev.migpbor.breu.core.module.ModuleIds
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.ScreenResult
import dev.migpbor.breu.core.module.ThemeStyle
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.endingRemoval
import dev.migpbor.breu.core.module.isDefault
import dev.migpbor.breu.core.module.removingModule
import dev.migpbor.breu.core.module.removingPage
import dev.migpbor.breu.core.module.restoringDefault
import dev.migpbor.breu.core.module.showing
import dev.migpbor.breu.core.module.undoingRemoval
import dev.migpbor.breu.core.module.undoingRestore
import dev.migpbor.breu.core.nav.AppLooks
import dev.migpbor.breu.core.nav.LauncherScreen
import dev.migpbor.breu.core.nav.LauncherScreens
import dev.migpbor.breu.core.nav.LocalMotion
import dev.migpbor.breu.core.nav.ModuleScreenHost
import dev.migpbor.breu.core.nav.NavigationHost
import dev.migpbor.breu.core.nav.OpenModuleScreen
import dev.migpbor.breu.core.nav.PressMenuHost
import dev.migpbor.breu.core.nav.SettingsPage
import dev.migpbor.breu.core.nav.UndoHost
import dev.migpbor.breu.core.nav.rememberSearchPull
import dev.migpbor.breu.core.setup.SetupScreen
import dev.migpbor.breu.core.setup.SetupState
import dev.migpbor.breu.data.DataResult
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.export.ExportSource
import dev.migpbor.breu.data.export.ImportSource
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.data.themes.SavedTheme
import dev.migpbor.breu.data.tips.Gesture
import dev.migpbor.breu.modules.apps.ActionPicker
import dev.migpbor.breu.modules.apps.AppListLook
import dev.migpbor.breu.modules.apps.AppMarkerChoice
import dev.migpbor.breu.modules.apps.AppStyle
import dev.migpbor.breu.modules.apps.AppStyleChoices
import dev.migpbor.breu.modules.apps.AppsScreen
import dev.migpbor.breu.modules.apps.ColorChoices
import dev.migpbor.breu.modules.apps.FocusScreen
import dev.migpbor.breu.modules.apps.LocalAppListLook
import dev.migpbor.breu.modules.apps.PauseScreen
import dev.migpbor.breu.modules.apps.SearchChoices
import dev.migpbor.breu.modules.apps.markerColors
import dev.migpbor.breu.platform.HomeRole
import dev.migpbor.breu.ui.settings.AppearanceScreen
import dev.migpbor.breu.ui.settings.ButtonSettingsScreen
import dev.migpbor.breu.ui.settings.FirstRunScreen
import dev.migpbor.breu.ui.settings.HelpScreen
import dev.migpbor.breu.ui.settings.PositionScreen
import dev.migpbor.breu.ui.settings.RestoreScreen
import dev.migpbor.breu.ui.settings.SettingsScreen
import dev.migpbor.breu.ui.settings.ThemeScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.DefaultTheme
import dev.migpbor.breu.ui.theme.Theme
import dev.migpbor.breu.ui.theme.copyNamed
import dev.migpbor.breu.ui.theme.isBuiltIn
import dev.migpbor.breu.ui.theme.shown
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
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
    private val icons by lazy { (application as BreuApplication).appIconSource }
    private val favorites by lazy { (application as BreuApplication).favoritesSource }
    private val focus by lazy { (application as BreuApplication).focusSource }
    private val appPause by lazy { (application as BreuApplication).appPause }
    private val focusGroups by lazy { (application as BreuApplication).focusGroups }
    private val foldersSource by lazy { (application as BreuApplication).foldersSource }
    private val motionSource by lazy { (application as BreuApplication).motionSource }
    private val themes by lazy { (application as BreuApplication).themesSource }
    private val customThemes by lazy { (application as BreuApplication).customThemes }
    private val undoOffers by lazy { (application as BreuApplication).undoOffers }
    private val exportState by lazy { (application as BreuApplication).exportState }
    private val importState by lazy { (application as BreuApplication).importState }
    private val firstRun by lazy { (application as BreuApplication).firstRunSource }
    private val openModules by lazy { (application as BreuApplication).openModules }
    private val setup by lazy {
        SetupState(
            modules,
            saveScope,
            openScreen = { it.open(this, SETUP_REQUEST) },
            change = ::save,
            permissions = (application as BreuApplication).permissionSource,
            wasRefusedOnce = ::shouldShowRequestPermissionRationale
        )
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

    /** Its size below the pages, or null while it is not there. */
    private val buttonSize
        get() = button?.sizeOnPage

    /** A reminder was tapped, and the page with the tasks waits for the layout. */
    private var tasksAsked = false

    /** Null until the saved layout is read. */
    private var layout by mutableStateOf<Layout?>(null)

    /** The one that [layout] names, or the default one when it cannot be drawn. Always set together with it. */
    private var theme by mutableStateOf(DefaultTheme)

    // onResume reads the new state, so the result itself is not needed.
    private val homeRoleRequest = registerForActivityResult(StartActivityForResult()) {}

    // Each module shows by itself what it cannot do without its permissions.
    private val permissionRequest = registerForActivityResult(RequestMultiplePermissions()) {}

    private val exportRequest =
        registerForActivityResult(CreateDocument(ExportSource.FILE_TYPE)) { exportState.onChosen(it) }

    private val importRequest = registerForActivityResult(OpenDocument()) { importState.onChosen(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let(home::restore)
        if (savedInstanceState == null) openModules.reset()
        // Android starts Breu from the recent apps with the same intent again.
        val isFromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        tasksAsked = savedInstanceState == null && !isFromRecents && intent.asksForTasks()
        savedInstanceState?.getString(SETUP_KEY)?.let(setup::restore)
        // With a saved state, a setup may be open or its answer may be on its way to the file.
        val oldRemovalEnds = (application as BreuApplication).oldRemovalEnds
        if (savedInstanceState == null) {
            saveScope.launch {
                oldRemovalEnds.join()
                editor.freeLeftovers()
            }
        }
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
                layoutStore.layout.flatMapLatest { saved ->
                    themes.shown(saved.themeId).map { saved to it }
                }.collect { (it, itsTheme) ->
                    // Before the layout is shown, so that no page comes before the setup of a new install.
                    if (layoutStore.wasReset.value) firstRun.finish() else firstRun.load()
                    if (it.theme != layout?.theme) showTheme(it.theme)
                    if (tasksAsked) showTasks(it)
                    home.keepPageIn(it)
                    // Without the letters there is nothing to show about them.
                    if (it.index == IndexEdge.Off) tips.done(Gesture.Index)
                    theme = itsTheme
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
                    theme = previewTheme ?: theme,
                    appMarker = AppMarkerChoice.chosenIn(it),
                    coversInDots = it.coversInDots,
                    textSize = it.textSize
                ) {
                    CompositionLocalProvider(
                        LocalMotion provides motion,
                        LocalAppListLook provides AppListLook.of(it)
                    ) {
                        UndoHost(undoOffers) { Launcher(it) }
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
        // What was typed there goes with it. Not when the launcher is only rebuilt, which must bring it back.
        if (home.moduleScreen == null) SideEffect { states.removeState(MODULE_SCREEN_KEY) }
        SideEffect { (SettingsPage.entries - home.settings).forEach { states.removeState(it) } }
        val inSetup = setup.moduleIn(layout)
        val ofModule = home.moduleScreen?.let { screenOf(it, layout) }
        // Also while Breu is stopped, so that a pause that ended then is not drawn when it comes back.
        val paused by appPause.waiting.collectAsState()
        val firstRunStep by firstRun.step.collectAsState()
        val current = when {
            firstRunStep != null -> LauncherScreen.FirstRun(checkNotNull(firstRunStep))

            // Over the place where the user opened the app.
            paused != null -> LauncherScreen.Pause(checkNotNull(paused), home.indexOpen)

            inSetup != null -> LauncherScreen.Setup(inSetup)

            // Over the settings when it was opened from them.
            home.searchOpen -> LauncherScreen.Search

            home.settingsOpen -> LauncherScreen.Settings(home.settings.last())

            home.editing -> LauncherScreen.Edit

            ofModule != null -> ofModule

            else -> LauncherScreen.Pages(home.indexOpen)
        }
        val pull = rememberSearchPull(isOpen = home.searchOpen)
        LauncherScreens(current, pull) { screen ->
            when (screen) {
                is LauncherScreen.Setup -> SetupScreen(screen.placed, setup, saveFailures)

                is LauncherScreen.FirstRun -> FirstRunScreen(
                    step = screen.step,
                    layout = layout,
                    onChange = { change(it) },
                    appStyles = { AppStyleChoices(layout, modules, { change(it) }, textBeside = it) },
                    colors = { ColorChoices(layout, modules, { change(it) }, textBeside = it) },
                    onGoTo = { step -> saveChoice { firstRun.goTo(step) } },
                    onFinish = { saveChoice { firstRun.finish() } },
                    saveFailures = saveFailures
                )

                // Keeps its place while another one that was opened from it is over it.
                is LauncherScreen.Settings -> states.SaveableStateProvider(screen.page) {
                    SettingsOf(screen.page, layout)
                }

                LauncherScreen.Edit -> states.SaveableStateProvider(EDIT_MODE_KEY) {
                    Editor(
                        layout = layout,
                        pageId = home.pageId,
                        back = stringResource(R.string.back),
                        onOpenPages = { openSettings(SettingsPage.Pages) },
                        onOpenSettings = { openSettings() },
                        onClose = home::close,
                        openModuleId = home.editedModuleId
                    )
                }

                is LauncherScreen.Pause ->
                    PauseScreen(screen.paused, onOpen = appPause::open, onClose = appPause::giveUp)

                is LauncherScreen.Module -> ScreenOfModule(screen, layout, states)

                LauncherScreen.Search -> {
                    if (home.searchOpen && paused == null) SearchBackHandler()
                    PressMenuHost(onEditPage = { edit(layout) }, onOpenSettings = { openSettings() }) {
                        search.Screen(
                            style = AppStyle.chosenIn(layout),
                            onClose = ::leaveSearch,
                            onOpenSettings = { openSettings() },
                            typing = home.searchOpen && paused == null
                        )
                    }
                }

                is LauncherScreen.Pages -> {
                    if (screen.indexOpen) BackHandler(onBack = home::close)
                    PressMenuHost(onEditPage = { edit(layout) }, onOpenSettings = { openSettings() }) {
                        index.Around(
                            edge = layout.index,
                            navigation = layout.navigation,
                            style = AppStyle.chosenIn(layout),
                            open = screen.indexOpen,
                            onOpen = {
                                home.openIndex()
                                tips.done(Gesture.Index)
                            },
                            button = buttonSize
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
                                    onOpenScreen = ::openModuleScreen,
                                    onOpenSettings = { openSettings() },
                                    onMenuOpen = { tips.done(Gesture.LongPress) },
                                    button = button ?: ShortcutButton(),
                                    onAction = ::run,
                                    onButtonSettings = { openSettings(SettingsPage.Button) },
                                    openModules = openModules,
                                    searchPull = pull,
                                    looks = appLooks(layout)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** Null when this version of the module has no screen, as after an update that took it away. */
    private fun screenOf(open: OpenModuleScreen, layout: Layout): LauncherScreen.Module? =
        layout.instances.find { it.id == open.instanceId }?.let(modules::place)
            ?.takeIf { it.module.screen != null }
            ?.let { LauncherScreen.Module(it, open.about) }

    @Composable
    private fun ScreenOfModule(screen: LauncherScreen.Module, layout: Layout, states: SaveableStateHolder) {
        val (placed, about) = screen
        val id = placed.instance.id
        states.SaveableStateProvider(MODULE_SCREEN_KEY) {
            CompositionLocalProvider(
                LocalSharedSettings provides layout.shared,
                LocalChangeSettings provides remember(id) { { new -> change({ it.configuring(id, new) }) } }
            ) {
                ModuleScreenHost(placed, about, saveFailures, onClose = home::close)
            }
        }
    }

    /** The apps outside a module, in color only when their markers are. */
    @Composable
    private fun appLooks(layout: Layout): AppLooks {
        val colorPolicy = AppStyle.chosenIn(layout).markerColors
        return remember(colorPolicy) { AppLooks(icons, colorPolicy) }
    }

    /** The editor of a page, from the page itself or from the settings, which are then its way back. */
    @Composable
    private fun Editor(
        layout: Layout,
        pageId: String?,
        back: String,
        onClose: () -> Unit,
        onOpenPages: (() -> Unit)? = null,
        onOpenSettings: (() -> Unit)? = null,
        openModuleId: String? = null
    ) = EditScreen(
        layout = layout,
        registry = modules,
        pageId = pageId,
        saveFailures = saveFailures,
        layoutWasReset = layoutWasReset,
        onDismissReset = ::dismissReset,
        onChange = ::change,
        onRemoveModule = ::removeModule,
        onRequestPermissions = { permissionRequest.launch(it.toTypedArray()) },
        onSetUp = { startSetup(it) },
        onSetupEntry = { instance, entry -> startSetup(instance, entry.draft) },
        back = back,
        onEditPage = ::editFromPages,
        onOpenPages = onOpenPages,
        onOpenSettings = onOpenSettings,
        onClose = onClose,
        openModuleId = openModuleId,
        button = buttonSize
    )

    /** The screens of the settings of Breu. Each one has its own way back. */
    @Composable
    private fun SettingsOf(page: SettingsPage, layout: Layout) {
        val leave = home::leaveSettingsPage
        // Edit mode and the shortcut button also lead to one of them.
        val fromHome = SettingsPage.Home in home.settings
        when (page) {
            SettingsPage.Home -> {
                val folders by foldersSource.chosen.collectAsStateWithLifecycle(initialValue = null)
                SettingsScreen(
                    layout = layout,
                    registry = modules,
                    button = button,
                    folders = folders,
                    saveFailures = saveFailures,
                    layoutWasReset = layoutWasReset,
                    onDismissReset = ::dismissReset,
                    isHomeApp = isHomeApp,
                    onSetAsHomeApp = ::requestHomeRole,
                    onOpen = ::openInSettings,
                    onOpenFolders = { startSharedSetup(ModuleIds.CURRENT_BOOK) },
                    onOpenTasks = { startSharedSetup(ModuleIds.TASKS) },
                    onClose = leave,
                    theme = theme
                )
            }

            SettingsPage.Pages -> PagesScreen(
                layout = layout,
                registry = modules,
                back = stringResource(if (fromHome) R.string.settings else R.string.edit_page),
                openPageId = home.openPageId,
                onOpenPage = { home.openPageId = it },
                saveFailures = saveFailures,
                onChange = ::change,
                onDeletePage = ::deletePage,
                onEditPage = ::editFromPages,
                onClose = leave
            )

            // Nothing of one page stays when another one takes its place.
            SettingsPage.EditPage -> key(home.pageInEditor) {
                Editor(
                    layout = layout,
                    pageId = home.pageInEditor,
                    back = stringResource(if (home.openPageId == null) R.string.pages else R.string.page),
                    onClose = leave
                )
            }

            SettingsPage.Appearance -> AppearanceScreen(
                layout = layout,
                registry = modules,
                motion = chosenMotion ?: Motion.Subtle,
                motionRemoved = motionRemoved,
                onMotionChange = { motion -> saveChoice { motionSource.choose(motion) } },
                onOpenThemes = { openInSettings(SettingsPage.Themes) },
                onOpenPosition = { openInSettings(SettingsPage.PositionAndSpace) },
                onChange = ::change,
                saveFailures = saveFailures,
                onClose = leave,
                theme = theme
            )

            SettingsPage.Themes -> ThemeScreen(
                themeId = layout.themeId,
                onThemeChange = { id -> change({ it.copy(themeId = id) }) },
                // Until they are read, the one in use is known.
                customThemes = customThemes.value()
                    ?: listOf(theme).filterNot { it.isBuiltIn }.map { SavedTheme(it.id, DataResult.Ok(it)) },
                onCopy = { original, name -> saveChoice { themes.save(original.copyNamed(name)) } },
                onRename = { id, name -> saveChoice { themes.change(id) { it.copy(name = name) } } },
                onDelete = ::deleteTheme,
                coversInDots = layout.coversInDots,
                onCoversInDotsChange = { inDots -> change({ it.copy(coversInDots = inDots) }) },
                style = layout.theme,
                onStyleChange = { style -> change({ it.copy(theme = style) }) },
                saveFailures = saveFailures,
                onClose = leave
            )

            SettingsPage.PositionAndSpace -> PositionScreen(
                layout = layout,
                registry = modules,
                button = buttonSize,
                onChange = { change(it) },
                saveFailures = saveFailures,
                onClose = leave
            )

            SettingsPage.Apps -> AppsScreen(
                layout = layout,
                favorites = favorites,
                search = SearchChoices(suggestsApps, searchesWeb, canSearchWeb),
                onChange = { change(it) },
                onOpenFavorites = { startSharedSetup(ModuleIds.FAVORITES) },
                onSuggestAppsChange = { on -> saveChoice { suggestedApps.setEnabled(on) } },
                onSearchWebChange = { on -> saveChoice { webSearch.setEnabled(on) } },
                onOpenSearch = home::openSearch,
                saveFailures = saveFailures,
                onClose = leave
            )

            SettingsPage.Focus -> FocusScreen(
                groups = focusGroups.value(),
                picker = appPicker,
                onMark = { app, group -> saveChoice { focus.mark(app, group) } },
                onPauseChange = { pause -> saveChoice { focus.choosePause(pause) } },
                saveFailures = saveFailures,
                onClose = leave
            )

            SettingsPage.Button -> ButtonSettingsScreen(
                button = button ?: ShortcutButton(),
                onSideChange = { side -> saveChoice { buttonSource.setSide(side) } },
                onActionChange = { gesture, action -> saveChoice { buttonSource.setAction(gesture, action) } },
                onStyleChange = { change -> saveChoice { buttonSource.setStyle(change) } },
                looks = appLooks(layout),
                saveFailures = saveFailures,
                // A long press on the button opens them from the page.
                back = stringResource(if (fromHome) R.string.settings else R.string.back),
                onClose = leave
            ) { gesture, action, onChoose -> ActionPicker(appPicker, gesture, action, onChoose) }

            SettingsPage.Restore -> {
                DisposableEffect(Unit) {
                    onDispose {
                        if (!isChangingConfigurations) {
                            exportState.forget()
                            importState.forget()
                        }
                    }
                }
                RestoreScreen(
                    isDefaultLayout = layout.isDefault(),
                    onRestoreLayout = { replacePages(Layout::restoringDefault) },
                    canUndoRestore = layout.previous != null,
                    onUndoRestore = { replacePages(Layout::undoingRestore) },
                    exported = exportState.result,
                    onExport = { if (!importState.isReplacing) exportState.start(::chooseExportFile) },
                    imported = importState.result,
                    onImport = { if (!exportState.isSaving) importState.start(::chooseImportFile) },
                    fileToImport = importState.asked?.contents,
                    onConfirmImport = { replaceAll(importState::confirm) },
                    onCancelImport = importState::giveUp,
                    canUndoImport = layout.imported != null,
                    onUndoImport = { if (!exportState.isSaving) replaceAll(importState::undo) },
                    saveFailures = saveFailures,
                    onClose = {
                        exportState.cancelCheck()
                        importState.cancelReading()
                        leave()
                    }
                )
            }

            SettingsPage.Help -> HelpScreen(layout.navigation, layout.index, onClose = leave)
        }
    }

    /** One Back closes the search. Before Android 13, the first one only hides the keyboard while it is open. */
    @Composable
    private fun SearchBackHandler() {
        BackHandler(onBack = ::leaveSearch)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            DisposableEffect(Unit) {
                val callback = OnBackInvokedCallback(::leaveSearch)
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
        if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.asksForTasks()) {
            appPause.giveUp()
            setup.cancel()
            closeSearch()
            home.goHome()
            openModules.reset()
        }
        if (intent.asksForTasks()) {
            tasksAsked = true
            layout?.let(::showTasks)
        }
    }

    /** Stays on the start page when no page has them any more. */
    private fun showTasks(layout: Layout) {
        tasksAsked = false
        home.pageId = layout.pageWith(ModuleIds.TASKS)?.id
    }

    override fun onStart() {
        super.onStart()
        (application as BreuApplication).reminderSource.follow()
    }

    override fun onResume() {
        super.onResume()
        isHomeApp = homeRole.isHeld()
    }

    /** Home and turning the screen off end the pause of an app. Turning the phone does not. */
    override fun onPause() {
        super.onPause()
        if (!isChangingConfigurations) appPause.giveUp()
        exportState.cancelCheck()
        importState.cancelReading()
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

    // A question of a setup is one of its system screens, so it has the same code and goes on after a restart.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // Without results, something else ended the question before the user answered.
        if (requestCode == SETUP_REQUEST) setup.onQuestionClosed(wasAnswered = grantResults.isNotEmpty())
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

    private fun removeModule(instanceId: String, name: String) =
        remove(R.string.module_removed, name) { layout, key -> layout.removingModule(instanceId, key) }

    private fun deletePage(pageId: String) =
        remove(R.string.page_deleted) { layout, key -> layout.removingPage(pageId, key) }

    /** Saves [change] with a new key, and offers to undo it. The cleanup waits until the time to undo has passed. */
    private fun remove(@StringRes text: Int, name: String? = null, change: (Layout, key: String) -> Layout) {
        val key = UUID.randomUUID().toString()
        val removed = CompletableDeferred<Boolean>()
        var found = false
        save({ layout -> change(layout, key).also { found = it.removed?.key == key } }) { saved ->
            removed.complete(saved && found)
            if (saved && found) endRemovalLater(key)
        }
        undoOffers.offer(text, removed::await, name) { change({ it.undoingRemoval(key, modules) }) }
    }

    /** Also when Breu was left. If Android stops the app before that, the next start does it. */
    private fun endRemovalLater(key: String) {
        saveScope.launch {
            delay(undoOffers.millis)
            editor.update { it.endingRemoval(key) }
        }
    }

    /** What was removed has no page to come back to any more. */
    private fun replacePages(change: (Layout) -> Layout) {
        undoOffers.end()
        change(change, onFailed = {})
    }

    /** As in [replacePages], also for what was removed from the favorites. */
    private fun replaceAll(replace: () -> Unit) {
        undoOffers.end()
        replace()
    }

    private fun startSetup(instance: ModuleInstance, draft: ModuleSettings = ModuleSettings()) {
        saveFailures = 0
        setup.start(instance, draft)
    }

    /** Does nothing if the user has already left the editor. */
    private suspend fun startSetupOfNew(placed: PlacedModule) {
        if (placed.module.setup?.startsWhenAdded() == true && home.editorOpen) startSetup(placed.instance)
    }

    private fun edit(layout: Layout, moduleId: String? = null) {
        saveFailures = 0
        closeSearch()
        home.edit(layout.pages.getOrNull(layout.indexOfPage(home.pageId))?.id, moduleId)
    }

    /** From the page or from edit mode, which leaving them returns to. */
    private fun openSettings(page: SettingsPage = SettingsPage.Home) {
        saveFailures = 0
        if (home.searchOpen) closeSearch()
        home.openSettings(page)
    }

    private fun openModuleScreen(instance: ModuleInstance, about: String) {
        saveFailures = 0
        home.openModuleScreen(instance, about)
    }

    private fun editFromPages(pageId: String) {
        saveFailures = 0
        home.editFromPages(pageId)
    }

    private fun openInSettings(page: SettingsPage) {
        saveFailures = 0
        home.openInSettings(page)
    }

    /** For a choice that is of no module alone, so there may be none of them on the pages. */
    private fun startSharedSetup(moduleId: String) {
        saveFailures = 0
        setup.startShared(moduleId)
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

    /** Back to where the search was opened from. */
    private fun leaveSearch() {
        home.leaveSearch()
        search.clear()
    }

    /** Also closes what is below it. */
    private fun closeSearch() {
        if (home.searchOpen) home.close()
        search.clear()
    }

    /** The default theme takes its place first, so that no failure leaves the pages with a theme that is gone. */
    private fun deleteTheme(id: String) = saveChoice {
        val left = editor.update { if (it.themeId == id) it.copy(themeId = DefaultTheme.id) else it }
        left != null && themes.delete(id)
    }

    /** For the choices that are not in the layout. [save] returns false when it fails. */
    private fun saveChoice(save: suspend () -> Boolean) {
        saveScope.launch { if (save()) saveFailures = 0 else saveFailures++ }
    }

    private fun dismissReset() {
        saveScope.launch { layoutStore.dismissReset() }
    }

    /** False when the phone has nothing to choose a place with. */
    private fun chooseExportFile(): Boolean = try {
        exportRequest.launch(ExportSource.fileName(LocalDate.now()))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("Breu", "This device has no screen to choose where a file goes", e)
        false
    }

    /** False when the phone has nothing to choose a file with. */
    private fun chooseImportFile(): Boolean = try {
        importRequest.launch(ImportSource.FileTypes)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("Breu", "This device has no screen to choose a file", e)
        false
    }

    private fun requestHomeRole() {
        try {
            homeRoleRequest.launch(homeRole.requestIntent())
        } catch (e: ActivityNotFoundException) {
            Log.w("Breu", "This device has no screen to choose the Home app", e)
        }
    }

    companion object {
        /** Opens Breu on the page with the tasks. */
        fun openingTasks(context: Context): Intent {
            // As the Home button does when Breu is the Home app: Android would start a second Breu for any other intent.
            val intent = if (HomeRole(context).isHeld()) {
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName)
            } else {
                Intent(context, MainActivity::class.java)
            }
            return intent.putExtra(OPEN_TASKS_KEY, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        private fun Intent.asksForTasks() = getBooleanExtra(OPEN_TASKS_KEY, false)

        private const val OPEN_TASKS_KEY = "open_tasks"
        private const val SETUP_KEY = "setup"
        private const val EDIT_MODE_KEY = "editing"
        private const val PAGES_KEY = "pages"
        private const val MODULE_SCREEN_KEY = "module_screen"

        /** Below the codes that the registered requests above use. */
        private const val SETUP_REQUEST = 1
    }
}
