package dev.migpbor.breu.core.nav

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.LocalEditPage
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.NavigationStyle

/**
 * Renders [layout] as swipeable pages or as bottom tabs. Only the current page is composed, and it replaces the
 * previous one at once, as on an e-ink screen.
 *
 * @param pageId the page to show; the first one when it is null or no longer exists.
 * @param onEdit starts editing the page on screen. A long press on the dots or on a tab also calls it, because a page
 * full of apps has no free space: a long press on an app pins it.
 * @param onSetUp starts the setup of a module that asks for it on the page.
 */
@Composable
fun NavigationHost(
    layout: Layout,
    registry: ModuleRegistry,
    pageId: String?,
    onPageChange: (String) -> Unit,
    onEdit: () -> Unit,
    onSetUp: (ModuleInstance) -> Unit,
    modifier: Modifier = Modifier
) {
    val pages = layout.pages
    val current = layout.indexOfPage(pageId)
    val goTo = { index: Int -> pages.getOrNull(index)?.let { onPageChange(it.id) } ?: Unit }
    val savedState = rememberSaveableStateHolder()
    val currentOnEdit by rememberUpdatedState(onEdit)
    // Always the same one, because a new one would draw every module again.
    val editPage = remember { { currentOnEdit() } }
    val swipeable = layout.navigation == NavigationStyle.Pages

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.safeDrawingPadding()) {
            pages.getOrNull(current)?.let { page ->
                savedState.SaveableStateProvider(page.id) {
                    CompositionLocalProvider(LocalEditPage provides editPage) {
                        PageContent(
                            modules = registry.resolve(page),
                            onSetUp = onSetUp,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .then(if (swipeable) Modifier.pageSwipe { goTo(current + it) } else Modifier)
                                    .longPress(stringResource(R.string.edit_page), onEdit)
                        )
                    }
                }
            }
            if (pages.size > 1) {
                when (layout.navigation) {
                    NavigationStyle.Pages -> PageDots(
                        count = pages.size,
                        current = current,
                        onSelect = goTo,
                        modifier = Modifier.longPress(stringResource(R.string.edit_page), onEdit)
                    )

                    NavigationStyle.Tabs -> TabBar(
                        pages = pages,
                        current = current,
                        onSelect = goTo,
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
