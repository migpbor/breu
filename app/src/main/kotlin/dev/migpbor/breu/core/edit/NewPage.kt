package dev.migpbor.breu.core.edit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.addingPage

/** A page that is being saved. [id] is known before the page is in the layout. */
private class PageToOpen {
    @Volatile
    var id: String? = null
}

/**
 * What every "New page" does: it adds an empty page at the end and then opens it. A second tap waits for the first one.
 * The page still stays when the user leaves the screen or Breu before it is saved, but nothing opens any more.
 *
 * @param onOpen gets the id of the page once it is in [layout].
 */
@Composable
internal fun rememberNewPage(
    layout: Layout,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onOpen: (pageId: String) -> Unit
): () -> Unit {
    var waiting by remember { mutableStateOf<PageToOpen?>(null) }
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(layout, waiting) {
        val id = waiting?.id
        if (id != null && layout.pages.any { it.id == id }) {
            waiting = null
            currentOnOpen(id)
        }
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { waiting = null } }
    return remember {
        {
            if (waiting == null) {
                val page = PageToOpen()
                waiting = page
                currentOnChange({ saved -> saved.addingPage().also { page.id = it.pages.last().id } }) {
                    if (waiting === page) waiting = null
                }
            }
        }
    }
}
