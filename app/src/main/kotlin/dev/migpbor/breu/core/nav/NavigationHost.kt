package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LocalEditPage
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.NavigationStyle
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.atFullWidth
import dev.migpbor.breu.core.module.cells
import dev.migpbor.breu.core.module.fit

/**
 * Renders [layout] as swipeable pages or as bottom tabs. Only the current page is composed, and it replaces the
 * previous one at once, as on an e-ink screen.
 *
 * @param pageId the page to show; the first one when it is null or no longer exists.
 * @param onEdit starts editing the page on screen. A long press on the dots or on a tab also calls it, because a page
 * full of apps has no free space: a long press on an app pins it.
 * @param onSetUp starts the setup of a module that asks for it on the page.
 * @param onSearch opens the search. A swipe up calls it, also on the dots or the tabs, because an app list that fills
 * its page keeps every swipe on it.
 * @param onShow saves that a module is now the visible one of its stack.
 * @param strip the room to leave for the alphabet index beside the page.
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
    onShow: (instanceId: String) -> Unit = {}
) {
    // Which screen is open of a page that needs more than one.
    var partOf by rememberSaveable { mutableStateOf<String?>(null) }
    var part by rememberSaveable { mutableIntStateOf(0) }
    val savedState = rememberSaveableStateHolder()
    val currentOnEdit by rememberUpdatedState(onEdit)
    // Always the same one, because a new one would draw every module again.
    val editPage = remember { { currentOnEdit() } }
    val currentOnShow by rememberUpdatedState(onShow)
    val stacks = remember { Stacks(onShow = { currentOnShow(it) }) }
    val swipeable = layout.navigation == NavigationStyle.Pages

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Without the keyboard, which must not change the grid. The page itself keeps what is typed above it.
        BoxWithConstraints(
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
        ) {
            val rows = LocalDensity.current.readableRows(maxHeight - barHeight(layout.navigation))
            val halves = LocalDensity.current.halvesAreReadable(maxWidth - strip.left - strip.right)
            val screens = remember(layout, registry, rows, halves) { layout.screens(registry, rows, halves) }
            val first = screens.indexOfFirst { it.pageIndex == layout.indexOfPage(pageId) }
            val parts = screens.count { it.pageIndex == layout.indexOfPage(pageId) }
            val current = if (partOf == pageId) first + part.coerceIn(0, maxOf(parts - 1, 0)) else first
            val goTo = { index: Int ->
                screens.getOrNull(index)?.let {
                    partOf = it.page.id
                    part = it.part
                    onPageChange(it.page.id)
                } ?: Unit
            }
            var bar by remember { mutableIntStateOf(0) }
            val search = CustomAccessibilityAction(stringResource(R.string.search_apps)) {
                onSearch()
                true
            }
            Column(
                Modifier.pageGestures(
                    stacks = stacks,
                    onSwipe = if (swipeable) ({ goTo(current + it) }) else null,
                    onSwipeUp = onSearch
                )
            ) {
                screens.getOrNull(current)?.let { screen ->
                    savedState.SaveableStateProvider("${screen.page.id}/${screen.part}") {
                        CompositionLocalProvider(LocalEditPage provides editPage) {
                            PageContent(
                                cells = screen.cells,
                                rows = rows,
                                spaceBelow = { bar },
                                stacks = stacks,
                                onSetUp = onSetUp,
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .longPress(stringResource(R.string.edit_page), onEdit)
                                        .semantics { customActions = listOf(search) }
                                        .absolutePadding(left = strip.left, right = strip.right)
                            )
                        }
                    }
                }
                if (screens.size > 1) {
                    Box(Modifier.onSizeChanged { bar = it.height }) {
                        when (layout.navigation) {
                            NavigationStyle.Pages -> PageDots(
                                count = screens.size,
                                current = current,
                                onSelect = goTo,
                                search = search,
                                modifier = Modifier.longPress(stringResource(R.string.edit_page), onEdit)
                            )

                            NavigationStyle.Tabs -> TabBar(
                                screens = screens,
                                current = current,
                                onSelect = goTo,
                                search = search,
                                onLongPress = {
                                    goTo(it)
                                    onEdit()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** What is on screen at once: a whole page, or a [part] of one that has too many modules for this screen. */
internal data class Screen(val page: Page, val pageIndex: Int, val part: Int, val cells: List<GridCell>)

/**
 * The screens of every page, with at most [rows] rows each. Without [halves], every module has the full width. Nothing
 * of this is saved.
 */
internal fun Layout.screens(registry: ModuleRegistry, rows: Int, halves: Boolean): List<Screen> =
    pages.flatMapIndexed { index, page ->
        registry.cells(page).map { if (halves) it else it.atFullWidth() }.fit(rows).ifEmpty { listOf(emptyList()) }
            .mapIndexed { part, cells -> Screen(page, index, part, cells) }
    }

/** A long press that no module took. */
@Composable
private fun Modifier.longPress(label: String, action: () -> Unit): Modifier {
    val currentAction by rememberUpdatedState(action)
    return pointerInput(Unit) { detectTapGestures(onLongPress = { currentAction() }) }
        .semantics {
            onLongClick(label) {
                currentAction()
                true
            }
        }
}
