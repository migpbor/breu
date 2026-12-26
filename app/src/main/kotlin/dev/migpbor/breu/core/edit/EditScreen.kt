package dev.migpbor.breu.core.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.migpbor.breu.core.module.Layout
import dev.migpbor.breu.core.module.ModuleInstance
import dev.migpbor.breu.core.module.ModuleRegistry
import dev.migpbor.breu.core.module.adding
import dev.migpbor.breu.core.module.addingPage
import dev.migpbor.breu.core.module.configuring
import dev.migpbor.breu.core.module.deletingPage
import dev.migpbor.breu.core.module.moving
import dev.migpbor.breu.core.module.renaming
import dev.migpbor.breu.core.module.reorderingPages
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

    ScreenFrame(saveFailures, modifier) {
        when {
            adding -> {
                BackHandler { adding = false }
                EditColumn(screenId = "add") {
                    AddModuleList(registry.modules) { module ->
                        adding = false
                        onChange({ it.adding(page.id, module.id) }, {})
                        if (module.permissions.isNotEmpty()) onRequestPermissions(module.permissions)
                    }
                }
            }

            configured != null && choosingPage -> {
                BackHandler { choosingPage = false }
                EditColumn(screenId = "move") {
                    PageChoice(configured.module, layout.pages, currentPageId = page.id) { targetId ->
                        choosingPage = false
                        configuredId = null
                        onChange({ it.moving(configured.instance.id, targetId) }, {})
                    }
                }
            }

            configured != null -> {
                BackHandler { configuredId = null }
                EditColumn(screenId = "configure") {
                    ModuleSettingsForm(
                        placed = configured,
                        onSetUp = { onSetUp(configured.instance) },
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

/** Each screen scrolls on its own. */
@Composable
private fun EditColumn(screenId: String, content: @Composable ColumnScope.() -> Unit) = key(screenId) {
    ScreenColumn(content)
}
