package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.Shrink
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.deletingPage
import dev.migpbor.breu.core.module.lacksRoomFor
import dev.migpbor.breu.core.module.pageOf
import dev.migpbor.breu.core.module.placing
import dev.migpbor.breu.core.module.placingOnNewPage
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.core.module.reorderingPages
import dev.migpbor.breu.core.module.rowsMissing
import dev.migpbor.breu.core.module.shrinks
import dev.migpbor.breu.core.module.subjectOf
import dev.migpbor.breu.core.nav.savedGrid
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame

/**
 * Changes the modules of one page, and the list of pages. Every change is saved at once.
 *
 * @param pageId the page to edit; the first one when it is null or no longer exists.
 * @param saveFailures how many changes in a row could not be saved. One line says so while there are any.
 * @param layoutWasReset shows one line about it until the user taps it.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 * @param onRequestPermissions asks for what a module needs, right after the user adds it.
 * @param onSetUp starts a module's setup again, from its settings.
 */
@Composable
fun EditScreen(
    layout: Layout,
    registry: ModuleRegistry,
    pageId: String?,
    saveFailures: Int,
    layoutWasReset: Boolean,
    onDismissReset: () -> Unit,
    onChange: (change: (Layout) -> Layout, onFailed: () -> Unit) -> Unit,
    onRequestPermissions: (Set<String>) -> Unit,
    onSetUp: (ModuleInstance) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val index = layout.indexOfPage(pageId)
    val page = layout.pages.getOrNull(index) ?: return
    val modules = registry.resolve(page)
    var adding by rememberSaveable { mutableStateOf(false) }
    var configuredId by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingPage by rememberSaveable { mutableStateOf(false) }
    var pagesOpen by rememberSaveable { mutableStateOf(false) }
    var renamedId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletedId by rememberSaveable { mutableStateOf<String?>(null) }
    val renamed = layout.pages.withIndex().find { it.value.id == renamedId }
    val deleted = layout.pages.withIndex().find { it.value.id == deletedId }
    val configured = modules.find { it.instance.id == configuredId }
    var resizing by rememberSaveable { mutableStateOf(false) }
    var resizedId by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable(stateSaver = PendingPlacement.Saver) { mutableStateOf<PendingPlacement?>(null) }
    val save = { placement: Placement, change: (Layout) -> Layout, onFailed: () -> Unit ->
        onChange(change, onFailed)
        val permissions = (placement as? Placement.Add)?.let { registry.find(it.moduleId)?.permissions }.orEmpty()
        if (permissions.isNotEmpty()) onRequestPermissions(permissions)
    }
    // A module never pushes others out of its page nor makes them smaller by itself: the user chooses.
    val place = { placement: Placement, onFailed: () -> Unit ->
        if (layout.lacksRoomFor(placement, registry)) {
            pending = PendingPlacement(placement)
        } else {
            save(placement, { it.placing(placement, registry) }, onFailed)
        }
    }

    ScreenFrame(saveFailures, modifier) {
        val waiting = pending
        when {
            waiting != null -> {
                BackHandler { pending = null }
                NoRoom(
                    layout = layout,
                    registry = registry,
                    pending = waiting,
                    onShrink = { shrink ->
                        val next = waiting + shrink
                        val page = next.applyTo(layout, registry).pageOf(layout.subjectOf(next.placement))
                        if (page != null && registry.rowsMissing(page) > 0) {
                            pending = next
                        } else {
                            pending = null
                            save(next.placement, { next.applyTo(it, registry) }, {})
                        }
                    },
                    onNewPage = {
                        pending = null
                        resizing = false
                        save(waiting.placement, { it.placingOnNewPage(waiting.placement, registry) }, {})
                    },
                    onCancel = { pending = null }
                )
            }

            resizing && modules.isNotEmpty() -> {
                BackHandler { resizing = false }
                ResizeScreen(
                    layout = layout,
                    page = page,
                    registry = registry,
                    selectedId = resizedId,
                    onSelect = { resizedId = it },
                    onResize = { id, size, onFailed -> place(Placement.Resize(id, size), onFailed) },
                    onDone = { resizing = false }
                )
            }

            adding -> {
                BackHandler { adding = false }
                EditColumn(screenId = "add") {
                    AddModuleList(registry.modules) { module ->
                        adding = false
                        place(Placement.Add(module.id, page.id)) {}
                    }
                }
            }

            configured != null && choosingPage -> {
                BackHandler { choosingPage = false }
                EditColumn(screenId = "move") {
                    PageChoice(configured.module, layout.pages, currentPageId = page.id) { targetId ->
                        choosingPage = false
                        configuredId = null
                        place(Placement.Move(configured.instance.id, targetId)) {}
                    }
                }
            }

            configured != null -> {
                BackHandler { configuredId = null }
                EditColumn(screenId = "configure") {
                    ModuleSettingsForm(
                        placed = configured,
                        onSetUp = { onSetUp(configured.instance) },
                        onResize = {
                            resizedId = configured.instance.id
                            resizing = true
                        },
                        onMove = if (layout.pages.size > 1) ({ choosingPage = true }) else null,
                        onChange = { change -> onChange({ it.configuring(configured.instance.id, change) }, {}) }
                    )
                }
            }

            renamed != null -> {
                BackHandler { renamedId = null }
                EditColumn(screenId = "rename") {
                    PageNameForm(
                        page = renamed.value,
                        index = renamed.index,
                        onRename = { name -> onChange({ it.renaming(renamed.value.id, name) }, {}) },
                        onDone = { renamedId = null }
                    )
                }
            }

            deleted != null -> {
                BackHandler { deletedId = null }
                EditColumn(screenId = "delete") {
                    DeletePageQuestion(
                        page = deleted.value,
                        index = deleted.index,
                        unknownModules = deleted.value.modules.count { registry.find(it.moduleId) == null },
                        onDelete = {
                            deletedId = null
                            onChange({ it.deletingPage(deleted.value.id) }, {})
                        },
                        onCancel = { deletedId = null }
                    )
                }
            }

            pagesOpen -> {
                BackHandler { pagesOpen = false }
                EditColumn(screenId = "pages") {
                    PageList(
                        layout = layout,
                        onReorder = { ids, onFailed -> onChange({ it.reorderingPages(ids) }, onFailed) },
                        onRename = { renamedId = it },
                        onDelete = { page ->
                            if (page.modules.isEmpty()) {
                                onChange({ it.deletingPage(page.id) }, {})
                            } else {
                                deletedId = page.id
                            }
                        },
                        onAdd = { onChange({ it.addingPage() }, {}) },
                        onDone = { pagesOpen = false }
                    )
                }
            }

            else -> {
                BackHandler(onBack = onClose)
                EditColumn(screenId = "page") {
                    PageEditor(
                        layout = layout,
                        pageIndex = index,
                        modules = modules,
                        layoutWasReset = layoutWasReset,
                        onDismissReset = onDismissReset,
                        onChange = onChange,
                        onPlace = place,
                        onResize = {
                            resizedId = null
                            resizing = true
                        },
                        onAdd = { adding = true },
                        onConfigure = { configuredId = it },
                        onOpenPages = { pagesOpen = true },
                        onOpenSettings = onOpenSettings,
                        onClose = onClose
                    )
                }
            }
        }
    }
}

@Composable
private fun NoRoom(
    layout: Layout,
    registry: ModuleRegistry,
    pending: PendingPlacement,
    onShrink: (Shrink) -> Unit,
    onNewPage: () -> Unit,
    onCancel: () -> Unit
) = BoxWithConstraints {
    val grid = savedGrid(maxWidth, maxHeight, layout.navigation.takeIf { layout.pages.size > 1 }, layout.index)
    val density = LocalDensity.current
    val subject = layout.subjectOf(pending.placement)
    val page = pending.applyTo(layout, registry).pageOf(subject) ?: return@BoxWithConstraints
    val module = registry.resolve(page).find { it.instance.id == subject }?.module ?: return@BoxWithConstraints
    val shrinks = remember(page, grid, density) {
        registry.shrinks(page, subject, minimumRows = { grid.minimumRows(it, density) })
    }
    EditColumn(screenId = "no_room") {
        NoRoomQuestion(
            name = stringResource(module.name),
            missing = registry.rowsMissing(page),
            shrinks = shrinks,
            onShrink = onShrink,
            onNewPage = onNewPage,
            onCancel = onCancel
        )
    }
}

/** Each screen scrolls on its own. */
@Composable
private fun EditColumn(screenId: String, content: @Composable ColumnScope.() -> Unit) = key(screenId) {
    ScreenColumn(content)
}
