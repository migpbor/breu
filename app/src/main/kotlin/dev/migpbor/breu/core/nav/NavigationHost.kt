package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LocalSharedSettings
import dev.migpbor.breu.core.module.LocalTimesHome
import dev.migpbor.breu.core.module.MenuItem
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.atFullWidth
import dev.migpbor.breu.core.module.cells
import dev.migpbor.breu.core.module.fit
import dev.migpbor.breu.core.module.hasSettings
import dev.migpbor.breu.data.apps.ButtonSide
import dev.migpbor.breu.data.apps.QuickAction
import dev.migpbor.breu.data.apps.ShortcutButton
import dev.migpbor.breu.data.motion.Motion
import dev.migpbor.breu.ui.settings.label
import dev.migpbor.breu.ui.theme.BreuPageBackground
import dev.migpbor.breu.ui.theme.BreuScreen
import dev.migpbor.breu.ui.theme.BreuTheme
import dev.migpbor.breu.ui.theme.ButtonPlace
import dev.migpbor.breu.ui.theme.PageMargins
import dev.migpbor.breu.ui.theme.buttonPlace
import dev.migpbor.breu.ui.theme.modulesAreSlats
import dev.migpbor.breu.ui.theme.pageMarksAreInTheMiddle

/**
 * Renders [layout] as swipeable pages or as bottom tabs. With motion a page follows the finger that swipes it. Only the
 * modules of what is on screen work.
 *
 * @param pageId the page to show; the start page when it is null or no longer exists.
 * @param onEdit starts editing the page on screen, from the menu that a long press opens. The dots and the tabs have
 * that menu too. The one of a tab is about its page, which opens only to be edited.
 * @param onSetUp starts the setup of a module that asks for it on the page.
 * @param onSetupEntry starts it at an entry that the menu of the module has, or the module itself.
 * @param onOpenScreen opens the screen of a module over the page, for what the module says.
 * @param onSearch opens the search. A swipe up calls it, also on the dots or the tabs, because an app list that fills
 * its page keeps every swipe on it.
 * @param onShow saves that a module is now the visible one of its stack.
 * @param onSettingsChange saves a change that a module of the page makes to its own settings.
 * @param onConfigure opens the settings of a module of the page on screen, from the menu of a long press on it.
 * @param onOpenSettings opens the settings of Breu, from any of those menus.
 * @param onMenuOpen a long press opened one of those menus.
 * @param strip where the finger opens the alphabet index beside the page.
 * @param button the shortcut button at one end of the dots or the tabs. While it is on, their bar shows also for a
 * single screen.
 * @param onAction does what the user chose for the tap or the swipe up on that button.
 * @param onButtonSettings opens the settings of that button, from a long press on it.
 * @param looks where that button gets the icons and the colors of the apps.
 * @param searchPull what a swipe up moves with motion.
 * @param openModules which module the user opened on each screen, for a theme that does not show all of them open.
 */
@Composable
fun NavigationHost(
    layout: Layout,
    registry: ModuleRegistry,
    pageId: String?,
    onPageChange: (String) -> Unit,
    onEdit: () -> Unit,
    onSetUp: (ModuleInstance) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    strip: IndexStrip = IndexStrip.None,
    onShow: (instanceId: String) -> Unit = {},
    onSettingsChange: (instanceId: String, change: (ModuleSettings) -> ModuleSettings) -> Unit = { _, _ -> },
    onConfigure: (instanceId: String) -> Unit = {},
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit = { _, _ -> },
    onOpenScreen: (ModuleInstance, about: String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    onMenuOpen: () -> Unit = {},
    button: ShortcutButton = ShortcutButton(),
    onAction: (QuickAction) -> Unit = {},
    onButtonSettings: () -> Unit = {},
    openModules: OpenModules = remember { OpenModules() },
    searchPull: SearchPull? = null,
    looks: AppLooks? = null
) {
    // Which screen is open of a page that needs more than one.
    var partOf by rememberSaveable { mutableStateOf<String?>(null) }
    var part by rememberSaveable { mutableIntStateOf(0) }
    val savedState = rememberSaveableStateHolder()
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnConfigure by rememberUpdatedState(onConfigure)
    val currentOnSetupEntry by rememberUpdatedState(onSetupEntry)
    val currentOnSettingsChange by rememberUpdatedState(onSettingsChange)
    val currentOnShow by rememberUpdatedState(onShow)
    val stacks = remember { Stacks(onShow = { currentOnShow(it) }) }
    val buttonTouch = remember { ButtonTouch() }
    val buttonPull = rememberButtonPull()
    val swipeable = layout.navigation == NavigationStyle.Pages

    BreuScreen(modifier.fillMaxSize()) {
        PressMenuHost(onEdit, onOpenSettings, onMenuOpen) { menus ->
            val editItem = remember { MenuItem(R.string.edit_page) { currentOnEdit() } }
            val pageMenu = remember(menus) { menus.menu { listOf(editItem) } }
            val menuOf = remember(menus, registry) {
                { instance: ModuleInstance ->
                    val configure = MenuItem(R.string.settings_of_module) { currentOnConfigure(instance.id) }
                    val module = registry.find(instance.moduleId)
                    val entries = module?.setup?.entries.orEmpty().map { entry ->
                        MenuItem(entry.label) { currentOnSetupEntry(instance, entry) }
                    }
                    val configurable = module?.hasSettings == true
                    menus.menu { (if (configurable) listOf(editItem, configure) else listOf(editItem)) + entries }
                }
            }
            val changeOf = remember {
                { instance: ModuleInstance ->
                    { change: (ModuleSettings) -> ModuleSettings -> currentOnSettingsChange(instance.id, change) }
                }
            }
            // Without the keyboard, which must not change the grid. The page itself keeps what is typed above it.
            BoxWithConstraints(
                modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            ) {
                val barHeight = barHeight(layout.navigation, button.sizeOnPage)
                val rows = LocalDensity.current.readableRows(
                    maxHeight - barHeight,
                    BreuTheme.spacing
                )
                // Every slat has the full width.
                val halves = !modulesAreSlats && LocalDensity.current.halvesAreReadable(
                    pageWidth(maxWidth, strip),
                    BreuTheme.spacing
                )
                val screens = remember(layout, registry, rows, halves) { layout.screens(registry, rows, halves) }
                val first = screens.indexOfFirst { it.pageIndex == layout.indexOfPage(pageId) }
                val parts = screens.count { it.pageIndex == layout.indexOfPage(pageId) }
                val current = if (partOf == pageId) first + part.coerceIn(0, maxOf(parts - 1, 0)) else first
                val slide = rememberPageSlide(current)
                val goTo = { index: Int ->
                    screens.getOrNull(index)?.let {
                        partOf = it.page.id
                        part = it.part
                        onPageChange(it.page.id)
                    } ?: Unit
                }
                val follows = if (LocalMotion.current == Motion.None) {
                    null
                } else {
                    FollowsFinger(
                        sideways = { slide.follow(it, screens.size) },
                        up = { searchPull?.follow(it) },
                        button = { if (button.swipeUp.doesSomething) buttonPull.follow(it) },
                        letGo = {
                            slide.letGo()
                            searchPull?.letGo()
                            buttonPull.letGo()
                        }
                    )
                }
                var bar by remember { mutableIntStateOf(0) }
                val search = CustomAccessibilityAction(stringResource(R.string.search_apps)) {
                    onSearch()
                    true
                }
                val turn = { step: Int ->
                    if (current + step in screens.indices) {
                        if (follows != null) slide.turnTo(current + step)
                        goTo(current + step)
                    }
                }
                Column(
                    Modifier.pageGestures(
                        stacks = stacks,
                        button = buttonTouch,
                        onSwipe = if (swipeable) turn else null,
                        onSwipeUp = {
                            if (follows != null) searchPull?.open()
                            onSearch()
                        },
                        onButtonSwipeUp = { onAction(button.swipeUp) },
                        follows = follows
                    )
                ) {
                    SlidingPages(
                        screens = screens,
                        current = current,
                        slide = slide,
                        reachable = swipeable,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { screen ->
                        savedState.SaveableStateProvider(screen.id) {
                            // Each page has its own, which comes and goes with it.
                            BreuPageBackground {
                                CompositionLocalProvider(
                                    LocalSharedSettings provides layout.shared,
                                    LocalTimesHome provides openModules.resets
                                ) {
                                    PageContent(
                                        cells = screen.cells,
                                        rows = rows,
                                        spaceBelow = { bar },
                                        stacks = stacks,
                                        onSetUp = onSetUp,
                                        menuOf = menuOf,
                                        changeOf = changeOf,
                                        modifier =
                                            Modifier
                                                .fillMaxSize()
                                                .opensMenu { pageMenu }
                                                .semantics { customActions = listOf(search) },
                                        roomOnLeft = strip.left,
                                        opened = openModules.on(screen.id),
                                        onOpen = { openModules.open(screen.id, it) },
                                        onSetupEntry = onSetupEntry,
                                        onOpenScreen = onOpenScreen,
                                        spaces = layout.spaces
                                    )
                                }
                            }
                        }
                    }
                    val hasButton = button.side != ButtonSide.Off
                    if (screens.size > 1 || hasButton) {
                        val place = if (hasButton) buttonPlace(button.style, button.tap.label()) else null
                        val room = marksRoom(this@BoxWithConstraints.maxWidth, button.side, place)
                        Box(Modifier.fillMaxWidth().onSizeChanged { bar = it.height }) {
                            when {
                                // Only the button. The page has the same menu for screen readers.
                                screens.size <= 1 -> Spacer(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(barHeight)
                                        .clearAndSetSemantics {}
                                        .opensMenu { pageMenu }
                                )

                                swipeable -> PageDots(
                                    count = screens.size,
                                    current = current,
                                    onSelect = goTo,
                                    search = search,
                                    modifier = Modifier.opensMenu { pageMenu },
                                    left = room.left,
                                    right = room.right,
                                    atLeft = button.side == ButtonSide.Center,
                                    height = barHeight
                                )

                                else -> TabBar(
                                    screens = screens,
                                    current = current,
                                    onSelect = goTo,
                                    search = search,
                                    onLongPress = { tab ->
                                        val edit = MenuItem(R.string.edit_page) {
                                            goTo(tab)
                                            onEdit()
                                        }
                                        menus.menu { listOf(edit) }.open()
                                    },
                                    modifier = Modifier.absolutePadding(
                                        left = if (button.side == ButtonSide.Left) room.left else 0.dp,
                                        right = if (hasButton && button.side != ButtonSide.Left) room.right else 0.dp
                                    ),
                                    height = if (hasButton) barHeight else 0.dp
                                )
                            }
                            if (place != null) {
                                val (alignment, sides) = when (button.side) {
                                    ButtonSide.Left -> AbsoluteAlignment.BottomLeft to PageMargins(place.fromSide, 0.dp)
                                    ButtonSide.Center -> Alignment.BottomCenter to PageMargins(0.dp, 0.dp)
                                    else -> AbsoluteAlignment.BottomRight to PageMargins(0.dp, place.fromSide)
                                }
                                ActionButton(
                                    button = button,
                                    place = place,
                                    touch = buttonTouch,
                                    looks = looks,
                                    swiped = { buttonPull.value },
                                    onAction = onAction,
                                    onLongPress = onButtonSettings,
                                    modifier =
                                        Modifier
                                            .align(alignment)
                                            .absolutePadding(sides.left, 0.dp, sides.right, spaceBelowButton())
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * What stays free at both sides of the marks of the pages, or of the tabs, in a bar of this [width].
 *
 * @param button where the shortcut button is, or null while it is off.
 */
@Composable
private fun marksRoom(width: Dp, side: ButtonSide, button: ButtonPlace?): PageMargins {
    val page = BreuTheme.margins
    val gap = BreuTheme.themeSpacing.small
    if (button == null) return PageMargins(page.right, page.right)
    val taken = maxOf(button.fromSide + button.size.width + gap, page.right)
    return when {
        side == ButtonSide.Center -> PageMargins(page.left, width / 2 + button.size.width / 2 + gap)

        // The same at both ends, so that they stay in the middle of the screen.
        pageMarksAreInTheMiddle -> PageMargins(taken, taken)

        side == ButtonSide.Left -> PageMargins(taken, page.right)

        else -> PageMargins(page.left, taken)
    }
}

/** What is on screen at once: a whole page, or a [part] of one that has too many modules for this screen. */
internal data class Screen(val page: Page, val pageIndex: Int, val part: Int, val cells: List<GridCell>) {
    val id = "${page.id}/$part"
}

/**
 * The screens of every page, with at most [rows] rows each. Without [halves], every module has the full width. Nothing
 * of this is saved.
 */
internal fun Layout.screens(registry: ModuleRegistry, rows: Int, halves: Boolean): List<Screen> =
    pages.flatMapIndexed { index, page ->
        registry.cells(page).map { if (halves) it else it.atFullWidth() }.fit(rows).ifEmpty { listOf(emptyList()) }
            .mapIndexed { part, cells -> Screen(page, index, part, cells) }
    }
