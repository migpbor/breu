package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import dev.migpbor.breu.core.module.GridCell
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.ModuleWidth
import dev.migpbor.breu.core.module.Page
import dev.migpbor.breu.core.module.PlacedModule
import dev.migpbor.breu.core.module.Placement
import dev.migpbor.breu.core.module.STACK_MODULES
import dev.migpbor.breu.core.module.SetupEntry
import dev.migpbor.breu.core.module.Shrink
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.cells
import dev.migpbor.breu.core.module.configuration
import dev.migpbor.breu.core.module.deletingPage
import dev.migpbor.breu.core.module.lacksRoomFor
import dev.migpbor.breu.core.module.pageOf
import dev.migpbor.breu.core.module.placeOf
import dev.migpbor.breu.core.module.places
import dev.migpbor.breu.core.module.placing
import dev.migpbor.breu.core.module.placingOnNewPage
import dev.migpbor.breu.core.module.removing
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.core.module.reorderingPages
import dev.migpbor.breu.core.module.reorderingStack
import dev.migpbor.breu.core.module.rowsMissing
import dev.migpbor.breu.core.module.showing
import dev.migpbor.breu.core.module.shrinks
import dev.migpbor.breu.core.module.startingAt
import dev.migpbor.breu.core.module.subjectOf
import dev.migpbor.breu.core.nav.drawnGrid
import dev.migpbor.breu.core.nav.halvesAreReadable
import dev.migpbor.breu.core.nav.label
import dev.migpbor.breu.core.nav.savedGrid
import dev.migpbor.breu.core.nav.screens
import dev.migpbor.breu.ui.settings.ScreenColumn
import dev.migpbor.breu.ui.settings.ScreenFrame
import dev.migpbor.breu.ui.theme.BreuTheme

/**
 * Changes the modules of one page, and the list of pages. Every change is saved at once.
 *
 * @param pageId the page to edit; the first one when it is null or no longer exists.
 * @param saveFailures how many changes in a row could not be saved. One line says so while there are any.
 * @param layoutWasReset shows one line about it until the user taps it.
 * @param onChange saves a change to the layout, and calls the second argument if it could not be saved.
 * @param onRequestPermissions asks for what a module needs, right after the user adds it.
 * @param onSetUp starts a module's setup again, from its settings.
 * @param onSetupEntry starts it at an entry that the row of the module has.
 * @param hasButton whether the shortcut button is below the page, also when there is only one.
 * @param openModuleId starts on the settings of this module instead of the page. Back then closes edit mode.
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
    modifier: Modifier = Modifier,
    onSetupEntry: (ModuleInstance, SetupEntry) -> Unit = { _, _ -> },
    openModuleId: String? = null,
    hasButton: Boolean = false
) {
    val index = layout.indexOfPage(pageId)
    val page = layout.pages.getOrNull(index) ?: return
    val cells = remember(page, registry) { registry.cells(page) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var configuredId by rememberSaveable { mutableStateOf(openModuleId) }
    // Whether the settings of the module were opened from the page and not from here.
    var cameFromPage by rememberSaveable { mutableStateOf(openModuleId != null) }
    val configure = { instanceId: String ->
        cameFromPage = false
        configuredId = instanceId
    }
    var choosingPage by rememberSaveable { mutableStateOf(false) }
    var pagesOpen by rememberSaveable { mutableStateOf(false) }
    var renamedId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletedId by rememberSaveable { mutableStateOf<String?>(null) }
    val renamed = layout.pages.withIndex().find { it.value.id == renamedId }
    val deleted = layout.pages.withIndex().find { it.value.id == deletedId }
    // Kept by the id of the stack, because its modules can change places and leave.
    var stackId by rememberSaveable { mutableStateOf<String?>(null) }
    // The module whose place gets one more.
    var stackingOnto by rememberSaveable { mutableStateOf<String?>(null) }
    val configured = cells.flatMap { it.modules }.find { it.instance.id == configuredId }
    val stack = cells.find { it.isStack && it.stackId == stackId }
    // Once one module is left, there is no stack, and a later one can get the same id.
    if (stack == null) SideEffect { stackId = null }
    val stackTarget = cells.find { cell -> stackingOnto?.let { it in cell } == true }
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

    val resize = { instanceId: String ->
        resizedId = instanceId
        resizing = true
    }
    // The place that goes to another page.
    val moving = stack ?: cells.find { cell -> configured != null && configured.instance.id in cell }

    ScreenFrame(saveFailures, modifier) { screen ->
        val waiting = pending
        when {
            waiting != null -> {
                BackHandler { pending = null }
                NoRoom(
                    layout = layout,
                    registry = registry,
                    screen = screen,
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

            resizing && cells.isNotEmpty() -> {
                BackHandler { resizing = false }
                ResizeScreen(
                    layout = layout,
                    page = page,
                    registry = registry,
                    screen = screen,
                    selectedId = resizedId,
                    onSelect = { resizedId = it },
                    onResize = { id, size, onFailed -> place(Placement.Resize(id, size), onFailed) },
                    onDone = { resizing = false }
                )
            }

            adding -> {
                BackHandler { adding = false }
                EditColumn(screenId = "add") {
                    AddModuleList(registry.addable) { module ->
                        adding = false
                        place(Placement.Add(module.id, page.id)) {}
                    }
                }
            }

            stackTarget != null -> {
                BackHandler { stackingOnto = null }
                val stackWith = { placement: Placement ->
                    stackingOnto = null
                    configuredId = null
                    place(placement) {}
                }
                EditColumn(screenId = "stack_with") {
                    StackChoice(
                        name = stackTarget.label(),
                        onPage = page.modules.places().mapNotNull { it.singleOrNull()?.let(registry::place) }
                            .filter { it.instance.id !in stackTarget },
                        modules = registry.addable,
                        onStack = { id -> stackWith(Placement.Stack(id, onto = stackTarget.id)) },
                        onAdd = { module -> stackWith(Placement.Add(module.id, page.id, onto = stackTarget.id)) }
                    )
                }
            }

            moving != null && choosingPage -> {
                BackHandler { choosingPage = false }
                EditColumn(screenId = "move") {
                    PageChoice(moving.label(), layout.pages, currentPageId = page.id) { targetId ->
                        choosingPage = false
                        configuredId = null
                        stackId = null
                        place(Placement.Move(moving.id, targetId)) {}
                    }
                }
            }

            configured != null -> {
                BackHandler { if (cameFromPage) onClose() else configuredId = null }
                val id = configured.instance.id
                WithPlace(layout, registry, screen, configured, hasButton) { place, rowsFor ->
                    // The size and the page of a stack belong to all of it, so they are on its own screen.
                    val stacked = cells.any { it.isStack && id in it }
                    ModuleSettingsForm(
                        placed = configured,
                        onSetUp = { onSetUp(configured.instance) },
                        onResize = if (stacked) null else ({ resize(id) }),
                        onMove = if (stacked || layout.pages.size == 1) null else ({ choosingPage = true }),
                        onStack = if (stacked || !page.hasRoomInPlaceOf(id)) null else ({ stackingOnto = id }),
                        onTakeOut = if (stacked) {
                            {
                                configuredId = null
                                place(Placement.Unstack(id)) {}
                            }
                        } else {
                            null
                        },
                        shared = layout.shared,
                        onSharedChange = { change -> onChange({ it.copy(shared = change(it.shared)) }, {}) },
                        place = place,
                        onChange = { change ->
                            val placement = layout.configuration(id, rowsFor, change)
                            if (placement != null && layout.lacksRoomFor(placement, registry)) {
                                pending = PendingPlacement(placement)
                            } else {
                                // Again from the saved layout, which another change may have just reached.
                                val configuring = { saved: Layout ->
                                    saved.configuration(id, rowsFor, change)?.let { saved.placing(it, registry) }
                                        ?: saved
                                }
                                onChange(configuring) {}
                            }
                        }
                    )
                }
            }

            stack != null -> {
                BackHandler { stackId = null }
                EditColumn(screenId = "stack") {
                    StackEditor(
                        cell = stack,
                        onReorder = { ids, onFailed -> onChange({ it.reorderingStack(ids) }, onFailed) },
                        onRemove = { id -> onChange({ it.removing(id) }, {}) },
                        onConfigure = configure,
                        onSetupEntry = onSetupEntry,
                        onShow = { id -> onChange({ it.showing(id) }, {}) },
                        onStack = if (page.hasRoomInPlaceOf(stack.id)) ({ stackingOnto = stack.id }) else null,
                        onResize = { resize(stack.id) },
                        onMove = if (layout.pages.size > 1) ({ choosingPage = true }) else null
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
                        onStart = if (renamed.index == layout.startIndex) {
                            null
                        } else {
                            { onChange({ it.startingAt(renamed.value.id) }, {}) }
                        },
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
                        cells = cells,
                        layoutWasReset = layoutWasReset,
                        onDismissReset = onDismissReset,
                        onChange = onChange,
                        onPlace = place,
                        onResize = {
                            resizedId = null
                            resizing = true
                        },
                        onAdd = { adding = true },
                        onConfigure = { if (it.isStack) stackId = it.stackId else configure(it.id) },
                        onSetupEntry = onSetupEntry,
                        onOpenPages = { pagesOpen = true },
                        onOpenSettings = onOpenSettings,
                        onClose = onClose
                    )
                }
            }
        }
    }
}

/**
 * The settings of [placed], with the size of its place on the page in pixels, and with the rows that new settings need,
 * or null when they need the same height as the old ones.
 *
 * @param screen the size that a page has here, with its margins.
 */
@Composable
private fun WithPlace(
    layout: Layout,
    registry: ModuleRegistry,
    screen: DpSize,
    placed: PlacedModule,
    hasButton: Boolean,
    form: @Composable ColumnScope.(
        place: IntSize?,
        rowsFor: (before: ModuleSettings, after: ModuleSettings) -> Int?
    ) -> Unit
) {
    val (instance, module) = placed
    val grid = drawnGrid(
        screen.width,
        screen.height,
        layout.navigation,
        layout.index,
        hasBar = layout.pages.size > 1 || hasButton
    )
    val density = LocalDensity.current
    val halves = density.halvesAreReadable(with(density) { grid.width.toDp() }, BreuTheme.spacing)
    val size = remember(layout, registry, grid, halves) {
        layout.screens(registry, grid.rows, halves).flatMap { it.cells }.find { instance.id in it }?.size
    }
    val width = grid.widthOf(size?.width ?: ModuleWidth.Full)
    val needed = module.neededHeight(instance.settings, width)
    EditColumn(screenId = "configure") {
        form(size?.let { IntSize(width, grid.heightOf(it.rows)) }) { before, after ->
            needed?.takeIf { it(before) != it(after) }?.let { grid.rowsFor(it(after)) }
        }
    }
}

@Composable
private fun NoRoom(
    layout: Layout,
    registry: ModuleRegistry,
    screen: DpSize,
    pending: PendingPlacement,
    onShrink: (Shrink) -> Unit,
    onNewPage: () -> Unit,
    onCancel: () -> Unit
) {
    val grid = savedGrid(screen.width, screen.height, layout.navigation.takeIf { layout.pages.size > 1 }, layout.index)
    val density = LocalDensity.current
    val subject = layout.subjectOf(pending.placement)
    val page = pending.applyTo(layout, registry).pageOf(subject) ?: return
    val cell = registry.cells(page).find { subject in it } ?: return
    val module = cell.modules.first { it.instance.id == subject }.module
    val shrinks = remember(page, grid, density) {
        registry.shrinks(page, subject, minimumRows = { grid.minimumRows(it, density) })
    }
    EditColumn(screenId = "no_room") {
        NoRoomQuestion(
            name = if (pending.placement.takesWholePlace) cell.label() else stringResource(module.name),
            missing = registry.rowsMissing(page),
            shrinks = shrinks,
            onShrink = onShrink,
            onNewPage = onNewPage,
            onCancel = onCancel
        )
    }
}

private val GridCell.stackId: String?
    get() = modules.first().instance.stack

private fun Page.hasRoomInPlaceOf(instanceId: String) = modules.placeOf(instanceId).size < STACK_MODULES

/** Each screen scrolls on its own. */
@Composable
private fun EditColumn(screenId: String, content: @Composable ColumnScope.() -> Unit) = key(screenId) {
    ScreenColumn(content = content)
}
